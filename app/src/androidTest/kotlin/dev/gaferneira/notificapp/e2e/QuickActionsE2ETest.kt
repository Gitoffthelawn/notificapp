package dev.gaferneira.notificapp.e2e

import android.content.ClipboardManager
import android.content.Intent
import androidx.core.content.FileProvider
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import dev.gaferneira.notificapp.MainActivity
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.rulesharing.RuleFile
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec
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
        importAndActivate(buildRule(dismiss))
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

    /** Seeds the exact action configuration through the same file import used by the app. */
    private fun importAndActivate(rule: NotificationRule) {
        val context = e2e.targetContext
        val directory = context.cacheDir.resolve("rule-exports").apply { mkdirs() }
        val file = directory.resolve(RuleFile.fileName(rule.name))
        try {
            file.writeText(RuleJsonCodec.encode(rule))
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            context.startActivity(
                Intent(Intent.ACTION_VIEW).setClass(context, MainActivity::class.java)
                    .setDataAndType(uri, RuleFile.MIME_TYPE)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION),
            )
            ui.require(ui.text(R.string.rules_import_title, rule.name), "the rule import confirmation")
            ui.click(ui.text(R.string.rules_import_confirm), "Import rule")
            ui.clickUntil(
                target = { ui.scrollTo(By.text(rule.name), "the imported rule") },
                expected = ui.text(R.string.rule_details_go_live),
                description = "the imported rule's details",
            )
            activateImportedRule()
        } finally {
            file.delete()
        }
    }

    private fun activateImportedRule() {
        val goLive = ui.text(R.string.rule_details_go_live)
        val dialog = ui.text(R.string.rule_details_go_live_dialog_title)
        ui.clickUntil(
            target = { ui.require(goLive, "Go live on rule details") },
            expected = dialog,
            description = "the Go live confirmation",
        )
        ui.retryOnStale { ui.bottomMost(goLive, "Go live in the confirmation dialog").click() }
        ui.waitGone(dialog, "the Go live confirmation")
        ui.require(ui.text(R.string.rule_details_status_active), "the live rule status")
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
