package dev.gaferneira.notificapp.e2e

import android.os.SystemClock
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import dev.gaferneira.notificapp.domain.model.Rule as NotificationRule

/** Check 14 of docs/release/qa-automation.md: a condition on the kind the app declares. */
class NotificationKindE2ETest {

    @get:Rule
    internal val e2e = E2eRule()

    @Test
    fun messageKindMatchesAMessageAndNotANotificationWithoutACategory() {
        // Given a rule that dismisses messages with this run's title
        val marker = newMarker()
        val title = "QA Kind $marker"
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.app.importAndActivate(
            NotificationRule(
                id = marker,
                name = "${NotificappRobot.RULE_NAME_PREFIX} kind $marker",
                description = null,
                targetApps = persistentListOf(AppInfo(QaFixture.FIXTURE_PACKAGE, QaFixture.FIXTURE_LABEL)),
                conditions = persistentListOf(
                    RuleCondition.ContentMatchCondition("title", MatchingCondition.TITLE, MatchingOperator.EQUALS, listOf(title)),
                    RuleCondition.NotificationKindCondition("kind", setOf(NotificationKind.MESSAGE)),
                ),
                actions = persistentListOf(RuleAction("dismiss", ActionType.DISMISS_NOTIFICATION)),
            ),
        )

        // When the same title is posted without a category, then as a message
        val plain = e2e.fixture.postVibrate(newMarker(), title, "No category")
        e2e.ui.poll("fixture notification $plain to be posted") { isActive(plain) }
        val message = e2e.fixture.postMessage(marker, title, "A message")

        // Then only the message is dismissed
        e2e.ui.poll("the message to be dismissed", E2eUi.CAPTURE_TIMEOUT_MS) { !isActive(message) }
        SystemClock.sleep(STABLE_MS)
        assertTrue("a notification without a category must stay", isActive(plain))
    }

    private fun isActive(id: String): Boolean = "|${QaFixture.FIXTURE_PACKAGE}|$id|" in e2e.fixture.shell("cmd notification list")

    private companion object {
        const val STABLE_MS = 3_000L
    }
}
