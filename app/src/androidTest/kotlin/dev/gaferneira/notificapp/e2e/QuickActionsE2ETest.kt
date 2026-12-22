package dev.gaferneira.notificapp.e2e

import android.content.ClipboardManager
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_NUMBER_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.e2e.QaFixture.Companion.newMarker
import kotlinx.collections.immutable.persistentListOf
import org.junit.Rule
import org.junit.Test
import java.util.regex.Pattern
import dev.gaferneira.notificapp.domain.model.Rule as NotificationRule

/** Check 9 of docs/release/qa-automation.md: companion buttons, removal and Copy. */
class QuickActionsE2ETest {

    @get:Rule
    internal val e2e = E2eRule()

    private val marker = newMarker()
    private val title = "QA Quick actions $marker"
    private val code = "PIN-${marker.substringAfterLast('-')}"
    private val companionTitle = "${QaFixture.FIXTURE_LABEL} · $title"
    private val original = By.text(title)
    private val companion = By.text(companionTitle)
    private val ui get() = e2e.ui

    @Test
    fun companionShowsOnlyCopyAndShare() {
        postMatchingAlert()

        e2e.fixture.inShade {
            ui.require(original, "the original fixture notification")
            val copy = ui.str(R.string.quick_actions_button_copy)
            val share = ui.str(R.string.quick_actions_button_share)
            expandCompanion(copy)
            val labels = ui.retryOnStale {
                ui.require(companionRow(), "the companion row").findObjects(actionButton()).map { it.text }
            }
            val expected = listOf(copy, share)
            check(labels.size == expected.size && labels.zip(expected).all { (actual, label) -> actual.equals(label, ignoreCase = true) }) {
                "Expected companion actions $expected, found $labels"
            }
        }
    }

    @Test
    fun companionStaysAfterRuleDismissesOriginal() {
        postMatchingAlert(dismiss = true)

        e2e.fixture.inShade {
            ui.require(companion, "the Quick actions companion", E2eUi.CAPTURE_TIMEOUT_MS)
            ui.waitGone(original, "the dismissed fixture notification", E2eUi.CAPTURE_TIMEOUT_MS)
        }

        e2e.app.launch()
        e2e.app.openInbox()
        e2e.app.openNotificationDetail(marker)
        val dismiss = ui.str(R.string.action_type_dismiss_label)
        val succeeded = ui.str(R.string.notification_detail_outcome_success)
        ui.require(By.desc(ui.str(R.string.notification_detail_action_with_outcome, dismiss, succeeded)), "the recorded Dismiss success")
        e2e.fixture.inShade {
            ui.require(companion, "the companion after Dismiss succeeded")
            ui.waitGone(original, "the original after Dismiss succeeded")
        }
    }

    @Test
    fun companionGoesAwayWhenFixtureCancelsOriginal() {
        postMatchingAlert()
        e2e.fixture.inShade {
            ui.require(original, "the original fixture notification")
            ui.require(companion, "the Quick actions companion", E2eUi.CAPTURE_TIMEOUT_MS)
        }

        e2e.fixture.clearNotifications()
        val control = newMarker()
        e2e.fixture.postControl(control)

        e2e.fixture.inShade {
            ui.require(By.textContains(control), "the control alert posted after the fixture cleared its notifications")
            ui.waitGone(original, "the cancelled fixture notification", E2eUi.CAPTURE_TIMEOUT_MS)
            ui.waitGone(companion, "the companion of the cancelled notification", E2eUi.CAPTURE_TIMEOUT_MS)
        }
    }

    @Test
    fun copyButtonCopiesExtractedCode() {
        postMatchingAlert()

        e2e.fixture.inShade {
            val copy = ui.str(R.string.quick_actions_button_copy)
            expandCompanion(copy)
            ui.click(companionAction(copy), "the companion's Copy button")
            ui.waitGone(companion, "the companion after Copy")
            ui.require(original, "the original fixture notification after Copy")
        }

        // Clipboard reads on API 29+ require focus. Instrumentation runs in the target app process.
        e2e.app.launch()
        val clipboard = checkNotNull(e2e.targetContext.getSystemService(ClipboardManager::class.java))
        ui.poll("the clipboard to contain the extracted code") {
            clipboard.primaryClip?.getItemAt(0)?.text?.toString() == code
        }
    }

    private fun postMatchingAlert(dismiss: Boolean = false) {
        e2e.app.launch()
        e2e.app.ensureFixtureMonitored()
        e2e.app.importAndActivate(buildRule(dismiss))
        e2e.fixture.postCustom(marker, title, "Code: $code. End.")
    }

    private fun buildRule(dismiss: Boolean): NotificationRule {
        val field = RuleField("code", "Code", method = RuleField.ExtractionMethod.TextBetweenAnchors("Code: ", ". End."))
        val textParams = mapOf(QUICK_ACTION_TEXT_KEY to "{{field.${field.id}}}")
        val quickActions = RuleAction.createQuickActions(
            id = "quick-actions",
            buttons = listOf(
                QuickActionButton(QuickActionKind.COPY, params = textParams),
                QuickActionButton(QuickActionKind.SHARE, params = textParams),
                QuickActionButton(QuickActionKind.DIAL, params = mapOf(QUICK_ACTION_NUMBER_KEY to "Unavailable")),
            ),
        )
        val actions = persistentListOf(RuleAction.createSaveData("extract-code", persistentListOf(field)), quickActions)
        return NotificationRule(
            id = marker,
            name = "${NotificappRobot.RULE_NAME_PREFIX} quick actions $marker",
            description = null,
            targetApps = persistentListOf(AppInfo(QaFixture.FIXTURE_PACKAGE, QaFixture.FIXTURE_LABEL)),
            conditions = persistentListOf(
                RuleCondition.ContentMatchCondition("title", MatchingCondition.TITLE, MatchingOperator.EQUALS, listOf(title)),
            ),
            actions = if (dismiss) actions.adding(RuleAction("dismiss", ActionType.DISMISS_NOTIFICATION)) else actions,
        )
    }

    private fun companionRow(): BySelector = By.res("com.android.systemui", "expandableNotificationRow").hasDescendant(By.text(companionTitle))

    private fun actionButton(): BySelector = By.res("android", "action0")

    private fun companionAction(label: String): BySelector = actionButton()
        .text(Pattern.compile(Pattern.quote(label), Pattern.CASE_INSENSITIVE or Pattern.UNICODE_CASE))
        .hasAncestor(companionRow())

    private fun expandCompanion(actionLabel: String) {
        ui.require(companion, "the Quick actions companion", E2eUi.CAPTURE_TIMEOUT_MS)
        val action = companionAction(actionLabel)
        if (!ui.has(action)) {
            val expand = By.res("android", "expand_button").hasAncestor(companionRow())
            ui.clickUntil(
                target = { ui.require(expand, "the companion's expand button") },
                expected = action,
                description = "the companion's action buttons",
            )
        }
    }
}
