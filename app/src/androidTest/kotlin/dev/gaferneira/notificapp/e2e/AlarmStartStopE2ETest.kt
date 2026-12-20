package dev.gaferneira.notificapp.e2e

import android.util.Log
import androidx.core.content.ContextCompat
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.action.alarm.AlarmService
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import org.junit.Rule
import org.junit.Test

/** A fixture-triggered alarm remains accessible from its notification and stops from the alarm screen. */
class AlarmStartStopE2ETest {
    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun notificationOpensAlarmControlsAndDismissStopsService() {
        val ruleName = "${NotificappRobot.RULE_NAME_PREFIX} alarm ${newMarker()}"
        val seed = newMarker()
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.fixture.postBank(seed)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seed)
        e2e.app.startRuleFromNotification()
        e2e.app.pickAction(R.string.action_type_create_alarm_label)
        e2e.ui.click(e2e.ui.text(R.string.rule_editor_action_add_action), "confirm the alarm action")
        e2e.app.nameAndSaveRule(ruleName)
        e2e.fixture.clearNotifications()

        // The default is notification-only; tapping the notification must still open the controls.
        try {
            e2e.fixture.postBank(newMarker())
            e2e.ui.poll("alarm foreground service to start", E2eUi.CAPTURE_TIMEOUT_MS) { isAlarmForeground() }
            e2e.ui.poll("alarm audio to start", E2eUi.CAPTURE_TIMEOUT_MS) { isAlarmAudioPlaying() }
            e2e.fixture.inShade {
                openAlarmNotification()
                e2e.ui.require(e2e.ui.text(R.string.alarm_action_dismiss), "alarm screen Dismiss control")
                e2e.ui.poll("alarm screen to keep the display on") { isAlarmScreenKeepingScreenOn() }
                e2e.ui.click(e2e.ui.text(R.string.alarm_action_dismiss), "dismiss alarm")
                e2e.ui.poll("alarm service to stop", E2eUi.CAPTURE_TIMEOUT_MS) { !isAlarmForeground() }
                e2e.ui.poll("alarm audio to stop") { !isAlarmAudioPlaying() }
            }
        } finally {
            // Stop even when a shade or assertion failure interrupts the normal user flow.
            runCatching {
                if (isAlarmForeground()) {
                    ContextCompat.startForegroundService(e2e.targetContext, AlarmService.dismissIntent(e2e.targetContext))
                    e2e.ui.poll("cleanup to stop the alarm") { !isAlarmForeground() }
                }
            }.onFailure { Log.w(QaFixture.TAG, "Could not stop the test alarm", it) }
        }
    }

    /**
     * Taps the alarm's notification row. A synthetic click on the row's non-clickable title text
     * does not reach SystemUI's click handler, so the content intent never fires; the row does.
     */
    private fun openAlarmNotification() {
        e2e.ui.retryOnStale {
            val title = e2e.ui.require(e2e.ui.text(R.string.alarm_notification_title), "alarm notification title")
            val row = generateSequence(title) { it.parent }.firstOrNull { it.resourceName == NOTIFICATION_ROW_ID }
            checkNotNull(row) { "The alarm title is not inside a notification row" }.click()
        }
    }

    private fun isAlarmForeground(): Boolean {
        val service = "${QaFixture.APP_PACKAGE}/.core.notification.action.alarm.AlarmService"
        val dump = e2e.fixture.shell("dumpsys activity services $service")
        return dump.contains("isForeground=true")
    }

    /** The alarm screen's window carries FLAG_KEEP_SCREEN_ON, so the display stays on while it rings. */
    private fun isAlarmScreenKeepingScreenOn(): Boolean = e2e.fixture.shell("dumpsys window windows")
        .split(WINDOW_BLOCK_START)
        .filter { it.substringBefore('\n').contains(ALARM_ACTIVITY_WINDOW) }
        .any { block -> block.lineSequence().any { it.trimStart().startsWith("fl=") && "KEEP_SCREEN_ON" in it } }

    private fun isAlarmAudioPlaying(): Boolean = Regex("state:started[^\n]*USAGE_ALARM")
        .containsMatchIn(e2e.fixture.shell("dumpsys audio"))

    private companion object {
        const val NOTIFICATION_ROW_ID = "com.android.systemui:id/expandableNotificationRow"
        const val WINDOW_BLOCK_START = "  Window #"
        const val ALARM_ACTIVITY_WINDOW = "AlarmActivity}"
    }
}
