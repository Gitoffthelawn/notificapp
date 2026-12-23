package dev.gaferneira.notificapp.features.activitylog.ui

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActionResultReason
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.ActionKey
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.ListItem
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.RuleOption
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.flow.flowOf

private const val PREVIEW_TIME = 1_767_268_800_000L // 2026-01-01T12:00:00Z

private fun previewEntry(
    id: String,
    ruleName: String,
    actions: List<ActionResult>,
    ruleId: String? = "r1",
    wasDryRun: Boolean = false,
) = ActivityLogEntry(
    executionId = id,
    ruleId = ruleId,
    ruleName = ruleName,
    notificationId = "n$id",
    packageName = "com.example.chat",
    appName = "Chat",
    createdAt = PREVIEW_TIME,
    wasDryRun = wasDryRun,
    actions = actions,
)

private val previewItems = listOf(
    ListItem.DayHeader(PREVIEW_TIME / 86_400_000L),
    ListItem.Run(
        previewEntry(
            "1",
            "Quiet busy group chats while I am working",
            listOf(
                ActionResult("mute", ActionType.MUTE_NOTIFICATION, ActionOutcome.SUCCESS, ActionResultReason.REPEAT_MUTED),
                ActionResult("flash", ActionType.FLASH_ALERT, ActionOutcome.SUPPRESSED),
                ActionResult("hook", ActionType.SEND_WEBHOOK, ActionOutcome.FAILED),
            ),
        ),
    ),
    ListItem.Run(previewEntry("2", "Dismiss promotions", listOf(ActionResult("d", ActionType.DISMISS_NOTIFICATION, null)), wasDryRun = true)),
    ListItem.Run(previewEntry("3", "Old rule", emptyList(), ruleId = null)),
)

private val previewState = UiState(
    hasExecutions = true,
    rules = persistentListOf(RuleOption("r1", "Quiet busy group chats")),
    muteWindows = persistentMapOf(ActionKey("r1", "mute") to 10),
)

@Composable
private fun ScreenPreviewContent(uiState: UiState = previewState, items: List<ListItem> = previewItems) {
    NotificappTheme {
        val done = LoadState.NotLoading(endOfPaginationReached = true)
        val data = remember(items) { flowOf(PagingData.from(items, LoadStates(done, done, done))) }
        ActivityLogScreenContent(uiState = uiState, items = data.collectAsLazyPagingItems(), onEvent = {}, navigateBack = {})
    }
}

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Narrow Spanish", showBackground = true, widthDp = 320, locale = "es")
@Preview(name = "Large font", showBackground = true, fontScale = 1.6f)
@Composable
private fun ActivityLogListPreview() = ScreenPreviewContent()

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Narrow Spanish", showBackground = true, widthDp = 320, locale = "es")
@Composable
private fun ActivityLogNothingYetPreview() = ScreenPreviewContent(UiState(hasExecutions = false), emptyList())

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun ActivityLogNoMatchPreview() = ScreenPreviewContent(
    UiState(hasExecutions = true, filter = ActivityLogFilter(outcome = ActionOutcome.FAILED)),
    emptyList(),
)

@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Narrow Spanish", showBackground = true, widthDp = 320, locale = "es")
@Composable
private fun ActivityLogFilterSheetPreview() {
    NotificappTheme {
        ActivityLogFilterContent(uiState = previewState, onEvent = {}, onDone = {})
    }
}
