package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.ui.mapping.ActionTypeGroup
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.features.ruleeditor.contract.ActionTypePickerContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.ActionTypePickerContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.ActionTypePickerContract.UiState
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import javax.inject.Inject
import javax.inject.Singleton

/** The picker groups the user collapsed, kept in memory until the app process ends. */
@Singleton
class CollapsedActionGroups @Inject constructor() {
    @Volatile
    var groups: ImmutableSet<ActionTypeGroup> = persistentSetOf()
}

/** Collapses and expands the action picker's groups (rule-action-authoring spec). */
@HiltViewModel
class ActionTypePickerViewModel @Inject constructor(
    private val collapsed: CollapsedActionGroups,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState(collapsed.groups)) {

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.ToggleGroup -> toggle(event.group)
        }
    }

    private fun toggle(group: ActionTypeGroup) {
        val current = uiState.value.collapsedGroups
        val updated = (if (group in current) current - group else current + group).toImmutableSet()
        collapsed.groups = updated
        setState { copy(collapsedGroups = updated) }
    }
}
