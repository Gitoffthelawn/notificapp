package dev.gaferneira.notificapp.features.backup.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.backup.BackupFailure
import dev.gaferneira.notificapp.core.backup.ExternalBackupFileInbox
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.messaging.AppMessenger
import dev.gaferneira.notificapp.core.ui.navigation.NavigationCommand
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.navigation.Screen
import dev.gaferneira.notificapp.domain.model.BackupEnvelope
import dev.gaferneira.notificapp.domain.model.BackupHint
import dev.gaferneira.notificapp.domain.model.BackupProtection
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.Operation
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiEffect
import dev.gaferneira.notificapp.features.backup.contract.BackupContract.UiEvent
import dev.gaferneira.notificapp.testutil.fakes.FakeBackupFileStore
import dev.gaferneira.notificapp.testutil.fakes.FakeBackupRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeDeviceCredentialStatus
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldEndWith
import io.kotest.matchers.string.shouldStartWith
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BackupViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val repository = FakeBackupRepository()
    private val fileStore = FakeBackupFileStore()
    private val navigationHandler = NavigationHandler()
    private val messenger = AppMessenger()
    private val credentialStatus = FakeDeviceCredentialStatus()
    private val inbox = ExternalBackupFileInbox()
    private lateinit var viewModel: BackupViewModel

    private val validBackupBytes = "NOTIFICAPP-BACKUP".toByteArray() + ByteArray(40)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        fileStore.documents["content://backup"] = validBackupBytes
        fileStore.documents["content://other"] = "{\"format\":\"notificapp-rules\"}".toByteArray()
        viewModel = BackupViewModel(credentialStatus, repository, fileStore, navigationHandler, messenger, inbox, testDispatcher)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun TestScope.send(vararg events: UiEvent) {
        events.forEach(viewModel::onEvent)
        testDispatcher.scheduler.advanceUntilIdle()
    }

    private fun TestScope.fillValidPassword(password: String = "hunter2-hunter2") = send(UiEvent.OnPasswordChanged(password), UiEvent.OnConfirmPasswordChanged(password))

    private fun TestScope.chooseAndUnlock(password: String = "pw-pw-pw-pw") {
        send(UiEvent.OnRestoreFileChosen("content://backup")) // sniffed asynchronously, as in the real flow
        send(UiEvent.OnRestorePasswordChanged(password), UiEvent.OnUnlockClicked)
    }

    // region create

    @Test
    fun `loads the history estimate on start`() = runTest(testDispatcher) {
        viewModel.uiState.value.historyEstimate?.notifications shouldBe 10
    }

    @Test
    fun `include history is off by default and can be toggled`() = runTest(testDispatcher) {
        viewModel.uiState.value.includeHistory shouldBe false

        send(UiEvent.OnIncludeHistoryChanged(true))

        viewModel.uiState.value.includeHistory shouldBe true
    }

    @Test
    fun `a short password is flagged and cannot create`() = runTest(testDispatcher) {
        send(UiEvent.OnPasswordChanged("short"), UiEvent.OnConfirmPasswordChanged("short"))

        viewModel.uiState.value.passwordTooShort shouldBe true
        viewModel.uiState.value.canCreate shouldBe false
    }

    @Test
    fun `mismatching confirmation is flagged and cannot create`() = runTest(testDispatcher) {
        send(UiEvent.OnPasswordChanged("long-enough-1"), UiEvent.OnConfirmPasswordChanged("long-enough-2"))

        viewModel.uiState.value.passwordsMismatch shouldBe true
        viewModel.uiState.value.canCreate shouldBe false
    }

    @Test
    fun `create clicked with an invalid password does nothing`() = runTest(testDispatcher) {
        viewModel.effect.test {
            send(UiEvent.OnCreateClicked)

            expectNoEvents()
        }
    }

    @Test
    fun `create clicked with a valid password asks for a destination with a backup file name`() = runTest(testDispatcher) {
        fillValidPassword()

        viewModel.effect.test {
            send(UiEvent.OnCreateClicked)

            val effect = awaitItem().shouldBeInstanceOf<UiEffect.LaunchCreateDocument>()
            effect.fileName shouldStartWith "notificapp-"
            effect.fileName shouldEndWith ".notificapp-backup"
        }
    }

    @Test
    fun `cancelling the destination picker does not start a backup`() = runTest(testDispatcher) {
        fillValidPassword()

        send(UiEvent.OnCreateDestinationChosen(null))

        repository.createCalls shouldBe emptyList()
        viewModel.uiState.value.operation shouldBe Operation.IDLE
    }

    @Test
    fun `choosing a destination writes the backup with the options, clears the passwords and confirms`() = runTest(testDispatcher) {
        fillValidPassword("hunter2-hunter2")
        send(UiEvent.OnIncludeHistoryChanged(true))

        messenger.messages.test {
            send(UiEvent.OnCreateDestinationChosen("content://new"))

            repository.createCalls shouldBe listOf(FakeBackupRepository.CreateCall(BackupProtection.Password("hunter2-hunter2", null), includeHistory = true))
            String(fileStore.outputs.getValue("content://new").toByteArray()) shouldBe "backup-bytes"
            awaitItem() shouldBe UiText.StringResource(R.string.backup_created)
        }
        viewModel.uiState.value.password shouldBe ""
        viewModel.uiState.value.confirmPassword shouldBe ""
        viewModel.uiState.value.operation shouldBe Operation.IDLE
    }

    @Test
    fun `creating shows progress and blocks other actions until done`() = runTest(testDispatcher) {
        fillValidPassword()
        repository.gate = CompletableDeferred()

        send(UiEvent.OnCreateDestinationChosen("content://new"))

        viewModel.uiState.value.operation shouldBe Operation.CREATING
        viewModel.uiState.value.progress shouldBe 0.25f
        viewModel.uiState.value.canCreate shouldBe false
        viewModel.effect.test {
            send(UiEvent.OnCreateClicked, UiEvent.OnChooseRestoreFileClicked)
            expectNoEvents()
        }

        repository.gate!!.complete(Unit)
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.uiState.value.operation shouldBe Operation.IDLE
    }

    @Test
    fun `a failed backup removes the partial file and shows an error`() = runTest(testDispatcher) {
        fillValidPassword()
        repository.createResult = Result.failure(java.io.IOException("disk full"))

        messenger.messages.test {
            send(UiEvent.OnCreateDestinationChosen("content://new"))

            awaitItem() shouldBe UiText.StringResource(R.string.backup_error_generic)
        }
        fileStore.deleted shouldBe listOf("content://new")
        viewModel.uiState.value.operation shouldBe Operation.IDLE
        viewModel.uiState.value.password shouldBe "hunter2-hunter2" // kept so the user can retry
    }

    @Test
    fun `a destination that cannot be opened shows an error and runs no backup`() = runTest(testDispatcher) {
        fillValidPassword()
        fileStore.failOutput = true

        messenger.messages.test {
            send(UiEvent.OnCreateDestinationChosen("content://new"))

            awaitItem() shouldBe UiText.StringResource(R.string.backup_error_generic)
        }
        repository.createCalls shouldBe emptyList()
    }

    @Test
    fun `encryption is on by default and the opt-out needs an acknowledgement`() = runTest(testDispatcher) {
        viewModel.uiState.value.unencrypted shouldBe false

        send(UiEvent.OnUnencryptedChanged(true))

        viewModel.uiState.value.unencrypted shouldBe true
        viewModel.uiState.value.canCreate shouldBe false

        send(UiEvent.OnUnencryptedAcknowledgedChanged(true))

        viewModel.uiState.value.canCreate shouldBe true
    }

    @Test
    fun `toggling the opt-out off and on again resets the acknowledgement`() = runTest(testDispatcher) {
        send(UiEvent.OnUnencryptedChanged(true), UiEvent.OnUnencryptedAcknowledgedChanged(true))

        send(UiEvent.OnUnencryptedChanged(false), UiEvent.OnUnencryptedChanged(true))

        viewModel.uiState.value.unencryptedAcknowledged shouldBe false
    }

    @Test
    fun `the acknowledgement cannot be given while encryption is on`() = runTest(testDispatcher) {
        send(UiEvent.OnUnencryptedAcknowledgedChanged(true))

        viewModel.uiState.value.unencryptedAcknowledged shouldBe false
    }

    @Test
    fun `an acknowledged unencrypted backup is written without a password`() = runTest(testDispatcher) {
        send(UiEvent.OnUnencryptedChanged(true), UiEvent.OnUnencryptedAcknowledgedChanged(true))

        send(UiEvent.OnCreateDestinationChosen("content://new"))

        repository.createCalls shouldBe listOf(FakeBackupRepository.CreateCall(BackupProtection.None, includeHistory = false))
        viewModel.uiState.value.unencrypted shouldBe false // back to the safe default after a backup
    }

    @Test
    fun `an unacknowledged unencrypted backup is never written`() = runTest(testDispatcher) {
        send(UiEvent.OnUnencryptedChanged(true))

        send(UiEvent.OnCreateDestinationChosen("content://new"))

        repository.createCalls shouldBe emptyList()
    }

    @Test
    fun `a typed hint is trimmed and sent with the password`() = runTest(testDispatcher) {
        fillValidPassword("hunter2-hunter2")
        send(UiEvent.OnPasswordHintChanged("  my first dog  "))

        send(UiEvent.OnCreateDestinationChosen("content://new"))

        repository.createCalls.single().protection shouldBe BackupProtection.Password("hunter2-hunter2", "my first dog")
    }

    @Test
    fun `a blank hint is sent as no hint`() = runTest(testDispatcher) {
        fillValidPassword("hunter2-hunter2")
        send(UiEvent.OnPasswordHintChanged("   "))

        send(UiEvent.OnCreateDestinationChosen("content://new"))

        repository.createCalls.single().protection shouldBe BackupProtection.Password("hunter2-hunter2", null)
    }

    @Test
    fun `a hint containing the password is flagged and blocks create`() = runTest(testDispatcher) {
        fillValidPassword("hunter2-hunter2")

        send(UiEvent.OnPasswordHintChanged("it is HUNTER2-hunter2 :)"))

        viewModel.uiState.value.hintProblem shouldBe BackupHint.Problem.CONTAINS_PASSWORD
        viewModel.uiState.value.canCreate shouldBe false
        send(UiEvent.OnCreateDestinationChosen("content://new"))
        repository.createCalls shouldBe emptyList()
    }

    @Test
    fun `a hint over the limit is flagged and blocks create`() = runTest(testDispatcher) {
        fillValidPassword()

        send(UiEvent.OnPasswordHintChanged("x".repeat(BackupHint.MAX_LENGTH + 1)))

        viewModel.uiState.value.hintProblem shouldBe BackupHint.Problem.TOO_LONG
        viewModel.uiState.value.canCreate shouldBe false
    }

    @Test
    fun `an invalid hint reported by the repository shows its own message`() = runTest(testDispatcher) {
        fillValidPassword()
        repository.createResult = Result.failure(BackupFailure.InvalidHint(BackupHint.Problem.CONTAINS_PASSWORD))

        messenger.messages.test {
            send(UiEvent.OnCreateDestinationChosen("content://new"))

            awaitItem() shouldBe UiText.StringResource(R.string.backup_error_hint_contains_password)
        }
    }

    // endregion

    // region restore: choose + unlock

    @Test
    fun `choose restore file asks the screen to open the picker`() = runTest(testDispatcher) {
        viewModel.effect.test {
            send(UiEvent.OnChooseRestoreFileClicked)

            awaitItem() shouldBe UiEffect.LaunchOpenDocument
        }
    }

    @Test
    fun `a picked file with the backup magic is selected`() = runTest(testDispatcher) {
        send(UiEvent.OnRestoreFileChosen("content://backup"))

        viewModel.uiState.value.restoreFileUri shouldBe "content://backup"
        viewModel.uiState.value.restoreError shouldBe null
    }

    @Test
    fun `a picked file that is not a backup is rejected without asking for a password`() = runTest(testDispatcher) {
        send(UiEvent.OnRestoreFileChosen("content://other"))

        viewModel.uiState.value.restoreFileUri shouldBe null
        viewModel.uiState.value.restoreError shouldBe UiText.StringResource(R.string.backup_error_not_a_backup)
    }

    @Test
    fun `a cancelled or unreadable pick changes nothing`() = runTest(testDispatcher) {
        send(UiEvent.OnRestoreFileChosen(null))
        viewModel.uiState.value.restoreFileUri shouldBe null

        send(UiEvent.OnRestoreFileChosen("content://missing"))
        viewModel.uiState.value.restoreFileUri shouldBe null
    }

    @Test
    fun `a backup opened from outside the app becomes the selected file`() = runTest(testDispatcher) {
        inbox.offer("content://backup")
        testDispatcher.scheduler.advanceUntilIdle()

        viewModel.uiState.value.restoreFileUri shouldBe "content://backup"
    }

    @Test
    fun `the hint of an encrypted backup is available while asking for the password`() = runTest(testDispatcher) {
        repository.envelopeResult = Result.success(BackupEnvelope(isEncrypted = true, passwordHint = "first dog"))

        send(UiEvent.OnRestoreFileChosen("content://backup"))

        viewModel.uiState.value.restoreEnvelope?.passwordHint shouldBe "first dog"
        viewModel.uiState.value.restoreNeedsPassword shouldBe true
        viewModel.uiState.value.preview shouldBe null
    }

    @Test
    fun `an unencrypted backup is opened without asking for a password`() = runTest(testDispatcher) {
        repository.envelopeResult = Result.success(BackupEnvelope(isEncrypted = false))

        send(UiEvent.OnRestoreFileChosen("content://backup"))

        viewModel.uiState.value.restoreNeedsPassword shouldBe false
        repository.inspectPasswords shouldBe listOf(null)
        viewModel.uiState.value.preview shouldBe FakeBackupRepository.MANIFEST
    }

    @Test
    fun `restoring an unencrypted backup passes no password`() = runTest(testDispatcher) {
        repository.envelopeResult = Result.success(BackupEnvelope(isEncrypted = false))
        send(UiEvent.OnRestoreFileChosen("content://backup"), UiEvent.OnRestoreClicked)

        send(UiEvent.OnRestoreConfirmed)

        repository.restoreCalls shouldBe listOf(FakeBackupRepository.RestoreCall(null, restoreHistory = true))
    }

    @Test
    fun `an unreadable header is shown as an error and the file is not selected`() = runTest(testDispatcher) {
        repository.envelopeResult = Result.failure(BackupFailure.UnsupportedFormatVersion(9))

        send(UiEvent.OnRestoreFileChosen("content://backup"))

        viewModel.uiState.value.restoreFileUri shouldBe null
        viewModel.uiState.value.restoreError shouldBe UiText.StringResource(R.string.backup_error_newer_version)
    }

    @Test
    fun `unlock needs a password`() = runTest(testDispatcher) {
        send(UiEvent.OnRestoreFileChosen("content://backup"))

        send(UiEvent.OnUnlockClicked)

        repository.inspectPasswords shouldBe emptyList()
        viewModel.uiState.value.canUnlock shouldBe false
    }

    @Test
    fun `unlocking shows the manifest preview and defaults restore history on when present`() = runTest(testDispatcher) {
        chooseAndUnlock("pw-pw-pw-pw")

        repository.inspectPasswords shouldBe listOf("pw-pw-pw-pw")
        viewModel.uiState.value.preview shouldBe FakeBackupRepository.MANIFEST
        viewModel.uiState.value.restoreHistory shouldBe true
        viewModel.uiState.value.canRestore shouldBe true
    }

    @Test
    fun `a backup without history defaults restore history off`() = runTest(testDispatcher) {
        repository.inspectResult = Result.success(FakeBackupRepository.MANIFEST.copy(includesHistory = false))

        chooseAndUnlock()

        viewModel.uiState.value.restoreHistory shouldBe false
    }

    @Test
    fun `a wrong password shows an inline error and keeps the file selected`() = runTest(testDispatcher) {
        repository.inspectResult = Result.failure(BackupFailure.WrongPasswordOrCorrupt())

        chooseAndUnlock()

        viewModel.uiState.value.preview shouldBe null
        viewModel.uiState.value.restoreError shouldBe UiText.StringResource(R.string.backup_error_wrong_password)
        viewModel.uiState.value.restoreFileUri shouldBe "content://backup"
        viewModel.uiState.value.operation shouldBe Operation.IDLE
    }

    @Test
    fun `typing a new password clears the inline error`() = runTest(testDispatcher) {
        repository.inspectResult = Result.failure(BackupFailure.WrongPasswordOrCorrupt())
        chooseAndUnlock()

        send(UiEvent.OnRestorePasswordChanged("another"))

        viewModel.uiState.value.restoreError shouldBe null
    }

    @Test
    fun `a newer backup shows the update message`() = runTest(testDispatcher) {
        repository.inspectResult = Result.failure(BackupFailure.UnsupportedSchemaVersion(99))

        chooseAndUnlock()

        viewModel.uiState.value.restoreError shouldBe UiText.StringResource(R.string.backup_error_newer_version)
    }

    @Test
    fun `choosing another file drops the preview and password`() = runTest(testDispatcher) {
        chooseAndUnlock()

        send(UiEvent.OnRestoreFileCleared)

        viewModel.uiState.value.restoreFileUri shouldBe null
        viewModel.uiState.value.preview shouldBe null
        viewModel.uiState.value.restorePassword shouldBe ""
    }

    // endregion

    // region restore: confirm + run

    @Test
    fun `restore clicked asks for confirmation before touching anything`() = runTest(testDispatcher) {
        chooseAndUnlock()

        send(UiEvent.OnRestoreClicked)

        viewModel.uiState.value.showRestoreConfirmation shouldBe true
        repository.restoreCalls shouldBe emptyList()
    }

    @Test
    fun `dismissing the confirmation keeps the data and the preview`() = runTest(testDispatcher) {
        chooseAndUnlock()
        send(UiEvent.OnRestoreClicked)

        send(UiEvent.OnRestoreDismissed)

        viewModel.uiState.value.showRestoreConfirmation shouldBe false
        viewModel.uiState.value.preview shouldBe FakeBackupRepository.MANIFEST
        repository.restoreCalls shouldBe emptyList()
    }

    @Test
    fun `confirming restores with the chosen history option, announces it and goes home`() = runTest(testDispatcher) {
        chooseAndUnlock("pw-pw-pw-pw")
        send(UiEvent.OnRestoreHistoryChanged(false), UiEvent.OnRestoreClicked)

        messenger.messages.test {
            navigationHandler.navigationFlow.test {
                send(UiEvent.OnRestoreConfirmed)

                repository.restoreCalls shouldBe listOf(FakeBackupRepository.RestoreCall("pw-pw-pw-pw", restoreHistory = false))
                awaitItem() shouldBe NavigationCommand.ClearAndNavigate(Screen.Home)
                cancelAndIgnoreRemainingEvents()
            }
            awaitItem() shouldBe UiText.StringResource(R.string.backup_restored)
        }
        viewModel.uiState.value.restoreFileUri shouldBe null
        viewModel.uiState.value.operation shouldBe Operation.IDLE
    }

    @Test
    fun `restoring shows progress and blocks other actions`() = runTest(testDispatcher) {
        chooseAndUnlock()
        send(UiEvent.OnRestoreClicked)
        repository.gate = CompletableDeferred()

        send(UiEvent.OnRestoreConfirmed)

        viewModel.uiState.value.operation shouldBe Operation.RESTORING
        viewModel.uiState.value.progress shouldBe 0.5f
        viewModel.uiState.value.canRestore shouldBe false
        send(UiEvent.OnBackClicked)

        repository.gate!!.complete(Unit)
        testDispatcher.scheduler.advanceUntilIdle()
        viewModel.uiState.value.operation shouldBe Operation.IDLE
    }

    @Test
    fun `a failed restore shows the error, stays on the screen and keeps the preview`() = runTest(testDispatcher) {
        chooseAndUnlock()
        send(UiEvent.OnRestoreClicked)
        repository.restoreResult = Result.failure(BackupFailure.Corrupt())

        navigationHandler.navigationFlow.test {
            send(UiEvent.OnRestoreConfirmed)

            expectNoEvents()
        }
        viewModel.uiState.value.restoreError shouldBe UiText.StringResource(R.string.backup_error_corrupt)
        viewModel.uiState.value.preview shouldBe FakeBackupRepository.MANIFEST
        viewModel.uiState.value.operation shouldBe Operation.IDLE
    }

    @Test
    fun `confirming without a preview does nothing`() = runTest(testDispatcher) {
        send(UiEvent.OnRestoreConfirmed)

        repository.restoreCalls shouldBe emptyList()
    }

    // endregion

    @Test
    fun `back navigates up when idle`() = runTest(testDispatcher) {
        navigationHandler.navigationFlow.test {
            send(UiEvent.OnBackClicked)

            awaitItem() shouldBe NavigationCommand.GoBack
        }
    }

    @Test
    fun `secure restore waits for approval and cancellation keeps the backup preview`() = runTest(testDispatcher) {
        credentialStatus.secure = true
        chooseAndUnlock()

        viewModel.effect.test {
            send(UiEvent.OnRestoreClicked, UiEvent.OnRestoreConfirmed)
            awaitItem() shouldBe UiEffect.RequestDeviceCredential
            repository.restoreCalls shouldBe emptyList()

            send(UiEvent.DeviceCredentialResult(false))
            repository.restoreCalls shouldBe emptyList()
            viewModel.uiState.value.preview shouldBe FakeBackupRepository.MANIFEST
            viewModel.uiState.value.restoreError shouldBe null

            send(UiEvent.OnRestoreClicked, UiEvent.OnRestoreConfirmed)
            awaitItem() shouldBe UiEffect.RequestDeviceCredential
            send(UiEvent.DeviceCredentialResult(true))
            repository.restoreCalls.size shouldBe 1
        }
    }
}
