package dev.gaferneira.notificapp.features.backup.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.backup.BackupFile
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.security.rememberDeviceCredentialPrompt
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiEffect
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiEvent
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiState
import dev.gaferneira.notificapp.features.backup.viewmodel.BackupViewModel

/** Backup & restore screen: create an encrypted backup of the app, or restore one (replacing all current data). */
@Composable
fun BackupScreen(
    modifier: Modifier = Modifier,
    viewModel: BackupViewModel = hiltViewModel(),
) {
    val resources = LocalResources.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val createLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BackupFile.MIME_TYPE),
    ) { uri -> viewModel.onEvent(UiEvent.OnCreateDestinationChosen(uri?.toString())) }
    // "*/*": providers often hide the custom type; the file is sniffed by its magic header instead.
    val openLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri -> viewModel.onEvent(UiEvent.OnRestoreFileChosen(uri?.toString())) }

    val requestCredential = rememberDeviceCredentialPrompt { viewModel.onEvent(UiEvent.DeviceCredentialResult(it)) }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            UiEffect.RequestDeviceCredential -> requestCredential(
                resources.getString(R.string.outbound_credential_title),
                resources.getString(R.string.backup_credential_subtitle),
            )
            is UiEffect.LaunchCreateDocument -> createLauncher.launch(effect.fileName)
            UiEffect.LaunchOpenDocument -> openLauncher.launch(arrayOf("*/*"))
        }
    }

    // Leaving mid-operation would orphan a half-written file or a transaction in flight.
    BackHandler(enabled = uiState.isBusy) {}

    BackupScreenContent(uiState = uiState, onEvent = viewModel::onEvent, modifier = modifier)
}

@Composable
internal fun BackupScreenContent(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = NotificappTheme.tokens.spacing
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = { BackupTopBar(backEnabled = !uiState.isBusy, onBackClick = { onEvent(UiEvent.OnBackClicked) }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.gutter, vertical = spacing.sm),
            verticalArrangement = Arrangement.spacedBy(spacing.sectionGap),
        ) {
            CreateSection(uiState = uiState, onEvent = onEvent)
            RestoreSection(uiState = uiState, onEvent = onEvent)
        }
    }

    if (uiState.showRestoreConfirmation) {
        RestoreConfirmationDialog(
            includesHistory = uiState.restoreHistory,
            onConfirm = { onEvent(UiEvent.OnRestoreConfirmed) },
            onDismiss = { onEvent(UiEvent.OnRestoreDismissed) },
        )
    }
}
