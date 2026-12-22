package dev.gaferneira.notificapp.features.notificationdetail.ui

import android.content.res.Configuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ExtractedDataUpdate
import dev.gaferneira.notificapp.domain.model.ExtractionPreview
import dev.gaferneira.notificapp.domain.model.FieldChange
import dev.gaferneira.notificapp.domain.model.FieldDiff
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleField.FieldType
import dev.gaferneira.notificapp.domain.model.RuleMatchPreview
import dev.gaferneira.notificapp.domain.model.UnmatchedExecution
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExecutionWithDetails
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.ExtractedFieldDisplay
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.LoadStatus
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.NotRunReason
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.NotRunRuleUi
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.NotRunStatus
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.RuleRef
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.TriggeredActionDisplay
import dev.gaferneira.notificapp.features.notificationdetail.contract.NotificationDetailContract.UiState
import dev.gaferneira.notificapp.features.notificationdetail.ui.components.TestRulesPreviewContent
import dev.gaferneira.notificapp.features.notificationdetail.viewmodel.summarizeOutcome

private val sampleNotification = Notification(
    id = "n1",
    packageName = "com.example.bank",
    appName = "Example Bank",
    title = "Card purchase",
    content = "You spent \$42.50 at Corner Cafe on card ending 1234. Available balance: \$1,203.10. Tap to see your recent transactions and manage your card settings.",
    rawContent = "Card purchase You spent \$42.50 at Corner Cafe on card ending 1234.",
    timestamp = System.currentTimeMillis() - 3 * 60 * 60 * 1000L,
    utcOffsetMinutes = 0,
)

@Suppress("LongParameterList") // preview builder: one defaulted knob per scenario
private fun sampleDetails(
    id: String,
    name: String,
    ruleDeleted: Boolean = false,
    dryRun: Boolean = false,
    failedAction: Boolean = false,
    amount: String = "42.50",
) = ExecutionWithDetails(
    execution = RuleExecution(
        id = id,
        notificationId = "n1",
        ruleId = "r-$id".takeUnless { ruleDeleted },
        ruleName = name,
        actionResults = emptyList(),
        wasDryRun = dryRun,
    ),
    ruleId = "r-$id".takeUnless { ruleDeleted },
    ruleName = name,
    extractedFields = if (dryRun) {
        emptyList()
    } else {
        listOf(
            ExtractedFieldDisplay("amount", "Amount", FieldType.NUMBER, amount),
            ExtractedFieldDisplay("merchant", "Merchant", FieldType.STRING, "Corner Cafe"),
        )
    },
    triggeredActions = listOf(
        TriggeredActionDisplay("a1", ActionType.SAVE_DATA, if (dryRun) null else ActionOutcome.SUCCESS),
        TriggeredActionDisplay(
            "a2",
            ActionType.DISMISS_NOTIFICATION,
            if (dryRun) {
                null
            } else if (failedAction) {
                ActionOutcome.FAILED
            } else {
                ActionOutcome.SUCCESS
            },
        ),
    ),
)

private val notRunRules = listOf(
    NotRunRuleUi("n-1", "Large spends", NotRunReason.ConditionFailed(null, noneMatched = false, fieldNames = emptyMap())),
    NotRunRuleUi("n-2", "Night mode alerts", NotRunReason.Off),
    NotRunRuleUi("n-3", "Everything but Example Bank", NotRunReason.ExcludedApp),
    NotRunRuleUi("n-4", "Weekend spends", NotRunReason.WouldMatchNow(ruleChanged = true)),
    NotRunRuleUi("n-5", "Card activity", NotRunReason.Inconclusive),
    NotRunRuleUi("n-6", "Travel purchases", NotRunReason.ConditionFailed(null, noneMatched = true, fieldNames = emptyMap())),
    NotRunRuleUi("n-7", "Cash withdrawals", NotRunReason.Other),
)

private fun loadedState(
    executions: List<ExecutionWithDetails>,
    rulesNotRun: List<NotRunRuleUi> = emptyList(),
    notRunStatus: NotRunStatus = NotRunStatus.LOADED,
    notification: Notification = sampleNotification,
    redactedByRule: RuleRef? = null,
) = UiState(
    loadStatus = LoadStatus.LOADED,
    notification = notification,
    executions = executions,
    outcome = summarizeOutcome(executions),
    rulesNotRun = rulesNotRun,
    notRunStatus = notRunStatus,
    redactedByRule = redactedByRule,
)

