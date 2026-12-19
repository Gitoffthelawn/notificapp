package dev.gaferneira.notificapp.features.alarm.viewmodel

import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AlarmScreenViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private val preferences = FakeUserPreferencesRepository()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(testDispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `the shortcut is unknown until the preference loads`() = runTest(testDispatcher) {
        // Given a fresh screen
        // When nothing has been read yet
        val viewModel = AlarmScreenViewModel(preferences, testDispatcher)

        // Then the state is unknown, so keys go to the system instead of guessing
        viewModel.volumeButtonsEnabled.value shouldBe null
    }

    @Test
    fun `the stored preference is exposed once loaded`() = runTest(testDispatcher) {
        // Given the user turned the shortcut off
        preferences.setAlarmVolumeButtonsEnabled(false)

        // When the screen loads it
        val viewModel = AlarmScreenViewModel(preferences, testDispatcher)
        testDispatcher.scheduler.advanceUntilIdle()

        // Then the screen sees it disabled
        viewModel.volumeButtonsEnabled.value shouldBe false
    }
}
