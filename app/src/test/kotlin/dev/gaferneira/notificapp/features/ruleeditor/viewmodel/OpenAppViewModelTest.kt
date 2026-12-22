package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.core.notification.action.opennotification.AppLaunchTargets
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.repository.InstalledAppsRepository
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiEvent
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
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
class OpenAppViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val app = AppInfo("com.example.auth", "Authenticator")
    private val capability = mockk<OpenNotificationCapability>(relaxed = true)
    private val launchTargets = mockk<AppLaunchTargets> {
        every { canLaunch(app.packageName) } returns true
    }
    private val installedApps = mockk<InstalledAppsRepository> {
        coEvery { getInstalledApps() } returns listOf(app)
    }
    private lateinit var viewModel: OpenAppViewModel
    private val state get() = viewModel.uiState.value

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = OpenAppViewModel(capability, launchTargets, installedApps)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a new action cannot be saved until an app is picked`() = runTest(dispatcher) {
        viewModel.onEvent(UiEvent.Initialize(null))
        dispatcher.scheduler.advanceUntilIdle()
        state.canSave shouldBe false
        state.availableApps shouldBe listOf(app)

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            expectNoEvents()

            viewModel.onEvent(UiEvent.OpenAppPicker)
            viewModel.onEvent(UiEvent.PickApp(app))
            state.pickerOpen shouldBe false
            viewModel.onEvent(UiEvent.Confirm)

            val saved = awaitItem().shouldBeInstanceOf<UiEffect.Save>().action
            saved shouldBe RuleAction.createOpenApp(saved.id, app)
        }
    }

    @Test
    fun `editing an action whose app is missing says so and keeps its identity`() = runTest(dispatcher) {
        every { launchTargets.canLaunch(app.packageName) } returns false
        val action = RuleAction.createOpenApp("existing", app, LockedBehavior.SKIP, isEnabled = false)

        viewModel.onEvent(UiEvent.Initialize(action))
        dispatcher.scheduler.advanceUntilIdle()

        state.app shouldBe app
        state.isAppMissing shouldBe true
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            awaitItem() shouldBe UiEffect.Save(action)
        }
    }

    @Test
    fun `initializing again on rotation keeps the draft until dismissed`() = runTest(dispatcher) {
        val initialize = UiEvent.Initialize(null)
        viewModel.onEvent(initialize)
        viewModel.onEvent(UiEvent.PickApp(app))

        viewModel.onEvent(initialize)

        state.app shouldBe app
        viewModel.onEvent(UiEvent.Dismiss)
        viewModel.onEvent(initialize)
        state.app shouldBe null
    }

    @Test
    fun `refresh rereads availability`() = runTest(dispatcher) {
        viewModel.onEvent(UiEvent.Initialize(null))
        every { capability.canPrompt() } returns true

        viewModel.onEvent(UiEvent.Refresh)

        state.availability shouldBe OpenNotificationAvailability.ALERT
    }
}
