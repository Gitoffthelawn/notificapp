package dev.gaferneira.notificapp.domain.model

/**
 * Structured, string-free description of what a rule does, used to render the plain-language
 * summary ("When a notification from X matches Y, then Z") in the rule editor's review step and on
 * the rule details screen. Kept pure so the content rules are unit-testable; the sentence itself is
 * assembled from string resources in the UI (`core/ui/rule/RuleSummaryText.kt`).
 */
data class RuleSummary(
    val scope: AppScope,
    val conditionMatch: ConditionMatch,
    val conditions: List<RuleCondition>,
    /** Actions to describe, in rule order. Disabled ones are only present when requested from the builder. */
    val actions: List<Action>,
    /** Whether the enabled actions will run, or matches are only recorded (test mode). */
    val actionRun: ActionRun = ActionRun.NONE,
    /** Names of the rule's extracted fields by id, so a condition on an extracted value can name its field. */
    val fieldNames: Map<String, String> = emptyMap(),
) {
    /** An action in the summary; [isEnabled] false means it is configured but currently switched off. */
    data class Action(
        val type: ActionType,
        val isEnabled: Boolean = true,
        val tapTarget: TapActionTarget? = null,
        val quickActionButtons: List<QuickActionButton> = emptyList(),
        val lockedBehavior: LockedBehavior? = null,
        val openAppName: String? = null,
        val muteRepeatsWindowMinutes: Int? = null,
    )

    sealed interface AppScope {
        /** Apps the scope refers to; empty for [AllApps]. */
        val apps: List<AppInfo>

        /**
         * Whether a notification from [packageName] is in scope. Mirrors the SQL of `RuleDao.getRulesForApp`
         * exactly (exact, case-sensitive package equality): [AllApps] includes everything, [Only] just its
         * [apps], [Except] everything but its [apps]. An empty [Only]/[Except] never reaches here from a
         * [Rule] (see [appScope]) but is treated as global too, like the query does.
         */
        fun includes(packageName: String): Boolean = when {
            apps.isEmpty() -> true
            this is Only -> apps.any { it.packageName == packageName }
            else -> apps.none { it.packageName == packageName }
        }

        /** Display names of [apps], falling back to the package name when the name is blank. */
        val appNames: List<String> get() = apps.map { it.name.ifBlank { it.packageName } }

        /** No app restriction. */
        data object AllApps : AppScope {
            override val apps: List<AppInfo> = emptyList()
        }

        /** Only these apps. */
        data class Only(override val apps: List<AppInfo>) : AppScope

        /** Every app except these. */
        data class Except(override val apps: List<AppInfo>) : AppScope
    }

    /** How the conditions are described; [ALL]/[ANY] only apply with two or more conditions. */
    enum class ConditionMatch { NONE, SINGLE, ALL, ANY }

    /** [NONE]: no enabled action to describe; [RUN]: actions execute; [RECORD_ONLY]: test mode, nothing executes. */
    enum class ActionRun { NONE, RUN, RECORD_ONLY }
}

/**
 * Builds the [RuleSummary] of this rule.
 *
 * @param includeDisabledActions false (rule editor) lists only enabled actions; true (rule details)
 *   lists every action and flags the disabled ones via [RuleSummary.Action.isEnabled].
 */
fun Rule.toSummary(includeDisabledActions: Boolean = false): RuleSummary {
    val scope = appScope()
    val match = when {
        conditions.isEmpty() -> RuleSummary.ConditionMatch.NONE
        conditions.size == 1 -> RuleSummary.ConditionMatch.SINGLE
        conditionLogic == ConditionCombinator.ANY -> RuleSummary.ConditionMatch.ANY
        else -> RuleSummary.ConditionMatch.ALL
    }
    val hasEnabledActions = actions.any { it.isEnabled }
    val actionRun = when {
        isDryRun -> RuleSummary.ActionRun.RECORD_ONLY
        !hasEnabledActions -> RuleSummary.ActionRun.NONE
        else -> RuleSummary.ActionRun.RUN
    }
    val described = if (includeDisabledActions) actions else actions.filter { it.isEnabled }
    return RuleSummary(
        scope = scope,
        conditionMatch = match,
        conditions = conditions,
        actions = described.map {
            RuleSummary.Action(
                type = it.type,
                isEnabled = it.isEnabled,
                tapTarget = if (it.type == ActionType.TAP_NOTIFICATION_ACTION) it.getTapActionTarget() else null,
                quickActionButtons = if (it.type == ActionType.QUICK_ACTIONS) it.getQuickActionButtons() else emptyList(),
                lockedBehavior = it.summaryLockedBehavior(),
                openAppName = if (it.type == ActionType.OPEN_APP) it.getOpenAppName() else null,
                muteRepeatsWindowMinutes = it.muteRepeatsWindowMinutesOrNull(),
            )
        },
        actionRun = actionRun,
        fieldNames = actions.filter { it.type == ActionType.SAVE_DATA }.flatMap { it.fields }.associate { it.id to it.name },
    )
}

/** The lock option to describe; an Open an app action without an app has nothing to qualify. */
internal fun RuleAction.summaryLockedBehavior(): LockedBehavior? = getLockedBehavior().takeIf {
    type == ActionType.OPEN_NOTIFICATION || (type == ActionType.OPEN_APP && getOpenAppName() != null)
}

/** This rule's app scope: null or empty [Rule.targetApps] is [RuleSummary.AppScope.AllApps] whatever the mode. */
fun Rule.appScope(): RuleSummary.AppScope {
    val apps = targetApps.orEmpty()
    return when {
        apps.isEmpty() -> RuleSummary.AppScope.AllApps
        isIncludeMode -> RuleSummary.AppScope.Only(apps)
        else -> RuleSummary.AppScope.Except(apps)
    }
}
