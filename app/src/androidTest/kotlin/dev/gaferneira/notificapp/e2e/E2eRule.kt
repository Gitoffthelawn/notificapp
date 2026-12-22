package dev.gaferneira.notificapp.e2e

import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationManager
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
import dev.gaferneira.notificapp.core.notification.action.opennotification.OPEN_NOTIFICATION_CHANNEL
import org.junit.Assume.assumeFalse
import org.junit.AssumptionViolatedException
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File

/**
 * Wraps one E2E test: assumes the fixture is installed, provisions permissions, starts from a clean state
 * (no leftover `QA E2E` rules, deleted through the Rules UI; no QA-marker fixture notifications in the Inbox, deleted
 * through their detail screen together with their rule history and extracted values; none left in the shade; no other
 * rule active, see [NotificappRobot.requireNoOtherActiveRules]), and on failure saves a screenshot and UI hierarchy dump under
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

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
            if (requiresNoSecureLock) assumeFalse("The device already has a secure lock", keyguard.isDeviceSecure)
            fixture.assumeInstalled()
            fixture.provision()
            try {
                resetState()
                app.launch()
                app.requireNoOtherActiveRules()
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
                device.pressHome() // closes a shade a failed check left open, so cleanup can reach the app
                runCatching { resetState() }.onFailure { Log.w(QaFixture.TAG, "Cleanup failed", it) }
                device.pressHome()
            }
        }
    }

    fun deleteTestRules(): Int {
        app.launch()
        val removed = app.deleteTestRules()
        if (removed > 0) Log.i(QaFixture.TAG, "Removed $removed '${NotificappRobot.RULE_NAME_PREFIX}' rule(s)")
        return removed
    }

    private fun resetState() {
        try {
            deleteTestRules()
            val purged = app.deleteTestNotifications()
            if (purged > 0) Log.i(QaFixture.TAG, "Removed $purged QA fixture notification(s) with their rule history and extracted data")
            fixture.clearNotifications()
        } finally {
            clearTestActionNotifications()
        }
        device.pressHome()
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
        val COMPANION_TITLE = Regex(
            "${Regex.escape(QaFixture.FIXTURE_LABEL)} · QA Quick actions ${QaFixture.MARKER_PREFIX}-[0-9A-F]{6}",
        )
    }
}
