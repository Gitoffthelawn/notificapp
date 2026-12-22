package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.core.ui.mapping.ActionTypeGroup
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf

object ActionTypePickerContract {
    data class UiState(val collapsedGroups: ImmutableSet<ActionTypeGroup> = persistentSetOf())

    sealed interface UiEvent {
        data class ToggleGroup(val group: ActionTypeGroup) : UiEvent
    }

    sealed interface UiEffect
}
