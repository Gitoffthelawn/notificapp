package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.core.notification.action.opennotification.availability
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiState
import java.util.UUID
import javax.inject.Inject

/** Edits the lock behavior and reads what this phone can do (rule-action-authoring spec). */
@HiltViewModel
class OpenNotificationViewModel @Inject constructor(
    private val capability: OpenNotificationCapability,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    private var lastInitialization: UiEvent.Initialize? = null

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event)
            is UiEvent.SelectLockedBehavior -> setState { copy(lockedBehavior = event.behavior) }
            UiEvent.RefreshAvailability -> refreshAvailability()
            UiEvent.OpenAutomaticPermissionSettings -> sendEffect(UiEffect.OpenAutomaticSettings)
            UiEvent.EnableNotifications -> sendEffect(UiEffect.RequestNotificationPermission)
            UiEvent.NotificationPermissionReturned -> afterNotificationPermission()
            UiEvent.Confirm -> confirm()
            UiEvent.Dismiss -> lastInitialization = null
        }
    }

    private fun initialize(event: UiEvent.Initialize) {
        if (lastInitialization == event) return
        lastInitialization = event
        setState {
            UiState(
                lockedBehavior = event.initial?.getLockedBehavior() ?: LockedBehavior.ASK,
                availability = capability.availability(),
            )
        }
    }

    private fun refreshAvailability() {
        val availability = capability.availability()
        setState { copy(availability = availability) }
    }

    private fun afterNotificationPermission() {
        refreshAvailability()
        if (uiState.value.availability == OpenNotificationAvailability.BLOCKED) {
            sendEffect(UiEffect.OpenNotificationSettings)
        }
    }

    private fun confirm() {
        val initialization = lastInitialization ?: return
        val initial = initialization.initial
        lastInitialization = null
        sendEffect(
            UiEffect.Save(
                RuleAction.createOpenNotification(
                    id = initial?.id ?: UUID.randomUUID().toString(),
                    lockedBehavior = uiState.value.lockedBehavior,
                    isEnabled = initial?.isEnabled ?: true,
                ),
            ),
        )
    }
}
