package dev.gaferneira.notificapp.e2e

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dagger.hilt.android.EntryPointAccessors
import dev.gaferneira.notificapp.core.notification.action.opennotification.OPEN_NOTIFICATION_CHANNEL
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeFalse
import org.junit.AssumptionViolatedException
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File
import dev.gaferneira.notificapp.domain.model.Notification as CapturedNotification

/**
 * Wraps one E2E test: assumes the fixture is installed, provisions permissions, starts from a clean state
 * (no leftover `QA E2E` rules or QA-marker fixture notifications, deleted through the app's repositories along with
 * their rule history and extracted values; none left in the shade; no other rule active, see [requireNoOtherActiveRules]),
 * and on failure saves a screenshot and UI hierarchy dump under
 * `<externalFilesDir>/e2e-failures/` (path logged under tag [QaFixture.TAG]). Cleanup runs again afterwards.
 */
internal class E2eRule(private val requiresNoSecureLock: Boolean = false) : TestRule {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    val targetContext = instrumentation.targetContext
    val keyguard: KeyguardManager = checkNotNull(targetContext.getSystemService(KeyguardManager::class.java))
    val ui = E2eUi(device, targetContext)
    val fixture = QaFixture(instrumentation, device, ui)
    val app = NotificappRobot(instrumentation, device, ui)

