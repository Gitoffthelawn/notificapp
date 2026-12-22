package dev.gaferneira.notificapp.e2e

import android.app.Notification
import android.app.NotificationManager
import androidx.test.uiautomator.By
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.outbound.AndroidForwardingNotifier
import org.junit.Rule
import org.junit.Test

class SendBroadcastE2ETest {
    @get:Rule
    internal val e2e = E2eRule()

    private val ui get() = e2e.ui

    @Test
    fun matchingNotificationReachesTargetAndRuleControlsForwardingIndicator() {
        val marker = QaFixture.newMarker()
        val title = "$marker broadcast"
        val body = "QA broadcast payload"
        createBroadcastRule(marker, title)

        e2e.fixture.postCustom(marker, title, body)
        val expected = "Broadcast received: $PROBE_ACTION extras=app=${QaFixture.FIXTURE_LABEL}, " +
            "package=${QaFixture.FIXTURE_PACKAGE}, text=$body $marker"
        ui.poll("the fixture broadcast with title, text, app and package for $marker", E2eUi.CAPTURE_TIMEOUT_MS) {
            e2e.fixture.shell("logcat -d -s -v raw QaFixture:I").lineSequence().any { receipt ->
                receipt.startsWith("$expected · posted ") && receipt.endsWith(", title=$title")
            }
        }

        ui.poll("the Forwarding active notification while the rule is live") { hasForwardingIndicator() }
        check(e2e.deleteTestRules() == 1) { "Expected cleanup to delete the broadcast rule" }
        ui.poll("the Forwarding active notification to disappear after cleanup") { !hasForwardingIndicator() }
    }

    private fun createBroadcastRule(marker: String, title: String) {
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        // The editor prefills the fixture app and a title condition containing this run's marker.
        e2e.fixture.postCustom(marker, title, "QA broadcast setup")
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(marker)
        e2e.app.startRuleFromNotification()
        val custom = ui.text(R.string.broadcast_custom)
        e2e.app.pickAction(R.string.action_type_broadcast_label, expectedConfig = custom)

        val target = ui.text(R.string.broadcast_only_deliver_to)
        ui.clickUntil(
            { ui.scrollTo(custom, "Custom broadcast preset") },
            target,
            "the Custom broadcast destination",
        )
        val actionField = By.clazz("android.widget.EditText").hasDescendant(ui.text(R.string.broadcast_action))
        ui.retryOnStale { ui.scrollTo(actionField, "broadcast action field").text = PROBE_ACTION }
        val search = By.clazz("android.widget.EditText").hasDescendant(ui.text(R.string.rule_editor_app_picker_search))
        ui.clickUntil({ ui.scrollTo(target, "Only deliver to") }, search, "the target app picker")
        ui.retryOnStale { ui.require(search, "target app search").text = QaFixture.FIXTURE_LABEL.substringBeforeLast(' ') }
        val fixtureRow = By.clickable(true).hasDescendant(By.text(QaFixture.FIXTURE_PACKAGE))
        ui.clickUntil(
            { ui.require(fixtureRow, "fixture search result") },
            ui.text(R.string.broadcast_privacy_only, QaFixture.FIXTURE_LABEL),
            "the fixture as the broadcast destination",
        )
        ui.clickUntil(
            { ui.require(ui.text(R.string.broadcast_add).enabled(true), "Add broadcast action") },
            ui.text(R.string.rule_editor_add_action),
            "the Do step with the broadcast action added",
        )
        e2e.app.nameAndSaveRule("${NotificappRobot.RULE_NAME_PREFIX} broadcast $marker", outbound = true)
    }

    private fun hasForwardingIndicator(): Boolean {
        val manager = checkNotNull(e2e.targetContext.getSystemService(NotificationManager::class.java))
        return manager.activeNotifications.any {
            it.notification.channelId == AndroidForwardingNotifier.FORWARDING_CHANNEL_ID &&
                it.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() == ui.str(R.string.forwarding_indicator_title)
        }
    }

    private companion object {
        const val PROBE_ACTION = "dev.gaferneira.notificapp.qafixture.BROADCAST_PROBE"
    }
}
