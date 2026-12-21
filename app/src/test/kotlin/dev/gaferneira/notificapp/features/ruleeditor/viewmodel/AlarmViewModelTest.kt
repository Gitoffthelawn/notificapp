package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ALARM_SILENCE_AFTER_SECONDS_KEY
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundConfig
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundPreset
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundType
import dev.gaferneira.notificapp.domain.model.AlarmOptionsConfig
import dev.gaferneira.notificapp.domain.model.AlarmSnoozeConfig
import dev.gaferneira.notificapp.domain.model.AlarmSoundLabel
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.VibrationPattern
import dev.gaferneira.notificapp.domain.model.getAlarmRepeatIntervalSeconds
import dev.gaferneira.notificapp.domain.model.getAlarmSilenceAfterSeconds
import dev.gaferneira.notificapp.domain.model.getAlarmSoundUri
import dev.gaferneira.notificapp.domain.repository.AlarmSoundRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.features.ruleeditor.contract.AlarmContract
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val ruleRepository: RuleRepository = mockk()
    private val soundRepository = FakeAlarmSoundRepository()
    private lateinit var viewModel: AlarmViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        viewModel = AlarmViewModel(ruleRepository, soundRepository)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Nested
    inner class InitializeTests {

        @Test
        fun `initialize with null resets to defaults`() {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))

            val state = viewModel.uiState.value
            state.initialIsEnabled shouldBe true
            state.initialImageUri shouldBe null
            state.initialBackgroundType shouldBe AlarmBackgroundType.NONE
            state.soundUri shouldBe null
            state.soundEnabled shouldBe true
            state.vibrationEnabled shouldBe true
            state.snoozeEnabled shouldBe false
            state.backgroundType shouldBe AlarmBackgroundType.NONE
            state.backgroundImageUri shouldBe null
            state.cooldownSeconds shouldBe 0
            state.repeatIntervalSeconds shouldBe 0
            state.silenceAfterSeconds shouldBe 60
            state.toRuleAction().getAlarmSilenceAfterSeconds() shouldBe 60
        }

        @Test
        fun `initialize resolves the saved sound label`() = runTest(testDispatcher) {
            // Given
            val action = RuleAction.createAlarm(id = "alarm-1", soundUri = STORED_URI)
            val label = AlarmSoundLabel.Named("Bell.ogg")
            soundRepository.labels[STORED_URI] = Result.success(label)

            // When
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            viewModel.uiState.value.soundLabel shouldBe label
        }

        @Test
        fun `editing a legacy alarm preserves never`() {
            val action = RuleAction.createAlarm(id = "legacy").let {
                it.copy(config = it.config - ALARM_SILENCE_AFTER_SECONDS_KEY)
            }
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))

            viewModel.uiState.value.silenceAfterSeconds shouldBe 0
            viewModel.uiState.value.toRuleAction().getAlarmSilenceAfterSeconds() shouldBe 0
        }

        @Test
        fun `confirm saves selected silence duration`() = runTest(testDispatcher) {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            viewModel.onEvent(AlarmContract.UiEvent.OnSilenceAfterChange(120))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnConfirmClicked)
                val effect = awaitItem().shouldBeInstanceOf<AlarmContract.UiEffect.ConfirmSave>()
                effect.action.getAlarmSilenceAfterSeconds() shouldBe 120
            }
        }

        @Test
        fun `repeat interval change is clamped and zero disables it`() {
            viewModel.onEvent(AlarmContract.UiEvent.OnRepeatIntervalChange(3))
            viewModel.uiState.value.repeatIntervalSeconds shouldBe 10
            viewModel.onEvent(AlarmContract.UiEvent.OnRepeatIntervalChange(60))
            viewModel.uiState.value.toRuleAction().getAlarmRepeatIntervalSeconds() shouldBe 60
            viewModel.onEvent(AlarmContract.UiEvent.OnRepeatIntervalChange(0))
            viewModel.uiState.value.repeatIntervalSeconds shouldBe 0
        }

        @Test
        fun `initialize with an existing alarm action round-trips all fields`() {
            val action = RuleAction.createAlarm(
                id = "alarm-1",
                soundUri = "content://sound",
                vibrationEnabled = false,
                isEnabled = false,
                options = AlarmOptionsConfig(
                    soundEnabled = false,
                    vibrationPattern = VibrationPattern.LONG,
                    fullScreenEnabled = false,
                    snooze = AlarmSnoozeConfig(enabled = false, durationMinutes = 10, maxCount = 2),
                    background = AlarmBackgroundConfig(
                        type = AlarmBackgroundType.IMAGE,
                        imageUri = "content://image",
                    ),
                    cooldownSeconds = 90,
                ),
            )

            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))

            val state = viewModel.uiState.value
            state.actionId shouldBe "alarm-1"
            state.initialIsEnabled shouldBe false
            state.initialImageUri shouldBe "content://image"
            state.initialBackgroundType shouldBe AlarmBackgroundType.IMAGE
            state.soundUri shouldBe "content://sound"
            state.soundEnabled shouldBe false
            state.vibrationEnabled shouldBe false
            state.vibrationPattern shouldBe VibrationPattern.LONG
            state.fullScreenEnabled shouldBe false
            state.snoozeEnabled shouldBe false
            state.snoozeDurationMinutes shouldBe 10
            state.snoozeMaxCount shouldBe 2
            state.backgroundType shouldBe AlarmBackgroundType.IMAGE
            state.backgroundImageUri shouldBe "content://image"
            state.cooldownSeconds shouldBe 90
        }
    }

    @Nested
    inner class SetterTests {

        @Test
        fun `each setter event updates its corresponding field`() {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))

            viewModel.onEvent(AlarmContract.UiEvent.OnSoundToggle(false))
            viewModel.onEvent(AlarmContract.UiEvent.OnSoundChange("settings:alarm"))
            viewModel.onEvent(AlarmContract.UiEvent.OnVibrationToggle(false))
            viewModel.onEvent(AlarmContract.UiEvent.OnVibrationPatternChange(VibrationPattern.LONG))
            viewModel.onEvent(AlarmContract.UiEvent.OnFullScreenToggle(false))
            viewModel.onEvent(AlarmContract.UiEvent.OnSnoozeToggle(false))
            viewModel.onEvent(AlarmContract.UiEvent.OnSnoozeDurationChange(15))
            viewModel.onEvent(AlarmContract.UiEvent.OnSnoozeMaxCountChange(5))
            viewModel.onEvent(AlarmContract.UiEvent.OnCooldownSecondsChange(120))
            viewModel.onEvent(AlarmContract.UiEvent.OnBackgroundPresetSelected(AlarmBackgroundPreset.entries.first()))

            val state = viewModel.uiState.value
            state.soundEnabled shouldBe false
            state.soundUri shouldBe "settings:alarm"
            state.vibrationEnabled shouldBe false
            state.vibrationPattern shouldBe VibrationPattern.LONG
            state.fullScreenEnabled shouldBe false
            state.snoozeEnabled shouldBe false
            state.snoozeDurationMinutes shouldBe 15
            state.snoozeMaxCount shouldBe 5
            state.cooldownSeconds shouldBe 120
            state.backgroundType shouldBe AlarmBackgroundType.PRESET
            state.backgroundPresetId shouldBe AlarmBackgroundPreset.entries.first().id
        }

        @Test
        fun `OnBackgroundImageIsDarkToggle updates backgroundImageIsDark`() {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))

            viewModel.onEvent(AlarmContract.UiEvent.OnBackgroundImageIsDarkToggle(false))

            viewModel.uiState.value.backgroundImageIsDark shouldBe false
        }
    }

    @Nested
    inner class SoundPickingTests {

        @Test
        fun `an external sound is copied and its private URI is selected`() = runTest(testDispatcher) {
            viewModel.onEvent(AlarmContract.UiEvent.OnSoundChange(EXTERNAL_URI))
            testDispatcher.scheduler.advanceUntilIdle()

            soundRepository.importedUris shouldBe listOf(EXTERNAL_URI)
            viewModel.uiState.value.soundUri shouldBe STORED_URI
            viewModel.uiState.value.isCopyingSound shouldBe false
        }

        @Test
        fun `system sounds and the default selection bypass the copy`() = runTest(testDispatcher) {
            listOf("content://media/internal/audio/media/4", "settings:alarm", null).forEach { uri ->
                viewModel.onEvent(AlarmContract.UiEvent.OnSoundChange(uri))
                viewModel.uiState.value.soundUri shouldBe uri
                viewModel.uiState.value.isCopyingSound shouldBe false
            }
            testDispatcher.scheduler.advanceUntilIdle()

            soundRepository.importedUris shouldBe emptyList()
        }

        @Test
        fun `selecting a system sound clears the previous label and resolves the new one`() = runTest(testDispatcher) {
            // Given
            val uri = "content://media/internal/audio/media/4"
            val label = AlarmSoundLabel.Named("Chime")
            soundRepository.labels[null] = Result.success(AlarmSoundLabel.Named("Default bell"))
            soundRepository.labels[uri] = Result.success(label)
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.soundLabel shouldBe AlarmSoundLabel.Named("Default bell")

            // When
            viewModel.onEvent(AlarmContract.UiEvent.OnSoundChange(uri))

            // Then
            viewModel.uiState.value.soundLabel shouldBe null
            testDispatcher.scheduler.advanceUntilIdle()
            viewModel.uiState.value.soundLabel shouldBe label
        }

        @Test
        fun `an imported sound resolves the label of its private copy`() = runTest(testDispatcher) {
            // Given
            val label = AlarmSoundLabel.Named("Bell.ogg")
            soundRepository.labels[STORED_URI] = Result.success(label)

            // When
            viewModel.onEvent(AlarmContract.UiEvent.OnSoundChange(EXTERNAL_URI))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            viewModel.uiState.value.soundLabel shouldBe label
        }

        @Test
        fun `a label lookup failure uses the default label`() = runTest(testDispatcher) {
            // Given
            soundRepository.labels[null] = Result.failure(Failure.ApplicationException("Lookup failed"))

            // When
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            testDispatcher.scheduler.advanceUntilIdle()

            // Then
            viewModel.uiState.value.soundLabel shouldBe AlarmSoundLabel.Default
        }

        @Test
        fun `a failed copy keeps the original URI and shows a message`() = runTest(testDispatcher) {
            soundRepository.importResult = { Result.failure(Failure.ApplicationException("Copy failed")) }

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnSoundChange(EXTERNAL_URI))
                val effect = awaitItem().shouldBeInstanceOf<AlarmContract.UiEffect.ShowMessage>()
                effect.message shouldBe UiText.StringResource(R.string.alarm_sound_copy_failed)
            }
            viewModel.uiState.value.soundUri shouldBe EXTERNAL_URI
            viewModel.uiState.value.isCopyingSound shouldBe false
        }

        @Test
        fun `confirm is ignored while copying and saves the private URI after completion`() = runTest(testDispatcher) {
            val copy = CompletableDeferred<Result<String>>()
            soundRepository.importResult = { copy.await() }

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnSoundChange(EXTERNAL_URI))
                testDispatcher.scheduler.runCurrent()
                viewModel.uiState.value.isCopyingSound shouldBe true

                viewModel.onEvent(AlarmContract.UiEvent.OnConfirmClicked)
                testDispatcher.scheduler.runCurrent()
                expectNoEvents()

                copy.complete(Result.success(STORED_URI))
                testDispatcher.scheduler.runCurrent()
                viewModel.onEvent(AlarmContract.UiEvent.OnConfirmClicked)
                val effect = awaitItem().shouldBeInstanceOf<AlarmContract.UiEffect.ConfirmSave>()
                effect.action.getAlarmSoundUri() shouldBe STORED_URI
            }
        }
    }

    @Nested
    inner class ImagePickedTests {

        @Test
        fun `first pick does not emit a release effect`() = runTest(testDispatcher) {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnImagePicked("content://first"))
                testDispatcher.scheduler.advanceUntilIdle()
                expectNoEvents()
            }
            viewModel.uiState.value.backgroundImageUri shouldBe "content://first"
            viewModel.uiState.value.backgroundType shouldBe AlarmBackgroundType.IMAGE
        }

        @Test
        fun `replacing a stale unsaved pick emits a release effect for the old uri`() = runTest(testDispatcher) {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            viewModel.onEvent(AlarmContract.UiEvent.OnImagePicked("content://first"))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnImagePicked("content://second"))
                val effect = awaitItem()
                effect.shouldBeInstanceOf<AlarmContract.UiEffect.ReleaseImageUri>()
                (effect as AlarmContract.UiEffect.ReleaseImageUri).uri shouldBe "content://first"
            }
            viewModel.uiState.value.backgroundImageUri shouldBe "content://second"
        }

        @Test
        fun `replacing the already-persisted image does not emit a release effect`() = runTest(testDispatcher) {
            // The persisted uri isn't "picked-but-unsaved" from this session - releasing it (if
            // unreferenced elsewhere) is decided later, at confirm time.
            val action = RuleAction.createAlarm(
                id = "alarm-1",
                options = AlarmOptionsConfig(
                    background = AlarmBackgroundConfig(type = AlarmBackgroundType.IMAGE, imageUri = "content://persisted"),
                ),
            )
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnImagePicked("content://new"))
                testDispatcher.scheduler.advanceUntilIdle()
                expectNoEvents()
            }
            viewModel.uiState.value.backgroundImageUri shouldBe "content://new"
        }
    }

    @Nested
    inner class ConfirmClickedTests {

        @Test
        fun `confirm with a changed uri requests a referenced check for the old uri`() = runTest(testDispatcher) {
            val action = RuleAction.createAlarm(
                id = "alarm-1",
                options = AlarmOptionsConfig(
                    background = AlarmBackgroundConfig(type = AlarmBackgroundType.IMAGE, imageUri = "content://old"),
                ),
            )
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))
            viewModel.onEvent(AlarmContract.UiEvent.OnImagePicked("content://new"))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnConfirmClicked)
                val effect = awaitItem()
                effect.shouldBeInstanceOf<AlarmContract.UiEffect.ConfirmSave>()
                (effect as AlarmContract.UiEffect.ConfirmSave).oldUriToCheck shouldBe "content://old"
            }
        }

        @Test
        fun `confirm after leaving IMAGE type requests a referenced check for the old uri`() = runTest(testDispatcher) {
            val action = RuleAction.createAlarm(
                id = "alarm-1",
                options = AlarmOptionsConfig(
                    background = AlarmBackgroundConfig(type = AlarmBackgroundType.IMAGE, imageUri = "content://old"),
                ),
            )
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))
            viewModel.onEvent(AlarmContract.UiEvent.OnBackgroundPresetSelected(AlarmBackgroundPreset.entries.first()))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnConfirmClicked)
                val effect = awaitItem()
                effect.shouldBeInstanceOf<AlarmContract.UiEffect.ConfirmSave>()
                (effect as AlarmContract.UiEffect.ConfirmSave).oldUriToCheck shouldBe "content://old"
            }
        }

        @Test
        fun `confirm with nothing changed requests no referenced check`() = runTest(testDispatcher) {
            val action = RuleAction.createAlarm(
                id = "alarm-1",
                options = AlarmOptionsConfig(
                    background = AlarmBackgroundConfig(type = AlarmBackgroundType.IMAGE, imageUri = "content://old"),
                ),
            )
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnConfirmClicked)
                val effect = awaitItem()
                effect.shouldBeInstanceOf<AlarmContract.UiEffect.ConfirmSave>()
                (effect as AlarmContract.UiEffect.ConfirmSave).oldUriToCheck shouldBe null
            }
        }
    }

    @Nested
    inner class SheetDismissedTests {

        @Test
        fun `dismiss with an unsaved picked uri emits a release effect`() = runTest(testDispatcher) {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            viewModel.onEvent(AlarmContract.UiEvent.OnImagePicked("content://unsaved"))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnSheetDismissed)
                val effect = awaitItem()
                effect.shouldBeInstanceOf<AlarmContract.UiEffect.ReleaseImageUri>()
                (effect as AlarmContract.UiEffect.ReleaseImageUri).uri shouldBe "content://unsaved"
            }
        }

        @Test
        fun `dismiss without picking a new image emits no effect`() = runTest(testDispatcher) {
            val action = RuleAction.createAlarm(
                id = "alarm-1",
                options = AlarmOptionsConfig(
                    background = AlarmBackgroundConfig(type = AlarmBackgroundType.IMAGE, imageUri = "content://persisted"),
                ),
            )
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(action))

            viewModel.effect.test {
                viewModel.onEvent(AlarmContract.UiEvent.OnSheetDismissed)
                testDispatcher.scheduler.advanceUntilIdle()
                expectNoEvents()
            }
        }
    }

    @Nested
    inner class ImageUriReferenceCheckTests {

        @Test
        fun `delegates to the repository and returns its result when the uri is still referenced`() = runTest(testDispatcher) {
            // Given: the repository reports the uri is still referenced by another alarm action
            coEvery {
                ruleRepository.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "alarm-1")
            } returns Result.success(true)

            // When: the ViewModel's suspend wrapper is called (as AlarmBottomSheet would)
            val result = viewModel.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "alarm-1")

            // Then: the repository's result is returned unchanged
            result shouldBe true
            coVerify(exactly = 1) { ruleRepository.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "alarm-1") }
        }

        @Test
        fun `returns false when the repository reports the uri is no longer referenced`() = runTest(testDispatcher) {
            // Given: no other alarm action references the uri
            coEvery {
                ruleRepository.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "alarm-1")
            } returns Result.success(false)

            // When: checking
            val result = viewModel.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "alarm-1")

            // Then: false is returned, so the caller is free to release the grant
            result shouldBe false
        }

        @Test
        fun `fails closed and reports the uri as referenced when the repository call fails`() = runTest(testDispatcher) {
            // Given: the repository check fails (e.g. malformed config JSON, DB error)
            coEvery {
                ruleRepository.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "alarm-1")
            } returns Result.failure(IllegalStateException("db error"))

            // When: checking
            val result = viewModel.isImageUriReferencedByOtherAlarmAction("content://media/bg.jpg", "alarm-1")

            // Then: true is returned, so the caller does not wrongly release a grant that may
            // still be in use
            result shouldBe true
        }
    }

    private class FakeAlarmSoundRepository : AlarmSoundRepository {
        val importedUris = mutableListOf<String>()
        val labels = mutableMapOf<String?, Result<AlarmSoundLabel>>()
        var importResult: suspend () -> Result<String> = { Result.success(STORED_URI) }

        override suspend fun importSound(sourceUri: String): Result<String> {
            importedUris += sourceUri
            return importResult()
        }

        override suspend fun soundLabel(soundUri: String?): Result<AlarmSoundLabel> = labels[soundUri] ?: Result.success(AlarmSoundLabel.Default)

        override suspend fun deleteUnusedSounds(): Result<Int> = Result.success(0)
    }

    private companion object {
        const val EXTERNAL_URI = "content://media/external/audio/media/42"
        const val STORED_URI = "file:///data/files/alarm_sounds/abc123-Bell.ogg"
    }

    @Nested
    inner class RecreationTests {

        @Test
        fun `repeating initialize with the same action keeps the edits`() {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            viewModel.onEvent(AlarmContract.UiEvent.OnSoundToggle(enabled = false))

            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))

            viewModel.uiState.value.soundEnabled shouldBe false
        }

        @Test
        fun `initialize after dismiss starts from defaults again`() {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            viewModel.onEvent(AlarmContract.UiEvent.OnSoundToggle(enabled = false))
            viewModel.onEvent(AlarmContract.UiEvent.OnSheetDismissed)

            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))

            viewModel.uiState.value.soundEnabled shouldBe true
        }

        @Test
        fun `initialize after confirm starts from defaults again`() {
            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))
            viewModel.onEvent(AlarmContract.UiEvent.OnSoundToggle(enabled = false))
            viewModel.onEvent(AlarmContract.UiEvent.OnConfirmClicked)

            viewModel.onEvent(AlarmContract.UiEvent.Initialize(null))

            viewModel.uiState.value.soundEnabled shouldBe true
        }
    }
}
