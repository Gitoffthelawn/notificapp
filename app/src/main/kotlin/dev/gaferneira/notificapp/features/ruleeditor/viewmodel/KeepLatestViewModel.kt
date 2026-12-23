package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.KeepLatestScope
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getKeepLatestScope
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.KeepLatestContract.UiState
import java.util.UUID
import javax.inject.Inject

/** Picks which older notifications the Keep only the latest action takes down. */
@HiltViewModel
class KeepLatestViewModel @Inject constructor() : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    private var lastInitialization: UiEvent.Initialize? = null

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event)
            is UiEvent.SelectScope -> setState { copy(scope = event.scope) }
            UiEvent.Confirm -> confirm()
            UiEvent.Dismiss -> lastInitialization = null
        }
    }

    private fun initialize(event: UiEvent.Initialize) {
        if (lastInitialization == event) return
        lastInitialization = event
        setState { UiState(scope = event.initial?.getKeepLatestScope() ?: KeepLatestScope.CONVERSATION) }
    }

    private fun confirm() {
        val initialization = lastInitialization ?: return
        val initial = initialization.initial
        lastInitialization = null
        sendEffect(
            UiEffect.Save(
                RuleAction.createKeepLatest(
                    id = initial?.id ?: UUID.randomUUID().toString(),
                    scope = uiState.value.scope,
                    isEnabled = initial?.isEnabled ?: true,
                ),
            ),
        )
    }
}
