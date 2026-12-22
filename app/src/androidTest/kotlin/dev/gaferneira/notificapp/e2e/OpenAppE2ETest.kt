package dev.gaferneira.notificapp.e2e

import android.app.Notification
import android.app.NotificationManager
import android.provider.Settings
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.action.opennotification.OPEN_NOTIFICATION_CHANNEL
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import kotlinx.collections.immutable.persistentListOf
import org.junit.After
import org.junit.Rule
import org.junit.Test
import dev.gaferneira.notificapp.domain.model.Rule as NotificationRule

/** Check 12 of docs/release/qa-automation.md. */
class OpenAppE2ETest {

    @get:Rule
    internal val e2e = E2eRule(requiresNoSecureLock = true)

    private val marker = QaFixture.newMarker()
    private val title = "QA Open app $marker"

    /** The fixture's launcher screen; the notification's own target is a different screen. */
    private val launcherScreen = By.res(QaFixture.FIXTURE_PACKAGE, "root")
    private val notificationTarget = "Opened $marker"
    private val pinEntry = By.res(SYSTEM_UI, "pinEntry")
    private val ui get() = e2e.ui
    private var pinSetupAttempted = false

    @Test
    fun picksAnAppAndOpensItAutomaticallyFromHome() {
        setOverlayAllowed(true)
        createRuleInEditor()

        goHome()
        post("QA notification that matches the saved rule")

        ui.require(launcherScreen, "the fixture's launcher screen", E2eUi.CAPTURE_TIMEOUT_MS)
        requireNotificationTargetStayedClosed()
    }

    @Test
    fun opensOnlyAfterTappingAlert() {
        setOverlayAllowed(false)
        importRule()
        goHome()
        post()

        val manager = checkNotNull(e2e.targetContext.getSystemService(NotificationManager::class.java))
        ui.poll("the open app alert for $marker", E2eUi.CAPTURE_TIMEOUT_MS) {
            manager.activeNotifications.any {
                it.tag?.startsWith(APP_ALERT_TAG_PREFIX) == true &&
                    it.notification.channelId == OPEN_NOTIFICATION_CHANNEL &&
                    it.notification.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() == title
            }
        }
        requireAppStayedClosed()

        val alertTitle = ui.text(R.string.open_notification_prompt, QaFixture.FIXTURE_LABEL)
        val alertRow = By.res(SYSTEM_UI, "expandableNotificationRow").hasDescendant(alertTitle)
        e2e.fixture.inShade {
            ui.clickUntil({ ui.require(alertRow, "the open app alert row") }, launcherScreen, "the fixture's launcher screen")
        }
        requireNotificationTargetStayedClosed()
    }

    @Test
    fun doesNothingWhileLocked() {
        setOverlayAllowed(true)
        importRule(LockedBehavior.SKIP)
        pinSetupAttempted = true
        val result = e2e.fixture.shell("locksettings set-pin $PIN")
        check(e2e.keyguard.isDeviceSecure) { "Could not set the test PIN: $result" }
        goHome()
        e2e.device.sleep()
        ui.poll("the device to lock with the screen off", E2eUi.CAPTURE_TIMEOUT_MS) { e2e.keyguard.isDeviceLocked && !e2e.device.isScreenOn }
        post()

        check(e2e.keyguard.isDeviceLocked) { "Device unlocked before checking the skip" }
        requireAppStayedClosed()

        e2e.device.wakeUp()
        if (!e2e.device.wait(Until.hasObject(pinEntry), PIN_ENTRY_PROBE_MS)) {
            val x = e2e.device.displayWidth / 2
            val height = e2e.device.displayHeight
            check(e2e.device.swipe(x, height * 3 / 4, x, height / 4, 20)) { "Could not swipe to the PIN prompt" }
        }
        ui.require(pinEntry, "the System UI PIN entry")
        e2e.fixture.shell("input keyevent KEYCODE_1 KEYCODE_2 KEYCODE_3 KEYCODE_4 KEYCODE_ENTER")
        ui.poll("the device to unlock") { !e2e.keyguard.isDeviceLocked }
        requireAppStayedClosed()

        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(marker)
        val action = ui.str(R.string.open_app_action_name, QaFixture.FIXTURE_LABEL)
        val skipped = ui.str(R.string.notification_detail_outcome_skipped)
        ui.require(By.desc(ui.str(R.string.notification_detail_action_with_outcome, action, skipped)), "the recorded Skipped outcome")
    }

