package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction

/** Editor state and events for the Open the notification action (rule-action-authoring spec). */
object OpenNotificationContract {
    data class UiState(
        val lockedBehavior: LockedBehavior = LockedBehavior.ASK,
        val availability: OpenNotificationAvailability = OpenNotificationAvailability.BLOCKED,
    )

    sealed interface UiEvent {
        data class Initialize(val initial: RuleAction?) : UiEvent
        data class SelectLockedBehavior(val behavior: LockedBehavior) : UiEvent
        data object RefreshAvailability : UiEvent
        data object OpenAutomaticPermissionSettings : UiEvent
        data object EnableNotifications : UiEvent
        data object NotificationPermissionReturned : UiEvent
        data object Confirm : UiEvent
        data object Dismiss : UiEvent
    }

    sealed interface UiEffect {
        data class Save(val action: RuleAction) : UiEffect
        data object OpenAutomaticSettings : UiEffect
        data object RequestNotificationPermission : UiEffect
        data object OpenNotificationSettings : UiEffect
    }
}
