package dev.gaferneira.notificapp.e2e

import android.os.SystemClock
import androidx.test.uiautomator.By
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Mute against Android's real listener: the matching notification is snoozed for a moment, returns to the shade and
 * is recorded once. Silence itself cannot be asserted here; check the vibration by hand on a device.
 */
class MuteE2ETest {
    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun mutedNotificationLeavesTheShadeAndReturnsWithoutRunningAgain() {
        // Given a Mute rule created from a vibrating notification
        val ruleName = "${NotificappRobot.RULE_NAME_PREFIX} mute ${newMarker()}"
        val seed = newMarker()
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.fixture.postVibrate(seed, TITLE, TEXT)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seed)
        e2e.app.startRuleFromNotification()
        e2e.app.pickAction(R.string.action_type_mute_label, e2e.ui.text(R.string.mute_rule_message))
        e2e.ui.click(e2e.ui.text(R.string.rule_editor_action_add_action), "confirm the Mute sheet")
        e2e.app.nameAndSaveRule(ruleName)
        e2e.fixture.clearNotifications()

        // When a matching notification is posted
        val marker = newMarker()
        val id = e2e.fixture.postVibrate(marker, TITLE, TEXT)

        // Then it is removed by a snooze and comes back
        verifyLeavesAndReturns(id)
        verifyCapture(marker, ruleName)
    }

    @Test
    fun onlyRepeatsMutesTheSecondMessageOfAConversation() {
        // Given a "Mute only repeats" rule that matches every "$SENDER" conversation
        val ruleName = "${NotificappRobot.RULE_NAME_PREFIX} repeats ${newMarker()}"
        val seed = newMarker()
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.fixture.postVibrate(seed, SENDER, TEXT)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seed)
        e2e.app.startRuleFromNotification()
        e2e.app.pickAction(R.string.action_type_mute_label, e2e.ui.text(R.string.mute_rule_message))
        e2e.ui.click(e2e.ui.text(R.string.mute_mode_repeats), "Only repeats")
        e2e.ui.click(e2e.ui.text(R.string.rule_editor_action_add_action), "confirm the Mute sheet")
        e2e.app.nameAndSaveRule(ruleName)
        e2e.fixture.clearNotifications()

        // The first message of a conversation stays put
        val firstMarker = newMarker()
        val ana = e2e.fixture.postMessage(firstMarker, "$SENDER Ana", TEXT)
        val anaRemovals = removals(ana)
        verifyStays(ana, anaRemovals)

        // The second one of the same conversation is muted
        e2e.fixture.postMessage(newMarker(), "$SENDER Ana", TEXT)
        verifyLeavesAndReturns(ana, anaRemovals)

        // Another sender's first message is not
        val leo = e2e.fixture.postMessage(newMarker(), "$SENDER Leo", TEXT)
        verifyStays(leo, removals(leo))

        // Once the app takes the notifications down, as chat apps do for a chat that was read, the next message alerts
        e2e.fixture.clearNotifications()
        SystemClock.sleep(STABLE_MS) // a post right after the removal would count as a refresh
        val anaRemovalsAfterRead = removals(ana)
        e2e.fixture.postMessage(newMarker(), "$SENDER Ana", TEXT)
        verifyStays(ana, anaRemovalsAfterRead)
    }

    /** How many times the listener logged a snooze of fixture notification [id]; ids of a sender repeat across runs. */
    private fun removals(id: String): Int {
        val removal = Regex("\\|${Regex.escape(QaFixture.FIXTURE_PACKAGE)}\\|$id\\|.*\\(reason=$REASON_SNOOZED\\)")
        return removal.findAll(e2e.fixture.shell("logcat -d -v raw -s NotificappListenerService:D")).count()
    }

    private fun verifyStays(id: String, removalsBefore: Int) {
        e2e.ui.poll("fixture notification $id to be posted") { isActive(id) }
        SystemClock.sleep(STABLE_MS)
        assertEquals("a first message must not be muted", removalsBefore, removals(id))
    }

    /** The absence is too short to observe reliably in the shade, so the listener's removal log proves it. */
    private fun verifyLeavesAndReturns(id: String, removalsBefore: Int = 0) {
        e2e.ui.poll("fixture notification $id to be snoozed by the mute", E2eUi.CAPTURE_TIMEOUT_MS) {
            removals(id) > removalsBefore
        }
        e2e.ui.poll("fixture notification $id to return") { isActive(id) }
        val stableUntil = SystemClock.elapsedRealtime() + STABLE_MS
        while (SystemClock.elapsedRealtime() < stableUntil) {
            assertTrue("the muted notification must stay in the shade", isActive(id))
            SystemClock.sleep(500)
        }
    }

    private fun isActive(id: String): Boolean = "|${QaFixture.FIXTURE_PACKAGE}|$id|" in e2e.fixture.shell("cmd notification list")

    private fun verifyCapture(marker: String, ruleName: String) {
        e2e.app.launch()
        e2e.app.openInbox()
        assertEquals("the repost must not be captured again", 1, e2e.app.countInboxEntries(marker))
        e2e.app.openNotificationDetail(marker)
        val handled = e2e.targetContext.resources.getQuantityString(R.plurals.notification_detail_summary_handled, 1, 1)
        e2e.ui.require(By.text(handled), "exactly one rule execution")
        val action = e2e.ui.str(R.string.action_type_mute_label)
        val outcome = e2e.ui.str(R.string.notification_detail_outcome_success)
        e2e.ui.require(By.desc(e2e.ui.str(R.string.notification_detail_action_with_outcome, action, outcome)), "mute succeeded")
        e2e.app.openRuleTraceFromRow(ruleName)
        e2e.ui.scrollTo(e2e.ui.text(R.string.rule_trace_summary_actions_recorded), "the recorded action")
    }

    private companion object {
        const val TITLE = "QA Vibrate"
        const val TEXT = "E2E long alert"
        const val SENDER = "QA Talk"

        /** `NotificationListenerService.REASON_SNOOZED`. */
        const val REASON_SNOOZED = 18
        const val STABLE_MS = 3_000L
    }
}
