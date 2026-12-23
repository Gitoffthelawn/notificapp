package dev.gaferneira.notificapp.e2e

import android.os.SystemClock
import androidx.test.uiautomator.By
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Keep only the latest against Android's real listener: a second notification of a conversation takes the first
 * one out of the shade, while one of another conversation that the same rule matched stays.
 */
class KeepLatestE2ETest {
    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun onlyTheNewestOfAConversationStays() {
        // Given a Keep only the latest rule that matches every "$TITLE..." title
        val ruleName = "${NotificappRobot.RULE_NAME_PREFIX} latest ${newMarker()}"
        val seed = newMarker()
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.fixture.postVibrate(seed, TITLE, TEXT)
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(seed)
        e2e.app.startRuleFromNotification()
        e2e.app.pickAction(R.string.action_type_keep_latest_label, e2e.ui.text(R.string.keep_latest_rule_message))
        e2e.ui.click(e2e.ui.text(R.string.rule_editor_action_add_action), "confirm the Keep only the latest sheet")
        e2e.app.nameAndSaveRule(ruleName)
        e2e.fixture.clearNotifications()

        // And two notifications the rule already matched, of different conversations
        val firstMarker = newMarker()
        val first = e2e.fixture.postVibrate(firstMarker, TITLE, TEXT)
        val otherMarker = newMarker()
        val other = e2e.fixture.postVibrate(otherMarker, OTHER_TITLE, TEXT)
        requireHandled(firstMarker)
        requireHandled(otherMarker)

        // When a second one of the first conversation arrives
        val second = e2e.fixture.postVibrate(newMarker(), TITLE, TEXT)

        // Then only the older one of that conversation leaves the shade
        e2e.ui.poll("the older notification $first to be dismissed", E2eUi.CAPTURE_TIMEOUT_MS) { !isActive(first) }
        SystemClock.sleep(STABLE_MS)
        assertTrue("the newest notification must stay", isActive(second))
        assertTrue("another conversation must stay", isActive(other))
    }

    /** The rule's match is saved after its actions, and only saved matches can be dismissed later. */
    private fun requireHandled(marker: String) {
        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(marker)
        val handled = e2e.targetContext.resources.getQuantityString(R.plurals.notification_detail_summary_handled, 1, 1)
        e2e.ui.require(By.text(handled), "the rule's match of $marker", E2eUi.CAPTURE_TIMEOUT_MS)
    }

    private fun isActive(id: String): Boolean = "|${QaFixture.FIXTURE_PACKAGE}|$id|" in e2e.fixture.shell("cmd notification list")

    private companion object {
        const val TITLE = "QA Latest"
        const val OTHER_TITLE = "QA Latest other"
        const val TEXT = "E2E progress update"
        const val STABLE_MS = 3_000L
    }
}
