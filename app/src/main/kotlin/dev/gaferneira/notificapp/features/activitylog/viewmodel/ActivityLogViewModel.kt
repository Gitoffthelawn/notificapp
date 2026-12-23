package dev.gaferneira.notificapp.features.activitylog.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.PagingData
import androidx.paging.cachedIn
import androidx.paging.insertSeparators
import androidx.paging.map
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.muteRepeatsWindowMinutesOrNull
import dev.gaferneira.notificapp.domain.repository.ActivityLogRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.ActionKey
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.ListItem
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.RuleOption
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEffect
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEvent
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiState
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.VisitArgs
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber
import java.time.Instant
import java.time.ZoneId

/**
 * Activity log ViewModel. Filters are per visit: seeded from the route, kept in [SavedStateHandle] for
 * process death and never persisted. The rules are observed once, so rows need no query of their own.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = ActivityLogViewModel.Factory::class)
class ActivityLogViewModel @AssistedInject constructor(
    @Assisted visitArgs: VisitArgs,
    private val savedStateHandle: SavedStateHandle,
    private val activityLogRepository: ActivityLogRepository,
    private val ruleRepository: RuleRepository,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState(filter = savedStateHandle.restoreFilter(visitArgs))) {

    @AssistedFactory
    interface Factory {
        fun create(visitArgs: VisitArgs): ActivityLogViewModel
    }

    /** The filtered runs with a header opening each day; rebuilt whenever the filters change. */
    val items: Flow<PagingData<ListItem>> = uiState
        .map { it.filter }
        .distinctUntilChanged()
        .flatMapLatest { filter ->
            activityLogRepository.observeEntries(filter).map { pagingData ->
                pagingData
                    .map { ListItem.Run(it) }
                    .insertSeparators { before, after -> dayHeaderBetween(before, after) }
            }
        }
        .cachedIn(viewModelScope)

    init {
        observeRules()
        observeApps()
        observeHasExecutions()
    }

    override fun onEvent(event: UiEvent) {
        val filter = uiState.value.filter
        when (event) {
            is UiEvent.OnResultChange -> apply(filter.copy(outcome = event.outcome))
            is UiEvent.OnRuleChange -> apply(filter.copy(ruleId = event.ruleId))
            is UiEvent.OnAppToggle -> {
                val apps = filter.packageNames
                apply(filter.copy(packageNames = if (event.packageName in apps) apps - event.packageName else apps + event.packageName))
            }
            is UiEvent.OnDryRunChange -> apply(filter.copy(includeDryRun = event.include))
            UiEvent.OnClearFilters -> apply(ActivityLogFilter())
            is UiEvent.OnRunClick -> {
                val ruleId = event.entry.ruleId
                val notificationId = event.entry.notificationId
                if (ruleId != null && notificationId != null) sendEffect(UiEffect.NavigateToRuleTrace(ruleId, notificationId))
            }
        }
    }

    private fun apply(filter: ActivityLogFilter) {
        savedStateHandle.saveFilter(filter)
        setState { copy(filter = filter) }
    }

    private fun observeRules() {
        viewModelScope.launch {
            ruleRepository.observeAllRules()
                .catch { e -> Timber.e(e, "Failed to observe rules for the activity log") }
                .collect { rules ->
                    setState {
                        copy(
                            rules = rules.map { RuleOption(it.id, it.name) }.sortedBy { it.name.lowercase() }.toImmutableList(),
                            muteWindows = rules.muteWindows().toImmutableMap(),
                        )
                    }
                }
        }
    }

    private fun observeApps() {
        viewModelScope.launch {
            activityLogRepository.observeApps()
                .catch { e -> Timber.e(e, "Failed to observe activity log apps") }
                .collect { apps -> setState { copy(apps = apps.toImmutableList()) } }
        }
    }

    private fun observeHasExecutions() {
        viewModelScope.launch {
            activityLogRepository.observeHasExecutions()
                // Unknown: let the list itself report what is wrong.
                .catch { e ->
                    Timber.e(e, "Failed to observe whether there is activity")
                    emit(true)
                }
                .collect { hasExecutions -> setState { copy(hasExecutions = hasExecutions) } }
        }
    }

    private fun List<Rule>.muteWindows(): Map<ActionKey, Int> = flatMap { rule ->
        rule.actions.mapNotNull { action -> action.muteRepeatsWindowMinutesOrNull()?.let { ActionKey(rule.id, action.id) to it } }
    }.toMap()
}

/** A day header before the first row and wherever the calendar day (in [zone]) changes. */
internal fun dayHeaderBetween(
    before: ListItem.Run?,
    after: ListItem.Run?,
    zone: ZoneId = ZoneId.systemDefault(),
): ListItem.DayHeader? {
    if (after == null) return null
    fun ListItem.Run.day() = Instant.ofEpochMilli(entry.createdAt).atZone(zone).toLocalDate().toEpochDay()
    val day = after.day()
    return if (before?.day() != day) ListItem.DayHeader(day) else null
}

private const val KEY_RULE = "activity_rule"
private const val KEY_APPS = "activity_apps"
private const val KEY_OUTCOME = "activity_outcome"
private const val KEY_DRY_RUN = "activity_dry_run"

/** The filter saved by this visit, or the one the route asks for. */
private fun SavedStateHandle.restoreFilter(args: VisitArgs): ActivityLogFilter {
    // The dry-run key is written by every save, so it tells a restored visit from a new one.
    val includeDryRun = get<Boolean>(KEY_DRY_RUN) ?: return ActivityLogFilter(ruleId = args.ruleId, includeDryRun = args.includeDryRun)
    return ActivityLogFilter(
        ruleId = get(KEY_RULE),
        packageNames = get<ArrayList<String>>(KEY_APPS).orEmpty().toSet(),
        outcome = get<String>(KEY_OUTCOME)?.let(ActionOutcome::valueOf),
        includeDryRun = includeDryRun,
    )
}

private fun SavedStateHandle.saveFilter(filter: ActivityLogFilter) {
    set(KEY_RULE, filter.ruleId)
    set(KEY_APPS, ArrayList(filter.packageNames))
    set(KEY_OUTCOME, filter.outcome?.name)
    set(KEY_DRY_RUN, filter.includeDryRun)
}
