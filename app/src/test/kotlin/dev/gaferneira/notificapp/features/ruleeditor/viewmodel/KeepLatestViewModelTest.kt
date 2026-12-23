package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import app.cash.turbine.test
import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getKeepLatestScope
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiEvent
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

@OptIn(ExperimentalCoroutinesApi::class)
class KeepLatestViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private lateinit var viewModel: KeepLatestViewModel

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        viewModel = KeepLatestViewModel()
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `a new action starts on each conversation`() {
        viewModel.onEvent(UiEvent.Initialize(null))

        viewModel.uiState.value.scope shouldBe KeepLatestScope.CONVERSATION
    }

    @Test
    fun `confirm saves the chosen scope`() = runTest(dispatcher) {
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Initialize(null))

            viewModel.onEvent(UiEvent.SelectScope(KeepLatestScope.APP))
            viewModel.onEvent(UiEvent.Confirm)

            awaitItem().shouldBeInstanceOf<UiEffect.Save>().action.getKeepLatestScope() shouldBe KeepLatestScope.APP
        }
    }

    @Test
    fun `confirming an edit keeps the id, the enabled flag and the scope`() = runTest(dispatcher) {
        val existing = RuleAction.createKeepLatest("keep", KeepLatestScope.APP, isEnabled = false)
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Initialize(existing))

            viewModel.onEvent(UiEvent.Confirm)

            awaitItem() shouldBe UiEffect.Save(existing)
        }
    }

    @Test
    fun `initializing again with the same action keeps the unsaved choice`() {
        viewModel.onEvent(UiEvent.Initialize(null))
        viewModel.onEvent(UiEvent.SelectScope(KeepLatestScope.APP))

        viewModel.onEvent(UiEvent.Initialize(null))

        viewModel.uiState.value.scope shouldBe KeepLatestScope.APP
    }

    @Test
    fun `dismissing saves nothing`() = runTest(dispatcher) {
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.Initialize(null))

            viewModel.onEvent(UiEvent.Dismiss)
            viewModel.onEvent(UiEvent.Confirm)
            dispatcher.scheduler.advanceUntilIdle()

            expectNoEvents()
        }
    }
}
