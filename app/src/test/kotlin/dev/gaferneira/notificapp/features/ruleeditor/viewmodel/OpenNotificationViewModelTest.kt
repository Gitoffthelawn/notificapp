package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEvent
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

@OptIn(ExperimentalCoroutinesApi::class)
class OpenNotificationViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    private val capability = FakeCapability()
    private lateinit var viewModel: OpenNotificationViewModel
    private val state get() = viewModel.uiState.value
    private val initialize = UiEvent.Initialize(null)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = OpenNotificationViewModel(capability)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @ParameterizedTest
    @CsvSource("true, false, AUTOMATIC", "true, true, AUTOMATIC", "false, true, ALERT", "false, false, BLOCKED")
    fun `initialization reads availability and all states can be saved`(
        direct: Boolean,
        prompt: Boolean,
        expected: OpenNotificationAvailability,
    ) = runTest {
        capability.direct = direct
        capability.prompt = prompt

        viewModel.onEvent(initialize)

        state.availability shouldBe expected
        state.lockedBehavior shouldBe LockedBehavior.ASK
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            awaitItem().shouldBeInstanceOf<UiEffect.Save>().action.getLockedBehavior() shouldBe LockedBehavior.ASK
        }
    }

    @Test
    fun `refresh updates availability and keeps an edited choice`() {
        viewModel.onEvent(initialize)
        viewModel.onEvent(UiEvent.SelectLockedBehavior(LockedBehavior.SKIP))
        capability.prompt = true

        viewModel.onEvent(UiEvent.RefreshAvailability)

        state.availability shouldBe OpenNotificationAvailability.ALERT
        state.lockedBehavior shouldBe LockedBehavior.SKIP
    }

    @Test
    fun `initializing again on rotation keeps the draft until dismissed`() {
        viewModel.onEvent(initialize)
        viewModel.onEvent(UiEvent.SelectLockedBehavior(LockedBehavior.SKIP))

        viewModel.onEvent(initialize)

        state.lockedBehavior shouldBe LockedBehavior.SKIP
        viewModel.onEvent(UiEvent.Dismiss)
        viewModel.onEvent(initialize)
        state.lockedBehavior shouldBe LockedBehavior.ASK
    }

    @Test
    fun `editing loads the saved choice and preserves the action identity and enabled flag`() = runTest {
        val action = RuleAction.createOpenNotification("existing", LockedBehavior.SKIP, isEnabled = false)
        viewModel.onEvent(UiEvent.Initialize(action))
        state.lockedBehavior shouldBe LockedBehavior.SKIP
        viewModel.onEvent(UiEvent.SelectLockedBehavior(LockedBehavior.ASK))

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Confirm)
            awaitItem() shouldBe UiEffect.Save(RuleAction.createOpenNotification("existing", LockedBehavior.ASK, isEnabled = false))
        }
    }

    @Test
    fun `still blocked after requesting permission opens notification settings`() = runTest {
        viewModel.onEvent(initialize)

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.EnableNotifications)
            awaitItem() shouldBe UiEffect.RequestNotificationPermission
            viewModel.onEvent(UiEvent.NotificationPermissionReturned)
            awaitItem() shouldBe UiEffect.OpenNotificationSettings
        }
    }

    @Test
    fun `granted permission shows alert availability without opening settings`() = runTest {
        viewModel.onEvent(initialize)
        capability.prompt = true

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.NotificationPermissionReturned)
            state.availability shouldBe OpenNotificationAvailability.ALERT
            expectNoEvents()
        }
    }

    @ParameterizedTest
    @CsvSource("true, true, AUTOMATIC, ALERT", "false, true, ALERT, AUTOMATIC", "false, false, BLOCKED, AUTOMATIC")
    fun `opening automatic permission settings leaves availability alone until refresh`(
        direct: Boolean,
        prompt: Boolean,
        before: OpenNotificationAvailability,
        after: OpenNotificationAvailability,
    ) = runTest {
        capability.direct = direct
        capability.prompt = prompt
        viewModel.onEvent(initialize)

        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OpenAutomaticPermissionSettings)
            awaitItem() shouldBe UiEffect.OpenAutomaticSettings
            capability.direct = !direct
            state.availability shouldBe before

            viewModel.onEvent(UiEvent.RefreshAvailability)
            state.availability shouldBe after
        }
    }

    private class FakeCapability : OpenNotificationCapability {
        var direct = false
        var prompt = false

        override fun canOpenDirectly() = direct

        override fun canPrompt() = prompt
    }
}
