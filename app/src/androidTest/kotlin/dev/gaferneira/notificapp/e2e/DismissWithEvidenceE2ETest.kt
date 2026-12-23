package dev.gaferneira.notificapp.e2e

import androidx.test.uiautomator.By
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import org.junit.Rule
import org.junit.Test

/**
 * Check 2 of docs/release/qa-automation.md: dismiss with evidence, then the rule check on the non-matching control.
 *
 * Flow: create a Dismiss rule from a bank alert through the editor, then post a matching bank alert and a
 * non-matching control with distinct markers. Only the matching alert may be gone from the shade (the control must
 * still be there, so a posting or permission failure cannot make the test pass), and Notificapp must record the
 * dismiss outcome on the matching notification's detail screen.
 *
 * Then the rule debugger ("Why didn't this rule run?") is replayed on the captured control alert: the QA rule, opened
 * from its "Rules that didn't run" row, must answer that it stopped at Conditions and show what the control had.
 */
class DismissWithEvidenceE2ETest {

    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun dismissesMatchingAlertWithRecordedOutcome_andRuleCheckExplainsWhyItSkippedTheControl() {
        // Given a Dismiss rule for the bank alert's title, created from a captured notification
        val ruleName = "${NotificappRobot.RULE_NAME_PREFIX} dismiss ${newMarker()}"
        val seedMarker = newMarker()
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.fixture.postBank(seedMarker)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seedMarker)
        e2e.app.startRuleFromNotification()
        e2e.app.pickAction(R.string.action_type_dismiss_label)
        e2e.app.nameAndSaveRule(ruleName)
        e2e.fixture.clearNotifications()

        // When a matching bank alert and a non-matching control are posted
        val matchingMarker = newMarker()
        val controlMarker = newMarker()
        e2e.fixture.postBank(matchingMarker)
        e2e.fixture.postControl(controlMarker)

        // Then the control is in the shade and the matching alert is gone from it
        e2e.fixture.inShade {
            e2e.ui.require(By.textContains(controlMarker), "control alert $controlMarker in the shade", E2eUi.CAPTURE_TIMEOUT_MS)
            e2e.ui.waitGone(By.textContains(matchingMarker), "matching alert $matchingMarker in the shade", E2eUi.CAPTURE_TIMEOUT_MS)
        }

        // And Notificapp recorded a successful dismiss for the matching notification
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(matchingMarker)
        val ui = e2e.ui
        // The outcome summary carries a merged "Dismiss, Succeeded" chip
        val dismiss = ui.str(R.string.action_type_dismiss_label)
        val succeeded = ui.str(R.string.notification_detail_outcome_success)
        ui.require(By.desc(ui.str(R.string.notification_detail_action_with_outcome, dismiss, succeeded)), "the Dismiss succeeded chip")
        // And the QA rule's row opens its trace, whose Actions step shows what was recorded
        e2e.app.openRuleTraceFromRow(ruleName)
        ui.scrollTo(ui.text(R.string.rule_trace_summary_actions_recorded), "the recorded Actions step")

        // When the QA rule is opened from its "Rules that didn't run" row on the control's detail
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(controlMarker)
        e2e.app.openRuleTraceFromRow(ruleName)

        // Then the verdict says it stopped at Conditions, with the rule and app named in the subtitle
        val stoppedAt = ui.str(R.string.rule_trace_verdict_condition_unknown).substringBefore(":")
        ui.require(By.textStartsWith("$stoppedAt:"), "the verdict 'Stopped at Conditions'")
        ui.require(By.textStartsWith("$ruleName · "), "the verdict subtitle 'rule · app'")

        // And the failing condition row shows what the control had: its title
        ui.scrollTo(By.text(ui.str(R.string.rule_trace_seen_text, CONTROL_TITLE)), "the 'Saw' line of the failing condition")

        // Delete this check's control notification and rule through their detail menus.
        ui.backUntil(ui.text(R.string.rule_trace_title), ui.text(R.string.notification_detail_title), "the control notification detail")
        e2e.app.deleteOpenNotification()
        e2e.requireNotificationDeleted(controlMarker)
        e2e.app.launch()
        e2e.app.deleteTestRule(ruleName)
        e2e.requireRuleDeleted(ruleName)
    }

    private companion object {
        /** Title of the fixture's control alert (see `QaNotifier`). */
        const val CONTROL_TITLE = "QA Weather"
    }
}
