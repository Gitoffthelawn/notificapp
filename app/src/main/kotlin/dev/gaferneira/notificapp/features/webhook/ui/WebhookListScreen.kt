package dev.gaferneira.notificapp.features.webhook.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AccentActionButton
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.designsystem.theme.tokens
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.features.webhook.contract.WebhookListContract.UiEffect
import dev.gaferneira.notificapp.features.webhook.contract.WebhookListContract.UiEvent
import dev.gaferneira.notificapp.features.webhook.contract.WebhookListContract.UiState
import dev.gaferneira.notificapp.features.webhook.viewmodel.WebhookListViewModel

/**
 * Webhook List screen: view, edit, and delete user-defined webhooks.
 *
 * @param onBackClick Back navigation callback
 * @param modifier Modifier for the screen
 * @param viewModel ViewModel for state management
 */
@Composable
fun WebhookListScreen(
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WebhookListViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.NavigateToEditor -> Unit // navigation handled via NavigationHandler
            is UiEffect.ShowError -> snackbarHostState.showSnackbar(effect.message.asString(context))
            is UiEffect.ShowMessage -> snackbarHostState.showSnackbar(effect.message.asString(context))
        }
    }

    WebhookListScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBackClick = onBackClick,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

@Composable
internal fun WebhookListScreenContent(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { WebhookTopBar(title = stringResource(R.string.webhook_list_title), onBackClick = onBackClick) },
        floatingActionButton = {
            AccentActionButton(
                contentDescription = stringResource(R.string.webhook_list_add),
                onClick = { onEvent(UiEvent.OnAddClicked) },
                modifier = Modifier.testTag(WebhookTestTags.ADD),
            )
        },
    ) { padding ->
        WebhookListBody(uiState = uiState, onEvent = onEvent, contentPadding = padding)
    }

    if (uiState.pendingDeleteId != null) {
        DeleteWebhookDialog(
            onConfirm = { onEvent(UiEvent.OnConfirmDelete) },
            onDismiss = { onEvent(UiEvent.OnDismissDeleteConfirmation) },
        )
    }
}

@Composable
private fun WebhookListBody(uiState: UiState, onEvent: (UiEvent) -> Unit, contentPadding: PaddingValues) {
    val spacing = NotificappTheme.tokens.spacing
    val bodyModifier = Modifier.fillMaxSize().padding(contentPadding)
    when {
        uiState.isLoading -> WebhookListLoadingState(
            modifier = bodyModifier.padding(horizontal = spacing.gutter, vertical = spacing.sm),
        )
        uiState.webhooks.isEmpty() && uiState.error != null -> WebhookListErrorState(modifier = bodyModifier)
        uiState.webhooks.isEmpty() -> WebhookListEmptyState(onAddClick = { onEvent(UiEvent.OnAddClicked) }, modifier = bodyModifier)
        else -> Box(modifier = bodyModifier) {
            WebhookListCard(
                webhooks = uiState.webhooks,
                queuedCounts = uiState.queuedCounts,
                onEdit = { onEvent(UiEvent.OnEditClicked(it)) },
                onDelete = { onEvent(UiEvent.OnDeleteClicked(it)) },
                onRetry = { onEvent(UiEvent.OnRetryClicked(it)) },
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = spacing.gutter, vertical = spacing.sm),
            )
        }
    }
}
