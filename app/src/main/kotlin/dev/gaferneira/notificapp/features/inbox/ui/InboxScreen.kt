package dev.gaferneira.notificapp.features.inbox.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.navigation.MainBottomNav
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.core.ui.utils.OnResumeEffect
import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter
import dev.gaferneira.notificapp.features.inbox.contract.InboxEffect
import dev.gaferneira.notificapp.features.inbox.contract.InboxEvent
import dev.gaferneira.notificapp.features.inbox.contract.InboxListItem
import dev.gaferneira.notificapp.features.inbox.contract.InboxUiState
import dev.gaferneira.notificapp.features.inbox.contract.NotificationItem
import dev.gaferneira.notificapp.features.inbox.viewmodel.InboxViewModel
import dev.gaferneira.notificapp.features.inbox.viewmodel.InboxVisitArgs
import dev.gaferneira.notificapp.util.openNotificationListenerSettings

/**
 * Inbox screen: the captured notifications, newest first, grouped by day, each with what the rules
 * did with it. Paging 3 loads them in pages; the day headers come from `insertSeparators` in the
 * ViewModel.
 */
@Composable
fun InboxScreen(
    navigateTo: (Screen, NavOptions?) -> Unit,
    navigateBack: () -> Unit,
    // Route arg: a per-visit status override (e.g. Home's "Rules fired" tile), seeded at ViewModel creation.
    initialStatus: NotificationStatusFilter? = null,
    // Route arg: a per-visit date window (e.g. Home's "Last 7 days" tiles), seeded at ViewModel creation.
    since: Long? = null,
    // Route arg: a per-visit app limit (e.g. Insights' top apps), seeded at ViewModel creation.
    app: String? = null,
    viewModel: InboxViewModel = hiltViewModel<InboxViewModel, InboxViewModel.Factory> { it.create(InboxVisitArgs(initialStatus, since, app)) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val notifications = viewModel.notifications.collectAsLazyPagingItems()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is InboxEffect.NavigateToNotificationDetail ->
                navigateTo(Routes.notificationDetails(effect.notificationId), null)

            is InboxEffect.ShowError -> snackbarHostState.showSnackbar(effect.message)

            is InboxEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message.asString(context))
        }
    }

    // Re-check listener status when returning to the inbox (e.g. from system settings)
    OnResumeEffect { viewModel.onEvent(InboxEvent.OnResume) }

    InboxScreenContent(
        uiState = uiState,
        notifications = notifications,
        onEvent = viewModel::onEvent,
        navigateTo = navigateTo,
        navigateBack = navigateBack,
        snackbarHostState = snackbarHostState,
    )
}

@Composable
internal fun InboxScreenContent(
    uiState: InboxUiState,
    notifications: LazyPagingItems<InboxListItem>,
    onEvent: (InboxEvent) -> Unit,
    navigateTo: (Screen, NavOptions?) -> Unit,
    navigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val tokens = NotificappTheme.tokens
    var showFilterSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val enableAccess = { openNotificationListenerSettings(context) }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            InboxScreenTopBar(
                uiState = uiState,
                notifications = notifications,
                onEvent = onEvent,
                onFilterClick = { showFilterSheet = true },
                onBackClick = navigateBack,
            )
        },
        bottomBar = {
            MainBottomNav(
                selectedDestination = null,
                navigateTo = navigateTo,
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = tokens.spacing.gutter),
        ) {
            InboxHeader(uiState = uiState, onEvent = onEvent, onEnableAccessClick = enableAccess)
            Spacer(modifier = Modifier.height(tokens.spacing.sm))
            InboxBody(
                notifications = notifications,
                expandedRuns = uiState.expandedRuns,
                selection = uiState.toSelectionActions(onEvent),
                onToggleRun = { onEvent(InboxEvent.OnRunToggled(it)) },
                isNotificationListenerActive = uiState.isNotificationListenerActive,
                isFilteredOrSearching = uiState.filter.isActive() || uiState.searchQuery.isNotBlank(),
                onClearFilters = { onEvent(InboxEvent.OnClearFilters) },
                onEnableAccessClick = enableAccess,
            )
        }

        InboxSelectionDialogs(uiState = uiState, onEvent = onEvent)

        if (showFilterSheet) {
            InboxFilterBottomSheet(
                currentFilter = uiState.filter,
                searchQuery = uiState.searchQuery,
                onFilterApplied = {
                    onEvent(InboxEvent.OnFilterChange(it))
                    showFilterSheet = false
                },
                onDismiss = { showFilterSheet = false },
            )
        }
    }
}

/** Every notification currently loaded in the list (no page loads are triggered), for "select all". */
private fun LazyPagingItems<InboxListItem>.loadedNotifications(): List<NotificationItem> = (0 until itemCount).mapNotNull { (peek(it) as? InboxListItem.NotificationRow)?.notification }

/** The contextual selection bar while multi-selecting, the regular Inbox bar otherwise. */
@Composable
private fun InboxScreenTopBar(
    uiState: InboxUiState,
    notifications: LazyPagingItems<InboxListItem>,
    onEvent: (InboxEvent) -> Unit,
    onFilterClick: () -> Unit,
    onBackClick: () -> Unit,
) {
    if (uiState.isSelecting) {
        InboxSelectionTopBar(
            uiState = uiState,
            loadedNotifications = { notifications.loadedNotifications() },
            onEvent = onEvent,
        )
    } else {
        InboxTopBar(
            activeFilterCount = uiState.filter.activeFilterCount(),
            search = rememberInboxSearchState(query = uiState.searchQuery, onEvent = onEvent),
            onFilterClick = onFilterClick,
            onBackClick = onBackClick,
        )
    }
}

/** The search opens from its button and stays open while it has a query; closing it (or system back) clears the query. */
@Composable
private fun rememberInboxSearchState(query: String, onEvent: (InboxEvent) -> Unit): InboxSearchState {
    var opened by rememberSaveable { mutableStateOf(false) }
    var requestFocus by remember { mutableStateOf(false) }
    val search = InboxSearchState(
        isOpen = opened || query.isNotEmpty(),
        query = query,
        requestFocus = requestFocus,
        onOpen = {
            opened = true
            requestFocus = true
        },
        onClose = {
            opened = false
            requestFocus = false
            if (query.isNotEmpty()) onEvent(InboxEvent.OnSearchQueryChange(""))
        },
        onQueryChange = { onEvent(InboxEvent.OnSearchQueryChange(it)) },
    )
    BackHandler(enabled = search.isOpen, onBack = search.onClose)
    return search
}