private val matchedState = loadedState(
    executions = listOf(
        sampleDetails("e1", "Bank purchases"),
        sampleDetails("e2", "Open purchases", amount = "42.5").copy(
            triggeredActions = listOf(TriggeredActionDisplay("a3", ActionType.OPEN_NOTIFICATION, ActionOutcome.SUCCESS)),
        ),
        sampleDetails("e3", "Trial alerts", dryRun = true),
        sampleDetails("e4", "Old promo cleaner", ruleDeleted = true),
    ),
    rulesNotRun = notRunRules,
)

private val samplePreview = ExtractionPreview(
    matches = listOf(
        RuleMatchPreview(
            ruleId = "r-e1",
            ruleName = "Bank purchases",
            isDryRun = false,
            executionId = "e1",
            fieldDiffs = listOf(
                FieldDiff("amount", "Amount", FieldType.NUMBER, "42.50", "42.50", FieldChange.UNCHANGED),
                FieldDiff("merchant", "Merchant", FieldType.STRING, "Corner", "Corner Cafe", FieldChange.CHANGED),
                FieldDiff("card", "Card", FieldType.STRING, null, "1234", FieldChange.NEW),
                FieldDiff("old", "Category", FieldType.STRING, "Food", null, FieldChange.REMOVED),
            ),
            actionTypes = listOf(ActionType.SAVE_DATA, ActionType.DISMISS_NOTIFICATION),
            update = ExtractedDataUpdate("e1", emptyList(), emptyMap()),
        ),
        RuleMatchPreview(
            ruleId = "r-new",
            ruleName = "Large spends",
            isDryRun = true,
            executionId = null,
            fieldDiffs = emptyList(),
            actionTypes = listOf(ActionType.FLASH_ALERT),
            update = null,
        ),
    ),
    noLongerMatching = listOf(UnmatchedExecution("e9", "r-9", "Old rule"), UnmatchedExecution("e8", "r-8", null)),
)

@Composable
private fun PreviewContent(state: UiState, isAppLaunchable: Boolean = true) {
    NotificappTheme {
        NotificationDetailScreenContent(
            uiState = state,
            snackbarHostState = remember { SnackbarHostState() },
            isAppLaunchable = isAppLaunchable,
            onEvent = {},
        )
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun MatchedWithDryRunPreview() = PreviewContent(matchedState)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun FailedActionPreview() = PreviewContent(
    loadedState(
        executions = listOf(sampleDetails("e1", "Bank purchases", failedAction = true)),
        rulesNotRun = notRunRules.take(2),
    ),
)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun NothingRanWithReasonsPreview() = PreviewContent(loadedState(executions = emptyList(), rulesNotRun = notRunRules))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun NoRulesCoverTheAppPreview() = PreviewContent(loadedState(executions = emptyList()))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun RedactedPreview() = PreviewContent(
    loadedState(
        executions = listOf(sampleDetails("e1", "Bank purchases")),
        notification = sampleNotification.copy(title = null, content = null, rawContent = ""),
        redactedByRule = RuleRef("r-e1", "Bank purchases"),
    ),
)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun NotRunFailedPreview() = PreviewContent(
    loadedState(executions = listOf(sampleDetails("e1", "Bank purchases")), notRunStatus = NotRunStatus.FAILED),
)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotRunLoadingPreview() = PreviewContent(loadedState(executions = emptyList(), notRunStatus = NotRunStatus.LOADING))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotificationDetailGonePreview() = PreviewContent(UiState(loadStatus = LoadStatus.NOT_FOUND))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotificationDetailErrorPreview() = PreviewContent(UiState(loadStatus = LoadStatus.ERROR))

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun NotificationDetailLoadingPreview() = PreviewContent(UiState())

@Preview(showBackground = true)
@Composable
private fun TestRulesPreviewSheetPreview() {
    NotificappTheme {
        TestRulesPreviewContent(
            preview = samplePreview,
            failure = null,
            canApply = true,
            isApplying = false,
            onApply = {},
            onRetry = {},
        )
    }
}

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, fontScale = 1.6f)
@Composable
private fun TestRulesPreviewSheetDarkLargeFontPreview() {
    NotificappTheme {
        TestRulesPreviewContent(
            preview = samplePreview,
            failure = null,
            canApply = true,
            isApplying = true,
            onApply = {},
            onRetry = {},
        )
    }
}
