package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.RuleAction
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** Editor state and events for the Mute notification action (rule-action-authoring spec). */
object MuteNotificationContract {
    /** How many app rows show before the rest are folded away. */
    const val COLLAPSED_APP_COUNT = 3

    data class UiState(
        /** The apps whose notification settings can be offered; empty when the rule has no single target. */
        val apps: ImmutableList<AppInfo> = persistentListOf(),
        val appsExpanded: Boolean = false,
    ) {
        val visibleApps: ImmutableList<AppInfo>
            get() = if (appsExpanded) apps else apps.take(COLLAPSED_APP_COUNT).toImmutableList()

        /** Whether some apps are left out of the collapsed list. */
        val canExpand: Boolean get() = apps.size > COLLAPSED_APP_COUNT
    }

    sealed interface UiEvent {
        data class Initialize(
            val initial: RuleAction?,
            val targetApps: ImmutableList<AppInfo>,
            val isIncludeMode: Boolean,
        ) : UiEvent
        data object ToggleApps : UiEvent
        data class OpenAppSettings(val packageName: String) : UiEvent
        data object OpenSystemSettings : UiEvent
        data object Confirm : UiEvent
        data object Dismiss : UiEvent
    }

    sealed interface UiEffect {
        data class Save(val action: RuleAction) : UiEffect
        data class OpenAppSettings(val packageName: String) : UiEffect
        data object OpenSystemSettings : UiEffect
    }
}
