package dev.gaferneira.notificapp.features.inbox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AttentionRow
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.component.SearchField
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter
import dev.gaferneira.notificapp.features.inbox.contract.InboxEvent
import dev.gaferneira.notificapp.features.inbox.contract.InboxFilterChip
import dev.gaferneira.notificapp.features.inbox.contract.InboxUiState
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * "Inbox" with a back arrow, a search button and the filter button, badged with how many filter dimensions are
 * active. While [search] is open its field takes the place of the title and the back arrow closes it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun InboxTopBar(
    activeFilterCount: Int,
    search: InboxSearchState,
    onFilterClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopAppBar(
        modifier = modifier,
        title = {
            if (search.isOpen) {
                InboxSearchField(search)
            } else {
                Text(
                    text = stringResource(R.string.inbox_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        navigationIcon = {
            IconButton(onClick = if (search.isOpen) search.onClose else onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(if (search.isOpen) R.string.inbox_search_close else R.string.inbox_back_cd),
                )
            }
        },
        actions = {
            if (!search.isOpen) {
                IconButton(onClick = search.onOpen) {
                    Icon(imageVector = Icons.Default.Search, contentDescription = stringResource(R.string.inbox_search_open))
                }
            }
            BadgedBox(
                badge = {
                    if (activeFilterCount > 0) {
                        Badge { Text(activeFilterCount.toString(), style = MaterialTheme.typography.labelSmall) }
                    }
                },
            ) {
                val activeDescription = if (activeFilterCount > 0) {
                    pluralStringResource(R.plurals.rules_filter_active_state, activeFilterCount, activeFilterCount)
                } else {
                    null
                }
                IconButton(
                    onClick = onFilterClick,
                    modifier = Modifier.semantics { activeDescription?.let { stateDescription = it } },
                ) {
                    Icon(imageVector = Icons.Default.Tune, contentDescription = stringResource(R.string.inbox_filter_cd))
                }
            }
        },
    )
}

/** What the search in the Inbox top bar shows and does. [requestFocus] is true only right after the user opened it. */
internal data class InboxSearchState(
    val isOpen: Boolean,
    val query: String,
    val requestFocus: Boolean,
    val onOpen: () -> Unit,
    val onClose: () -> Unit,
    val onQueryChange: (String) -> Unit,
)

/** Takes the focus (and the keyboard) when just opened, but not when the user comes back to a search in progress. */
@Composable
private fun InboxSearchField(search: InboxSearchState) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(search.requestFocus) {
        if (search.requestFocus) focusRequester.requestFocus()
    }
    SearchField(
        query = search.query,
        onQueryChange = search.onQueryChange,
        placeholder = stringResource(R.string.inbox_search_hint),
        clearContentDescription = stringResource(R.string.inbox_search_clear),
        modifier = Modifier.focusRequester(focusRequester),
    )
}

/** Permission row (only while listener access is off) and the quick-filter chips; they stay put while the list scrolls. */
@Composable
internal fun InboxHeader(
    uiState: InboxUiState,
    onEvent: (InboxEvent) -> Unit,
    onEnableAccessClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        if (!uiState.isNotificationListenerActive) {
            AttentionRow(text = stringResource(R.string.inbox_permission_banner), onClick = onEnableAccessClick)
        }
        InboxQuickFilterRow(uiState = uiState, onEvent = onEvent)
    }
}

private data class QuickStatus(val status: NotificationStatusFilter, val label: String)

/**
 * Status chips (single-select: All / Handled / Not handled) followed by one dismissible chip per
 * active "since" window and app. The chips are shortcuts into the same [InboxFilter][dev.gaferneira.notificapp.features.inbox.contract.InboxFilter]
 * the filter sheet edits, so they always agree with it.
 */
@Composable
private fun InboxQuickFilterRow(uiState: InboxUiState, onEvent: (InboxEvent) -> Unit, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val filter = uiState.filter
    val statuses = listOf(
        QuickStatus(NotificationStatusFilter.ALL, stringResource(R.string.status_all)),
        QuickStatus(NotificationStatusFilter.PROCESSED, stringResource(R.string.inbox_quick_handled)),
        QuickStatus(NotificationStatusFilter.UNPROCESSED, stringResource(R.string.inbox_quick_not_handled)),
    )
    val dismissible = filter.activeChips().filter { it !is InboxFilterChip.Status }
    val locale = LocalConfiguration.current.locales[0]
    val zone = remember { ZoneId.systemDefault() }
    val dateFormatter = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    LazyRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(items = statuses, key = { "status_${it.status}" }) { item ->
            QuickFilterChip(
                label = item.label,
                selected = filter.status == item.status,
                onClick = { onEvent(InboxEvent.OnFilterChange(filter.copy(status = item.status))) },
                role = Role.RadioButton,
            )
        }
        items(items = dismissible, key = { it.key() }) { chip ->
            val label = chip.label(uiState.appNames) { since -> dateFormatter.format(Instant.ofEpochMilli(since).atZone(zone)) }
            val removeDescription = stringResource(R.string.rules_filter_chip_remove_cd, label)
            QuickFilterChip(
                label = label,
                selected = true,
                onClick = { onEvent(InboxEvent.OnRemoveFilter(chip)) },
                modifier = Modifier.semantics { contentDescription = removeDescription },
                showDismissIcon = true,
                role = Role.Button,
            )
        }
    }
}

/** A string key: lazy item keys must be saveable, which a data class is not. */
private fun InboxFilterChip.key(): String = when (this) {
    is InboxFilterChip.Status -> "status"
    is InboxFilterChip.App -> "app_$packageName"
    is InboxFilterChip.Since -> "since"
}

@Composable
private fun InboxFilterChip.label(appNames: Map<String, String>, formatDate: (Long) -> String): String = when (this) {
    is InboxFilterChip.Status -> stringResource(
        if (status == NotificationStatusFilter.PROCESSED) R.string.inbox_quick_handled else R.string.inbox_quick_not_handled,
    )
    is InboxFilterChip.App -> appNames[packageName] ?: packageName
    is InboxFilterChip.Since -> stringResource(R.string.inbox_filter_chip_since, formatDate(since))
}
