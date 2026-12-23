package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.RuleAction

/** Editor state and events for the Keep only the latest action (rule-action-authoring spec). */
object KeepLatestContract {
    data class UiState(val scope: KeepLatestScope = KeepLatestScope.CONVERSATION)

    sealed interface UiEvent {
        data class Initialize(val initial: RuleAction?) : UiEvent
        data class SelectScope(val scope: KeepLatestScope) : UiEvent
        data object Confirm : UiEvent
        data object Dismiss : UiEvent
    }

    sealed interface UiEffect {
        data class Save(val action: RuleAction) : UiEffect
    }
}