    private val repositories by lazy {
        EntryPointAccessors.fromApplication(targetContext.applicationContext, E2eRepositories::class.java)
    }

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            if (requiresNoSecureLock) assumeFalse("The device already has a secure lock", keyguard.isDeviceSecure)
            fixture.assumeInstalled()
            fixture.provision()
            try {
                app.launch()
                resetState()
                requireNoOtherActiveRules()
                device.pressHome()
            } catch (e: AssumptionViolatedException) {
                throw e
            } catch (t: Throwable) {
                saveScreenshot(description)
                throw t
            }
            try {
                base.evaluate()
            } catch (e: AssumptionViolatedException) {
                throw e
            } catch (t: Throwable) {
                saveScreenshot(description)
                throw t
            } finally {
                device.pressHome() // closes a shade a failed check left open
                runCatching { resetState() }.onFailure { Log.w(QaFixture.TAG, "Cleanup failed", it) }
                runCatching { app.closeTestEditor() }.onFailure { Log.w(QaFixture.TAG, "Cleanup failed", it) }
                device.pressHome()
            }
        }
    }

    fun deleteTestRules(): Int = runBlocking {
        withTimeout(REPOSITORY_TIMEOUT_MS) {
            val repository = repositories.ruleRepository()
            val ids = repository.getAllRules().getOrThrow()
                .filter { it.name.startsWith(NotificappRobot.RULE_NAME_PREFIX) }
                .map { it.id }
            repository.deleteRules(ids).getOrThrow()
            if (ids.isNotEmpty()) Log.i(QaFixture.TAG, "Removed ${ids.size} '${NotificappRobot.RULE_NAME_PREFIX}' rule(s)")
            ids.size
        }
    }

    /**
     * Fails when a rule outside this suite is still active (dry-run rules count as active). Such a rule also acts on
     * fixture notifications, so checks that count rule executions fail for a reason unrelated to the app.
     */
    private fun requireNoOtherActiveRules() = runBlocking {
        withTimeout(REPOSITORY_TIMEOUT_MS) {
            val active = repositories.ruleRepository().getAllRules().getOrThrow().count {
                it.isActive && !it.name.startsWith(NotificappRobot.RULE_NAME_PREFIX)
            }
            if (active > 0) {
                throw AssertionError(
                    "$active rule(s) not created by the E2E suite are active and would also act on fixture notifications. " +
                        "Turn them off in the Rules tab of the test device, then rerun.",
                )
            }
        }
    }

    private fun resetState() {
        try {
            deleteTestRules()
            fixture.clearNotifications()
            val purged = deleteTestNotifications()
            if (purged > 0) Log.i(QaFixture.TAG, "Removed $purged QA fixture notification(s) with their rule history and extracted data")
        } finally {
            clearTestActionNotifications()
        }
        device.pressHome()
    }

    /**
     * Deletes only fixture notifications with a QA marker in their title or content, together with their rule
     * executions and extracted values. The listener can finish storing a post after the shade has cleared,
     * so keep polling until the matching rows have been absent for a full settle window.
     */
    private fun deleteTestNotifications(): Int = runBlocking {
        withTimeout(REPOSITORY_TIMEOUT_MS) {
            var removed = 0
            var emptySince: Long? = null
            do {
                val ids = testNotifications().map { it.id }
                if (ids.isNotEmpty()) {
                    repositories.notificationRepository().deleteNotifications(ids).getOrThrow()
                    removed += ids.size
                    emptySince = null
                } else {
                    val now = SystemClock.elapsedRealtime()
                    val firstEmpty = emptySince ?: now
                    emptySince = firstEmpty
                    if (now - firstEmpty >= CLEANUP_SETTLE_MS) break
                }
                delay(CLEANUP_POLL_MS)
            } while (true)
            removed
        }
    }

    fun requireRuleDeleted(name: String) = runBlocking {
        withTimeout(REPOSITORY_TIMEOUT_MS) {
            check(repositories.ruleRepository().getAllRules().getOrThrow().none { it.name == name }) {
                "Rule '$name' is still stored after deleting it through Rules"
            }
        }
    }

    fun requireNotificationDeleted(marker: String) = runBlocking {
        withTimeout(REPOSITORY_TIMEOUT_MS) {
            check(testNotifications().none { it.title.orEmpty().contains(marker) || it.content.orEmpty().contains(marker) }) {
                "Notification $marker is still stored after deleting it through the Inbox"
            }
        }
    }

    private suspend fun testNotifications(): List<CapturedNotification> = repositories.notificationRepository()
        .observeNotificationsByApps(listOf(QaFixture.FIXTURE_PACKAGE)).first().filter {
            it.packageName == QaFixture.FIXTURE_PACKAGE &&
                (MARKER.containsMatchIn(it.title.orEmpty()) || MARKER.containsMatchIn(it.content.orEmpty()))
        }

    /** Cancels action notifications that may outlive their fixture source. */
    private fun clearTestActionNotifications() {
        val manager = checkNotNull(targetContext.getSystemService(NotificationManager::class.java))
        manager.activeNotifications.filter {
            val title = it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)
            it.notification.channelId == OPEN_NOTIFICATION_CHANNEL ||
                (it.notification.channelId == "quick_actions" && COMPANION_TITLE.matches(title ?: ""))
        }.forEach { manager.cancel(it.tag, it.id) }
    }

    private fun saveScreenshot(description: Description) {
        val dir = File(targetContext.getExternalFilesDir(null), "e2e-failures").apply { mkdirs() }
        val file = File(dir, "${description.className.substringAfterLast('.')}_${description.methodName}.png")
        val saved = device.takeScreenshot(file)
        runCatching { device.dumpWindowHierarchy(File(dir, file.nameWithoutExtension + ".xml")) }
        Log.e(QaFixture.TAG, "Test failed; screenshot ${if (saved) "saved to" else "could not be saved to"} ${file.absolutePath}")
    }

    private companion object {
        const val REPOSITORY_TIMEOUT_MS = 15_000L
        const val CLEANUP_POLL_MS = 200L
        const val CLEANUP_SETTLE_MS = 1_000L

        /** Match E2E posts and leave manually posted fixture data alone. */
        val MARKER = Regex("\\b${QaFixture.MARKER_PREFIX}-[0-9A-F]{6}\\b")
        val COMPANION_TITLE = Regex(
            "${Regex.escape(QaFixture.FIXTURE_LABEL)} · QA Quick actions ${QaFixture.MARKER_PREFIX}-[0-9A-F]{6}",
        )
    }
}
