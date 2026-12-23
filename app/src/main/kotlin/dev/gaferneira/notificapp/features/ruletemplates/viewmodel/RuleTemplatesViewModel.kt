package dev.gaferneira.notificapp.features.ruletemplates.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplateInfo
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplates
import dev.gaferneira.notificapp.core.rulesharing.TemplateGoal
import dev.gaferneira.notificapp.core.ui.StringResolver
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplateItem
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesEffect
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesEvent
import dev.gaferneira.notificapp.features.ruletemplates.contract.RuleTemplatesUiState
import dev.gaferneira.notificapp.features.ruletemplates.domain.RankRuleTemplatesUseCase
import dev.gaferneira.notificapp.features.ruletemplates.domain.matchesQuery
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import timber.log.Timber
import java.text.Collator
import javax.inject.Inject

@HiltViewModel
class RuleTemplatesViewModel @Inject constructor(
    private val rankRuleTemplates: RankRuleTemplatesUseCase,
    private val strings: StringResolver,
) : MviViewModel<RuleTemplatesUiState, RuleTemplatesEvent, RuleTemplatesEffect>(initialState()) {

    /** Every template, curated order first and re-ordered once ranking arrives; the query and filters are applied on top. */
    private var ranked: List<RuleTemplateItem> = curatedItems()

    init {
        applyFilters { this }
        loadRanking()
    }

    override fun onEvent(event: RuleTemplatesEvent) {
        when (event) {
            is RuleTemplatesEvent.OnQueryChanged -> applyFilters { copy(query = event.query) }
            is RuleTemplatesEvent.OnGoalSelected -> applyFilters { copy(selectedGoal = event.goal) }
            is RuleTemplatesEvent.OnTopicSelected ->
                applyFilters { copy(selectedTopic = event.topic.takeIf { it != selectedTopic }) }
            RuleTemplatesEvent.OnClearFilters ->
                applyFilters { copy(query = "", selectedGoal = null, selectedTopic = null) }
            is RuleTemplatesEvent.OnTemplateClick ->
                sendEffect(RuleTemplatesEffect.OpenRuleEditor(event.template.assetFileName))
            RuleTemplatesEvent.OnStartFromScratch -> sendEffect(RuleTemplatesEffect.OpenRuleEditor(null))
        }
    }

    private fun loadRanking() {
        viewModelScope.launch {
            try {
                val localizedNames = RuleTemplates.all.associate { it.assetFileName to strings.get(it.nameRes) }
                ranked = rankRuleTemplates(localizedNames)
                applyFilters { this }
            } catch (e: CancellationException) {
                throw e
            } catch (
                @Suppress("TooGenericExceptionCaught") e: Exception,
            ) {
                Timber.w(e, "Template ranking failed, keeping curated order")
            }
        }
    }

    /** Applies [change] to the filters, then re-derives the topics and the list from them. */
    private fun applyFilters(change: RuleTemplatesUiState.() -> RuleTemplatesUiState) {
        setState {
            val next = change()
            val topics = topicsFor(next.selectedGoal)
            val topic = next.selectedTopic?.takeIf { it in topics }
            next.copy(
                topics = topics,
                selectedTopic = topic,
                templates = ranked.filter { it.info.isShown(next.selectedGoal, topic, next.query) }.toImmutableList(),
            )
        }
    }

    /** Topics present in [goal], alphabetical by the label the user reads (accents and case follow the locale). */
    private fun topicsFor(goal: TemplateGoal?): ImmutableList<String> {
        val collator = Collator.getInstance()
        return RuleTemplates.all
            .filter { goal == null || it.goal == goal }
            .distinctBy { it.category }
            .sortedWith(compareBy(collator) { strings.get(it.categoryRes) })
            .map { it.category }
            .toImmutableList()
    }

    private fun RuleTemplateInfo.isShown(goal: TemplateGoal?, topic: String?, query: String): Boolean = (goal == null || this.goal == goal) &&
        (topic == null || category == topic) &&
        (query.isBlank() || matchesQuery(query, listOf(nameRes, descriptionRes, categoryRes, keywordsRes).map(strings::get)))

    private companion object {
        fun curatedItems() = RuleTemplates.all.map { RuleTemplateItem(info = it) }

        fun initialState() = RuleTemplatesUiState(
            templates = curatedItems().toImmutableList(),
        )
    }
}
