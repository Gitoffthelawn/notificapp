package dev.gaferneira.notificapp.features.activitylog.contract

import androidx.compose.runtime.Immutable
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import dev.gaferneira.notificapp.domain.model.AppInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf

/** Contract of the Activity log: what the rules did, newest first. */
object ActivityLogContract {

    /** The route arguments that seed the filters for one visit. */
    data class VisitArgs(val ruleId: String? = null, val includeDryRun: Boolean = false)

    /** A current rule, offered by the rule filter. */
    data class RuleOption(val id: String, val name: String)

    /** Identifies an action of a rule that still exists. */
    data class ActionKey(val ruleId: String, val actionId: String)

    @Immutable
    data class UiState(
        val filter: ActivityLogFilter = ActivityLogFilter(),
        val rules: ImmutableList<RuleOption> = persistentListOf(),
        val apps: ImmutableList<AppInfo> = persistentListOf(),
        /** Window in minutes of every current "only repeats" mute, looked up once for all rows. */
        val muteWindows: ImmutableMap<ActionKey, Int> = persistentMapOf(),
        /** Whether anything was ever recorded; null until known. */
        val hasExecutions: Boolean? = null,
    ) {
        val isFiltered: Boolean get() = filter != ActivityLogFilter()

        /** Active filter dimensions, for the badge on the filter button. */
        val activeFilterCount: Int
            get() = listOf(filter.ruleId != null, filter.packageNames.isNotEmpty(), filter.outcome != null, filter.includeDryRun).count { it }

        /** The "only repeats" window to show for [actionId] of [entry], if that rule and action still exist. */
        fun muteWindow(entry: ActivityLogEntry, actionId: String): Int? = entry.ruleId?.let { muteWindows[ActionKey(it, actionId)] }
    }

    /** A row of the paged list. */
    sealed interface ListItem {
        data class DayHeader(val epochDay: Long) : ListItem
        data class Run(val entry: ActivityLogEntry) : ListItem
    }

    sealed interface UiEvent {
        /** Null shows every result. */
        data class OnResultChange(val outcome: ActionOutcome?) : UiEvent

        /** Null shows every rule. */
        data class OnRuleChange(val ruleId: String?) : UiEvent

        /** Adds the app to the app filter, or removes it. */
        data class OnAppToggle(val packageName: String) : UiEvent

        data class OnDryRunChange(val include: Boolean) : UiEvent

        data object OnClearFilters : UiEvent

        data class OnRunClick(val entry: ActivityLogEntry) : UiEvent
    }

    sealed interface UiEffect {
        data class NavigateToRuleTrace(val ruleId: String, val notificationId: String) : UiEffect
    }
}
