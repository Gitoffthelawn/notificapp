package dev.gaferneira.notificapp.features.ruletemplates.contract

import androidx.compose.runtime.Immutable
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplateInfo
import dev.gaferneira.notificapp.core.rulesharing.TemplateGoal
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class RuleTemplatesUiState(
    val query: String = "",
    /** The active goal filter, or null for "All". */
    val selectedGoal: TemplateGoal? = null,
    /** Distinct topics of the templates in [selectedGoal], in catalog order. */
    val topics: ImmutableList<String> = persistentListOf(),
    /** The active topic filter, or null when none is selected. */
    val selectedTopic: String? = null,
    /** Templates matching the query and both filters, most relevant first once ranking has loaded. */
    val templates: ImmutableList<RuleTemplateItem> = persistentListOf(),
)

/**
 * A template plus its local evidence.
 *
 * @property matchCount recent notifications it would have matched, or null when there is no evidence (nothing was tested)
 * @property isAdded whether the user already has a rule that looks like this template
 */
@Immutable
data class RuleTemplateItem(
    val info: RuleTemplateInfo,
    val matchCount: Int? = null,
    val isAdded: Boolean = false,
)

sealed interface RuleTemplatesEvent {
    data class OnQueryChanged(val query: String) : RuleTemplatesEvent
    data class OnGoalSelected(val goal: TemplateGoal?) : RuleTemplatesEvent

    /** Selects [topic], or clears it when it is already selected. */
    data class OnTopicSelected(val topic: String) : RuleTemplatesEvent
    data object OnClearFilters : RuleTemplatesEvent
    data class OnTemplateClick(val template: RuleTemplateInfo) : RuleTemplatesEvent
    data object OnStartFromScratch : RuleTemplatesEvent
}

sealed interface RuleTemplatesEffect {
    /** Open the rule editor; [templateAssetFileName] is null for a blank rule. */
    data class OpenRuleEditor(val templateAssetFileName: String?) : RuleTemplatesEffect
}
