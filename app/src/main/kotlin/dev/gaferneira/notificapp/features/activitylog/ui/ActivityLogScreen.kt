package dev.gaferneira.notificapp.features.activitylog.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.navigation.NavOptions
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.ListItem
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEffect
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEvent
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiState
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.VisitArgs
import dev.gaferneira.notificapp.features.activitylog.viewmodel.ActivityLogViewModel

/** Activity log: what the rules did and why, newest first. */
@Composable
fun ActivityLogScreen(
    navigateTo: (Screen, NavOptions?) -> Unit,
    navigateBack: () -> Unit,
    // Route args: the filters this visit starts with (e.g. Rule details' own rule).
    ruleId: String? = null,
    includeDryRun: Boolean = false,
    viewModel: ActivityLogViewModel = hiltViewModel<ActivityLogViewModel, ActivityLogViewModel.Factory> {
        it.create(VisitArgs(ruleId, includeDryRun))
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val items = viewModel.items.collectAsLazyPagingItems()

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.NavigateToRuleTrace -> navigateTo(Routes.ruleTrace(effect.ruleId, effect.notificationId), null)
        }
    }

    ActivityLogScreenContent(uiState = uiState, items = items, onEvent = viewModel::onEvent, navigateBack = navigateBack)
}

@Composable
internal fun ActivityLogScreenContent(
    uiState: UiState,
    items: LazyPagingItems<ListItem>,
    onEvent: (UiEvent) -> Unit,
    navigateBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    var showFilterSheet by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ActivityLogTopBar(
                activeFilterCount = uiState.activeFilterCount,
                onBackClick = navigateBack,
                onFilterClick = { showFilterSheet = true },
            )
        },
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(horizontal = tokens.spacing.gutter),
        ) {
            ActivityLogChips(uiState = uiState, onEvent = onEvent)
            ActivityLogBody(uiState = uiState, items = items, onEvent = onEvent)
        }
    }

    if (showFilterSheet) {
        ActivityLogFilterSheet(uiState = uiState, onEvent = onEvent, onDismiss = { showFilterSheet = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivityLogTopBar(
    activeFilterCount: Int,
    onBackClick: () -> Unit,
    onFilterClick: () -> Unit,
) {
    TopAppBar(
        title = {
            Text(
                text = stringResource(R.string.activity_log_title),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
        },
        navigationIcon = {
            IconButton(onClick = onBackClick) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.activity_log_back),
                )
            }
        },
        actions = {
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
                    Icon(imageVector = Icons.Default.Tune, contentDescription = stringResource(R.string.activity_log_filter_cd))
                }
            }
        },
    )
}
