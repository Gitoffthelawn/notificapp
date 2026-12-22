package dev.gaferneira.notificapp.features.backup.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.backup.BackupCrypto
import dev.gaferneira.notificapp.core.backup.BackupFailure
import dev.gaferneira.notificapp.core.backup.BackupFile
import dev.gaferneira.notificapp.core.backup.BackupFileStore
import dev.gaferneira.notificapp.core.backup.ExternalBackupFileInbox
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.messaging.AppMessenger
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.domain.DeviceCredentialStatus
import dev.gaferneira.notificapp.domain.model.BackupEnvelope
import dev.gaferneira.notificapp.domain.model.BackupHint
import dev.gaferneira.notificapp.domain.model.BackupProgress
import dev.gaferneira.notificapp.domain.model.BackupProtection
import dev.gaferneira.notificapp.domain.repository.BackupRepository
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.Operation
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiEffect
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiEvent
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * ViewModel of the "Backup & restore" screen. File access goes through [BackupFileStore] and the
 * heavy lifting through [BackupRepository] (both off the main thread); this class only sequences
 * the steps (pick file, unlock and preview, confirm, restore) and turns failures into messages.
 */
@Suppress("LongParameterList") // Hilt-injected collaborators
@HiltViewModel
class BackupViewModel @Inject constructor(
    private val credentialStatus: DeviceCredentialStatus,
    private val repository: BackupRepository,
    private val fileStore: BackupFileStore,
    private val navigationHandler: NavigationHandler,
    private val appMessenger: AppMessenger,
    externalBackupFileInbox: ExternalBackupFileInbox,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    init {
        loadHistoryEstimate()
        // A backup opened from outside the app becomes the file to restore.
        externalBackupFileInbox.uris.onEach { selectRestoreFile(it) }.launchIn(viewModelScope)
    }

    override fun onEvent(event: UiEvent) {
        if (uiState.value.awaitingDeviceCredential && event !is UiEvent.DeviceCredentialResult) return
        when (event) {
            is UiEvent.OnIncludeHistoryChanged,
            is UiEvent.OnPasswordChanged,
            is UiEvent.OnConfirmPasswordChanged,
            is UiEvent.OnPasswordHintChanged,
            is UiEvent.OnUnencryptedChanged,
            is UiEvent.OnUnencryptedAcknowledgedChanged,
            UiEvent.OnCreateClicked,
            is UiEvent.OnCreateDestinationChosen,
            -> onCreateEvent(event)
            UiEvent.OnBackClicked -> if (!uiState.value.isBusy) viewModelScope.launch { navigationHandler.goBack() }
            else -> onRestoreEvent(event)
        }
    }

    private fun onCreateEvent(event: UiEvent) {
        when (event) {
            is UiEvent.OnIncludeHistoryChanged -> setState { copy(includeHistory = event.include) }
            is UiEvent.OnPasswordChanged -> setState { copy(password = event.value) }
            is UiEvent.OnConfirmPasswordChanged -> setState { copy(confirmPassword = event.value) }
            is UiEvent.OnPasswordHintChanged -> setState { copy(passwordHint = event.value) }
            is UiEvent.OnUnencryptedChanged -> if (!uiState.value.isBusy) {
                setState { copy(unencrypted = event.unencrypted, unencryptedAcknowledged = false) }
            }
            is UiEvent.OnUnencryptedAcknowledgedChanged -> if (uiState.value.unencrypted) {
                setState { copy(unencryptedAcknowledged = event.acknowledged) }
            }
            UiEvent.OnCreateClicked -> if (uiState.value.canCreate) sendEffect(UiEffect.LaunchCreateDocument(suggestedFileName()))
            is UiEvent.OnCreateDestinationChosen -> event.uri?.let(::createBackup)
            else -> Unit
        }
    }

    private fun onRestoreEvent(event: UiEvent) {
        when (event) {
            UiEvent.OnChooseRestoreFileClicked -> if (!uiState.value.isBusy) sendEffect(UiEffect.LaunchOpenDocument)
            is UiEvent.OnRestoreFileChosen -> event.uri?.let(::selectRestoreFile)
            is UiEvent.OnRestorePasswordChanged -> setState { copy(restorePassword = event.value, restoreError = null) }
            UiEvent.OnUnlockClicked -> if (uiState.value.canUnlock) unlock()
            is UiEvent.OnRestoreHistoryChanged -> setState { copy(restoreHistory = event.restore) }
            UiEvent.OnRestoreFileCleared -> if (!uiState.value.isBusy) clearRestoreSelection()
            else -> onRestoreConfirmationEvent(event)
        }
    }

    private fun onRestoreConfirmationEvent(event: UiEvent) {
        when (event) {
            UiEvent.OnRestoreClicked -> if (uiState.value.canRestore) setState { copy(showRestoreConfirmation = true) }
            UiEvent.OnRestoreConfirmed -> if (uiState.value.canRestore) confirmRestore()
            is UiEvent.DeviceCredentialResult -> {
                if (!uiState.value.awaitingDeviceCredential) return
                setState { copy(awaitingDeviceCredential = false) }
                if (event.granted && uiState.value.canRestore) restore()
            }
            UiEvent.OnRestoreDismissed -> setState { copy(showRestoreConfirmation = false) }
            else -> Unit
        }
    }

    private fun loadHistoryEstimate() {
        viewModelScope.launch {
            repository.estimateHistory().onSuccess { estimate -> setState { copy(historyEstimate = estimate) } }
        }
    }

    // --- create ---

    private fun createBackup(destinationUri: String) {
        val state = uiState.value
        if (!state.canCreate) return
        setState { copy(operation = Operation.CREATING, progress = 0f) }
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                fileStore.openOutput(destinationUri).fold(
                    onSuccess = { out -> repository.createBackup(out, state.protection(), state.includeHistory, ::reportProgress) },
                    onFailure = { Result.failure(it) },
                )
            }
            result
                .onSuccess {
                    setState { copy(operation = Operation.IDLE, progress = null, password = "", confirmPassword = "", passwordHint = "", unencrypted = false, unencryptedAcknowledged = false) }
                    appMessenger.post(UiText.StringResource(R.string.backup_created))
                }
                .onFailure {
                    withContext(ioDispatcher) { fileStore.delete(destinationUri) }
                    setState { copy(operation = Operation.IDLE, progress = null) }
                    appMessenger.post(it.toBackupErrorText())
                }
        }
    }

    // --- restore ---

    private fun selectRestoreFile(uri: String) {
        if (uiState.value.awaitingDeviceCredential) return
        if (uiState.value.isBusy) return
        viewModelScope.launch {
            val envelope = withContext(ioDispatcher) { readEnvelope(uri) }
            envelope.onSuccess { header ->
                setState {
                    copy(
                        restoreFileUri = uri,
                        restoreEnvelope = header,
                        restorePassword = "",
                        preview = null,
                        restoreError = null,
                        showRestoreConfirmation = false,
                    )
                }
                // An unencrypted backup has nothing to unlock: show its contents right away.
                if (!header.isEncrypted) unlock()
            }.onFailure { setState { copy(restoreError = it.toBackupErrorText()) } }
        }
    }

    /** Magic check first (a file that is obviously not a backup is rejected before a password is asked), then the plaintext header. */
    private suspend fun readEnvelope(uri: String): Result<BackupEnvelope> {
        if (!sniff(uri)) return Result.failure(BackupFailure.NotABackup())
        return fileStore.openInput(uri).fold(
            onSuccess = { input -> input.use { repository.readEnvelope(it) } },
            onFailure = { Result.failure(BackupFailure.NotABackup(it)) },
        )
    }

    /** Reads just the magic bytes. */
    private fun sniff(uri: String): Boolean = fileStore.openInput(uri).map { input ->
        input.use { stream ->
            val prefix = ByteArray(BackupCrypto.MAGIC_LENGTH)
            var read = 0
            while (read < prefix.size) {
                val n = stream.read(prefix, read, prefix.size - read)
                if (n == -1) break
                read += n
            }
            read == prefix.size && BackupCrypto.looksLikeBackup(prefix)
        }
    }.getOrDefault(false)

    private fun unlock() {
        val state = uiState.value
        val uri = state.restoreFileUri ?: return
        setState { copy(operation = Operation.INSPECTING, progress = null, restoreError = null) }
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                fileStore.openInput(uri).fold(
                    onSuccess = { input -> input.use { repository.inspectBackup(it, state.restorePasswordOrNull()) } },
                    onFailure = { Result.failure(it) },
                )
            }
            result
                .onSuccess { manifest -> setState { copy(operation = Operation.IDLE, preview = manifest, restoreHistory = manifest.includesHistory) } }
                .onFailure { setState { copy(operation = Operation.IDLE, restoreError = it.toBackupErrorText()) } }
        }
    }

    private fun confirmRestore() {
        if (uiState.value.awaitingDeviceCredential) return
        if (credentialStatus.isDeviceSecure()) {
            setState { copy(showRestoreConfirmation = false, awaitingDeviceCredential = true) }
            sendEffect(UiEffect.RequestDeviceCredential)
        } else {
            restore()
        }
    }

    private fun restore() {
        val state = uiState.value
        val uri = state.restoreFileUri ?: return
        setState { copy(showRestoreConfirmation = false, operation = Operation.RESTORING, progress = 0f, restoreError = null) }
        viewModelScope.launch {
            val result = withContext(ioDispatcher) {
                fileStore.openInput(uri).fold(
                    onSuccess = { input -> input.use { repository.restoreBackup(it, state.restorePasswordOrNull(), state.restoreHistory, ::reportProgress) } },
                    onFailure = { Result.failure(it) },
                )
            }
            result
                .onSuccess {
                    setState { copy(operation = Operation.IDLE, progress = null) }
                    clearRestoreSelection()
                    appMessenger.post(UiText.StringResource(R.string.backup_restored))
                    navigationHandler.clearAndNavigate(Routes.home())
                }
                .onFailure { setState { copy(operation = Operation.IDLE, progress = null, restoreError = it.toBackupErrorText()) } }
        }
    }

    private fun clearRestoreSelection() {
        setState { copy(restoreFileUri = null, restoreEnvelope = null, restorePassword = "", preview = null, restoreHistory = true, restoreError = null, showRestoreConfirmation = false) }
    }

    private fun reportProgress(progress: BackupProgress) {
        setState { copy(progress = progress.fraction) }
    }

    private fun suggestedFileName(): String = BackupFile.suggestedFileName(LocalDateTime.now().format(FILE_NAME_TIMESTAMP))

    private fun UiState.protection(): BackupProtection = if (unencrypted) BackupProtection.None else BackupProtection.Password(password, BackupHint.normalize(passwordHint))

    private fun UiState.restorePasswordOrNull(): String? = restorePassword.takeIf { restoreNeedsPassword }

    private companion object {
        val FILE_NAME_TIMESTAMP: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
    }
}

/** Maps a backup failure to its localized message; unknown errors get a generic one. */
internal fun Throwable.toBackupErrorText(): UiText = when (this) {
    is BackupFailure.WrongPasswordOrCorrupt -> UiText.StringResource(R.string.backup_error_wrong_password)
    is BackupFailure.NotABackup -> UiText.StringResource(R.string.backup_error_not_a_backup)
    is BackupFailure.UnsupportedFormatVersion, is BackupFailure.UnsupportedSchemaVersion -> UiText.StringResource(R.string.backup_error_newer_version)
    is BackupFailure.Corrupt -> UiText.StringResource(R.string.backup_error_corrupt)
    is BackupFailure.InvalidHint -> when (problem) {
        BackupHint.Problem.TOO_LONG -> UiText.StringResource(R.string.backup_error_hint_too_long, arrayOf(BackupHint.MAX_LENGTH))
        BackupHint.Problem.CONTAINS_PASSWORD -> UiText.StringResource(R.string.backup_error_hint_contains_password)
    }
    else -> UiText.StringResource(R.string.backup_error_generic)
}
