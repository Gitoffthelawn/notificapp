package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.DEFAULT_MUTE_WINDOW_MINUTES
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getMuteAlertAfterRead
import dev.gaferneira.notificapp.domain.model.getMuteMode
import dev.gaferneira.notificapp.domain.model.getMuteWindowMinutes
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiState
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID
import javax.inject.Inject

/**
 * Offers the two ways to silence: saving the Mute action, or the per-category switch in Android
 * settings, which stores nothing in the rule (rule-action-authoring spec).
 */
@HiltViewModel
class MuteNotificationViewModel @Inject constructor() : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    private var lastInitialization: UiEvent.Initialize? = null

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event)
            is UiEvent.SelectMode -> setState { copy(mode = event.mode) }
            is UiEvent.ChangeWindow -> setState { copy(windowMinutes = event.minutes) }
            is UiEvent.ChangeAlertAfterRead -> setState { copy(alertAfterRead = event.enabled) }
            UiEvent.ToggleApps -> setState { copy(appsExpanded = !appsExpanded) }
            is UiEvent.OpenAppSettings -> sendEffect(UiEffect.OpenAppSettings(event.packageName))
            UiEvent.OpenSystemSettings -> sendEffect(UiEffect.OpenSystemSettings)
            UiEvent.Confirm -> confirm()
            UiEvent.Dismiss -> lastInitialization = null
        }
    }

    private fun initialize(event: UiEvent.Initialize) {
        if (lastInitialization == event) return
        lastInitialization = event
        // Only an include list names the apps the rule is about; an exclude list names the opposite.
        setState {
            UiState(
                apps = if (event.isIncludeMode) event.targetApps else persistentListOf(),
                mode = event.initial?.getMuteMode() ?: MuteMode.EVERY_MATCH,
                windowMinutes = event.initial?.getMuteWindowMinutes() ?: DEFAULT_MUTE_WINDOW_MINUTES,
                alertAfterRead = event.initial?.getMuteAlertAfterRead() ?: true,
            )
        }
    }

    private fun confirm() {
        val initialization = lastInitialization ?: return
        val initial = initialization.initial
        sendEffect(
            UiEffect.Save(
                RuleAction.createMute(
                    id = initial?.id ?: UUID.randomUUID().toString(),
                    mode = uiState.value.mode,
                    windowMinutes = uiState.value.windowMinutes,
                    isEnabled = initial?.isEnabled ?: true,
                    alertAfterRead = uiState.value.alertAfterRead,
                ),
            ),
        )
        lastInitialization = null
    }
}
