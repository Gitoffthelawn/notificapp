package dev.gaferneira.notificapp.e2e

import android.app.Notification
import android.app.NotificationManager
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.UiDevice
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
internal class E2eRule : TestRule {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    val device: UiDevice = UiDevice.getInstance(instrumentation)
    val targetContext = instrumentation.targetContext
    val ui = E2eUi(device, targetContext)
    val fixture = QaFixture(instrumentation, device, ui)
    val app = NotificappRobot(instrumentation, device, ui)

    override fun apply(base: Statement, description: Description): Statement = object : Statement() {
        override fun evaluate() {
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
        deleteTestRules()
        val purged = app.deleteTestNotifications()
        if (purged > 0) Log.i(QaFixture.TAG, "Removed $purged QA fixture notification(s) with their rule history and extracted data")
        fixture.clearNotifications()
        clearTestCompanions()
        device.pressHome()
    }

    /** A companion kept after rule dismissal has no source alert for the fixture to cancel. */
    private fun clearTestCompanions() {
        val manager = checkNotNull(targetContext.getSystemService(NotificationManager::class.java))
        manager.activeNotifications.filter {
            val title = it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)
            it.notification.channelId == "quick_actions" &&
                COMPANION_TITLE.matches(title ?: "")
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
