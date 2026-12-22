package dev.gaferneira.notificapp.features.webhook.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.designsystem.theme.tokens
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.security.rememberDeviceCredentialPrompt
import dev.gaferneira.notificapp.domain.model.WebhookTestResult
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiEffect
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiEvent
import dev.gaferneira.notificapp.features.webhook.contract.WebhookEditorContract.UiState
import dev.gaferneira.notificapp.features.webhook.viewmodel.WebhookEditorViewModel
import kotlinx.coroutines.launch

/**
 * Webhook Editor screen: create/edit a webhook and send a one-shot test payload.
 *
 * @param webhookId The id of the webhook being edited, or null when creating a new one
 * @param onBackClick Back navigation callback
 * @param modifier Modifier for the screen
 * @param viewModel ViewModel for state management
 */
@Composable
fun WebhookEditorScreen(
    webhookId: String?,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WebhookEditorViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    // The latest test outcome stays visible in the Test card (the snackbar announces it once).
    var testResult by remember { mutableStateOf<WebhookTestResult?>(null) }

    LaunchedEffect(webhookId) {
        viewModel.onEvent(UiEvent.LoadWebhook(webhookId))
    }
    LaunchedEffect(uiState.isSending) {
        if (uiState.isSending) testResult = null
    }

    val localNetworkLauncher = rememberLocalNetworkPermissionLauncher { granted ->
        viewModel.onEvent(UiEvent.OnLocalNetworkPermissionResult(granted))
    }

    val requestCredential = rememberDeviceCredentialPrompt { viewModel.onEvent(UiEvent.OnDeviceCredentialResult(it)) }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.NavigateBack -> onBackClick()
            is UiEffect.ShowError -> {
                scope.launch { snackbarHostState.showSnackbar(effect.message.asString(context)) }
            }
            is UiEffect.ShowTestResult -> {
                testResult = effect.result
                scope.launch { snackbarHostState.showSnackbar(effect.result.message(context)) }
            }
            UiEffect.RequestDeviceCredential -> requestCredential(
                resources.getString(R.string.outbound_credential_title),
                resources.getString(R.string.webhook_credential_subtitle),
            )
            is UiEffect.RequestLocalNetworkPermission -> localNetworkLauncher()
        }
    }

    WebhookEditorScreenContent(
        uiState = uiState,
        onEvent = viewModel::onEvent,
        onBackClick = onBackClick,
        testResult = testResult,
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}

/**
 * Returns a function that asks for the Android 17 local-network permission and reports the result
 * through [onResult]. Below API 37 the permission does not exist, so it reports granted at once.
 */
@Composable
private fun rememberLocalNetworkPermissionLauncher(onResult: (Boolean) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission(), onResult)
    return {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) {
            onResult(true)
        } else {
            launcher.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
}

@Composable
internal fun WebhookEditorScreenContent(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
    testResult: WebhookTestResult? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val spacing = NotificappTheme.tokens.spacing
    val title = if (uiState.id != null) R.string.webhook_editor_title_edit else R.string.webhook_new
    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { WebhookTopBar(title = stringResource(title), onBackClick = onBackClick) },
    ) { padding ->
        val bodyModifier = Modifier
            .fillMaxSize()
            .padding(padding)
            .padding(horizontal = spacing.gutter, vertical = spacing.sm)
        if (uiState.isLoading) {
            WebhookEditorLoadingState(modifier = bodyModifier)
        } else {
            WebhookEditorForm(uiState = uiState, onEvent = onEvent, testResult = testResult, modifier = bodyModifier)
        }
    }
}

@Composable
private fun WebhookEditorForm(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    testResult: WebhookTestResult?,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .testTag(WebhookTestTags.EDITOR)
            .verticalScroll(rememberScrollState())
            .imePadding(),
        verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sectionGap),
    ) {
        EndpointSection(uiState = uiState, onEvent = onEvent)
        QueryParamsSection(uiState = uiState, onEvent = onEvent)
        HeadersSection(uiState = uiState, onEvent = onEvent)
        AuthSection(uiState = uiState, onEvent = onEvent)
        TestSection(
            isSending = uiState.isSending,
            testResult = testResult,
            onSendTest = { onEvent(UiEvent.OnSendTestClicked) },
        )
        if (uiState.errors.isNotEmpty()) ValidationErrorsCard(errors = uiState.errors)
        SaveButton(isSaving = uiState.isSaving, onSave = { onEvent(UiEvent.OnSave) })
    }
}
