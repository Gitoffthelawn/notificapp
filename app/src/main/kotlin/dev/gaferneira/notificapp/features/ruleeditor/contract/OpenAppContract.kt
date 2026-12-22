package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Editor state and events for the Open an app action (rule-action-authoring spec). */
object OpenAppContract {
    data class UiState(
        val app: AppInfo? = null,
        /** The chosen app is not installed, or has no screen to open. */
        val isAppMissing: Boolean = false,
        val availableApps: ImmutableList<AppInfo> = persistentListOf(),
        val appsLoading: Boolean = true,
        val pickerOpen: Boolean = false,
        val lockedBehavior: LockedBehavior = LockedBehavior.ASK,
        val availability: OpenNotificationAvailability = OpenNotificationAvailability.BLOCKED,
    ) {
        val canSave: Boolean get() = app != null
    }

    sealed interface UiEvent {
        data class Initialize(val initial: RuleAction?) : UiEvent
        data object OpenAppPicker : UiEvent
        data object CloseAppPicker : UiEvent
        data class PickApp(val app: AppInfo) : UiEvent
        data class SelectLockedBehavior(val behavior: LockedBehavior) : UiEvent
        data object Refresh : UiEvent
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