    @After
    fun restoreDevice() {
        try {
            if (pinSetupAttempted) {
                val result = e2e.fixture.shell("locksettings clear --old $PIN")
                check(!e2e.keyguard.isDeviceSecure) { "Could not clear the test PIN: $result" }
            }
        } finally {
            try {
                e2e.device.wakeUp()
                e2e.fixture.shell("wm dismiss-keyguard")
                ui.poll("keyguard to dismiss after cleanup") { !e2e.keyguard.isKeyguardLocked }
            } finally {
                setOverlayMode("default")
            }
        }
    }

    /** Builds the rule from a captured fixture notification, choosing the fixture in the real app picker. */
    private fun createRuleInEditor() {
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        // The editor prefills the fixture app and a title condition containing this run's marker.
        post()
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(marker)
        e2e.app.startRuleFromNotification()
        val chooser = ui.text(R.string.open_app_chooser_empty)
        e2e.app.pickAction(R.string.action_type_open_app_label, expectedConfig = chooser)

        val search = By.clazz("android.widget.EditText").hasDescendant(ui.text(R.string.rule_editor_app_picker_search))
        ui.clickUntil({ ui.require(chooser, "the app chooser") }, search, "the app picker")
        ui.type(QaFixture.FIXTURE_LABEL.substringBeforeLast(' ')) { ui.require(search, "app search") }
        val fixtureRow = By.clickable(true).hasDescendant(By.text(QaFixture.FIXTURE_PACKAGE))
        ui.clickUntil(
            { ui.require(fixtureRow, "fixture search result") },
            ui.text(R.string.open_app_chooser_title),
            "the sheet with the fixture chosen",
        )
        ui.waitGone(search, "the app picker")
        ui.click(ui.text(R.string.rule_editor_action_add_action), "add the Open an app action")
        ui.waitGone(ui.text(R.string.open_app_chooser_title), "the Open an app sheet")
        e2e.app.nameAndSaveRule("${NotificappRobot.RULE_NAME_PREFIX} open app $marker")
    }

    private fun importRule(behavior: LockedBehavior = LockedBehavior.ASK) {
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        val fixture = AppInfo(QaFixture.FIXTURE_PACKAGE, QaFixture.FIXTURE_LABEL)
        e2e.app.importAndActivate(
            NotificationRule(
                id = marker,
                name = "${NotificappRobot.RULE_NAME_PREFIX} open app $marker",
                description = null,
                targetApps = persistentListOf(fixture),
                conditions = persistentListOf(
                    RuleCondition.ContentMatchCondition("title", MatchingCondition.TITLE, MatchingOperator.EQUALS, listOf(title)),
                ),
                actions = persistentListOf(RuleAction.createOpenApp("open-app", fixture, behavior)),
            ),
        )
    }

    private fun setOverlayAllowed(allowed: Boolean) {
        setOverlayMode(if (allowed) "allow" else "deny")
        ui.poll("the overlay app-op to take effect") { Settings.canDrawOverlays(e2e.targetContext) == allowed }
    }

    private fun goHome() {
        e2e.fixture.shell("input keyevent KEYCODE_HOME")
        ui.waitGone(By.pkg(QaFixture.APP_PACKAGE), "Notificapp after pressing Home", E2eUi.CAPTURE_TIMEOUT_MS)
        ui.waitGone(launcherScreen, "the fixture after pressing Home", E2eUi.CAPTURE_TIMEOUT_MS)
    }

    private fun post(text: String = "QA notification with an open target") = e2e.fixture.postOpen(marker, title, text)

    private fun requireAppStayedClosed() {
        check(!e2e.device.wait(Until.hasObject(launcherScreen), NO_OPEN_WINDOW_MS)) {
            "The fixture app opened without the required interaction for $marker"
        }
        requireNotificationTargetStayedClosed()
    }

    private fun requireNotificationTargetStayedClosed() {
        check(notificationTarget !in e2e.fixture.openEvents()) { "The notification's own target opened for $marker" }
    }

    private fun setOverlayMode(mode: String) {
        e2e.fixture.shell("appops set ${QaFixture.APP_PACKAGE} SYSTEM_ALERT_WINDOW $mode")
    }

    private companion object {
        const val PIN = "1234"
        const val SYSTEM_UI = "com.android.systemui"
        const val APP_ALERT_TAG_PREFIX = "open_app:"
        const val PIN_ENTRY_PROBE_MS = 1_000L
        const val NO_OPEN_WINDOW_MS = 3_000L
    }
}
