package dev.gaferneira.notificapp.e2e

import androidx.test.uiautomator.By
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import org.junit.Rule
import org.junit.Test

class SendReplyE2ETest {

    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun repliesOnceAndRecordsSuccessOrSkip() {
        val seed = newMarker()
        val original = newMarker()
        val withoutReplyAction = newMarker()
        val reply = "${newMarker()}-ACK"
        val rule = "${NotificappRobot.RULE_NAME_PREFIX} reply ${newMarker()}"
        val ui = e2e.ui

        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.fixture.postReply(seed)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seed)
        e2e.app.startRuleFromNotification(addTextCondition = "you reply")
        e2e.app.pickAction(R.string.action_type_send_reply_label)
        ui.type(reply) { ui.require(By.clazz("android.widget.EditText"), "reply text editor") }
        ui.bottomMost(ui.text(R.string.rule_editor_action_add_action), "confirm Send reply").click()
        e2e.app.nameAndSaveRule(rule)

        e2e.fixture.postCustom(withoutReplyAction, "QA Messenger", "Can you reply?")
        e2e.fixture.postReply(original)
        ui.poll("the fixture to receive the exact reply", E2eUi.CAPTURE_TIMEOUT_MS) { receipts(original).isNotEmpty() }
        e2e.fixture.inShade {
            ui.require(By.text("Replied: $reply"), "updated Android notification for $original")
        }

        requireOutcome(original, R.string.notification_detail_outcome_success)
        requireOutcome(withoutReplyAction, R.string.notification_detail_outcome_skipped)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(reply)
        ui.require(ui.text(R.string.notification_detail_summary_none), "the updated reply to have no rule execution")
        ui.require(By.text(rule), "the rule to be listed for the updated reply")
        check(receipts(original) == listOf("Reply received for $original: $reply")) {
            "Expected one receipt for $original with reply $reply"
        }
    }

    private fun receipts(marker: String): List<String> = e2e.fixture
        .shell("logcat -d -s -v raw QaFixture:I")
        .lineSequence()
        .filter { it.startsWith("Reply received for $marker: ") }
        .toList()

    private fun requireOutcome(marker: String, outcome: Int) {
        val ui = e2e.ui
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(marker)
        val action = ui.str(R.string.action_type_send_reply_label)
        ui.require(
            By.desc(ui.str(R.string.notification_detail_action_with_outcome, action, ui.str(outcome))),
            "the reply outcome for $marker",
        )
    }
}
