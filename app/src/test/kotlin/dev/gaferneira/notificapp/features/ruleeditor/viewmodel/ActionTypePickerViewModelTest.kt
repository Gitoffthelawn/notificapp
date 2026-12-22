package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import dev.gaferneira.notificapp.core.ui.mapping.ActionTypeGroup
import dev.gaferneira.notificapp.features.ruleeditor.contract.ActionTypePickerContract.UiEvent
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ActionTypePickerViewModelTest {
    private val collapsed = CollapsedActionGroups()

    @BeforeEach
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun `every group starts open`() {
        ActionTypePickerViewModel(collapsed).uiState.value.collapsedGroups shouldBe emptySet()
    }

    @Test
    fun `a collapsed group stays collapsed in the next picker until it is opened again`() {
        ActionTypePickerViewModel(collapsed).onEvent(UiEvent.ToggleGroup(ActionTypeGroup.GET_ATTENTION))

        val next = ActionTypePickerViewModel(collapsed)
        next.uiState.value.collapsedGroups shouldBe setOf(ActionTypeGroup.GET_ATTENTION)

        next.onEvent(UiEvent.ToggleGroup(ActionTypeGroup.GET_ATTENTION))
        next.uiState.value.collapsedGroups shouldBe emptySet()
        ActionTypePickerViewModel(collapsed).uiState.value.collapsedGroups shouldBe emptySet()
    }
}
