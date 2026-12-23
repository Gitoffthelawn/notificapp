package dev.gaferneira.notificapp.features.activitylog.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.itemContentType
import androidx.paging.compose.itemKey
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AttentionRow
import dev.gaferneira.notificapp.core.designsystem.component.EmptyStateMessage
import dev.gaferneira.notificapp.core.designsystem.component.ErrorStateCard
import dev.gaferneira.notificapp.core.designsystem.component.FilterEmptyState
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.groupedRowPosition
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.text.dayLabel
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.ListItem
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEvent
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiState

/** What fills the area under the chips: loading, error, one of the empty states or the list. */
@Composable
internal fun ActivityLogBody(
    uiState: UiState,
    items: LazyPagingItems<ListItem>,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    when {
        items.loadState.refresh is LoadState.Error -> ErrorStateCard(
            title = stringResource(R.string.activity_log_error),
            message = stringResource(R.string.activity_log_error_message),
            retryLabel = stringResource(R.string.activity_log_retry),
            onRetry = { items.retry() },
            isRetrying = false,
            modifier = modifier.padding(top = NotificappTheme.tokens.spacing.sm),
        )
        items.itemCount > 0 -> ActivityLogList(uiState = uiState, items = items, onEvent = onEvent, modifier = modifier)
        items.loadState.refresh is LoadState.Loading || uiState.hasExecutions == null -> Box(modifier.fillMaxSize(), Alignment.Center) {
            CircularProgressIndicator()
        }
        else -> ActivityLogEmpty(uiState = uiState, onEvent = onEvent, modifier = modifier)
    }
}

/**
 * Three different nothings: nothing recorded yet, filters that match nothing, or (with the default
 * filters) only test-mode runs, which clearing the filters would not reveal.
 */
@Composable
internal fun ActivityLogEmpty(uiState: UiState, onEvent: (UiEvent) -> Unit, modifier: Modifier = Modifier) {
    when {
        uiState.hasExecutions == false -> EmptyStateMessage(
            title = stringResource(R.string.activity_log_empty_title),
            message = stringResource(R.string.activity_log_empty_message),
            modifier = modifier,
            icon = Icons.Outlined.History,
        )
        uiState.isFiltered -> FilterEmptyState(onClearFilters = { onEvent(UiEvent.OnClearFilters) }, modifier = modifier)
        else -> EmptyStateMessage(
            title = stringResource(R.string.activity_log_dry_only_title),
            message = stringResource(R.string.activity_log_dry_only_message),
            modifier = modifier,
            icon = Icons.Outlined.Science,
            actionLabel = stringResource(R.string.activity_log_dry_only_action),
            onAction = { onEvent(UiEvent.OnDryRunChange(true)) },
        )
    }
}

/** The runs under their day headers, each day drawn as one grouped card; neighbours are read with `peek`. */
@Composable
private fun ActivityLogList(
    uiState: UiState,
    items: LazyPagingItems<ListItem>,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = tokens.spacing.lg)) {
        items(
            count = items.itemCount,
            key = items.itemKey { it.listKey() },
            contentType = items.itemContentType { it::class.simpleName },
        ) { index ->
            when (val item = items[index]) {
                is ListItem.DayHeader -> SectionHeader(
                    title = dayLabel(item.epochDay),
                    modifier = Modifier.padding(
                        top = if (index == 0) tokens.spacing.xs else tokens.spacing.sectionGap,
                        bottom = tokens.spacing.headerGap,
                    ),
                )
                is ListItem.Run -> ActivityLogRow(
                    entry = item.entry,
                    muteWindow = { actionId -> uiState.muteWindow(item.entry, actionId) },
                    position = groupedRowPosition(
                        hasRowAbove = index > 0 && items.peek(index - 1) is ListItem.Run,
                        hasRowBelow = index < items.itemCount - 1 && items.peek(index + 1) is ListItem.Run,
                    ),
                    onClick = { onEvent(UiEvent.OnRunClick(item.entry)) },
                )
                null -> Unit
            }
        }

        when (items.loadState.append) {
            LoadState.Loading -> item(key = "append-loading") {
                Box(Modifier.fillMaxWidth().padding(tokens.spacing.md), Alignment.Center) { CircularProgressIndicator() }
            }
            is LoadState.Error -> item(key = "append-error") {
                AttentionRow(
                    text = stringResource(R.string.activity_log_error),
                    onClick = { items.retry() },
                    modifier = Modifier.padding(top = tokens.spacing.sm),
                )
            }
            else -> Unit
        }
    }
}

private fun ListItem.listKey(): String = when (this) {
    is ListItem.DayHeader -> "day-$epochDay"
    is ListItem.Run -> entry.executionId
}
