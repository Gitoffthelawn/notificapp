package dev.gaferneira.notificapp.features.insights.viewmodel

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.InsightsPeriod
import dev.gaferneira.notificapp.domain.model.TrendMetric
import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter
import dev.gaferneira.notificapp.domain.repository.InsightsRepository
import dev.gaferneira.notificapp.features.insights.contract.ActionBreakdownUiState
import dev.gaferneira.notificapp.features.insights.contract.InsightsAttention
import dev.gaferneira.notificapp.features.insights.contract.InsightsBreakdownTab
import dev.gaferneira.notificapp.features.insights.contract.InsightsEffect
import dev.gaferneira.notificapp.features.insights.contract.InsightsEvent
import dev.gaferneira.notificapp.features.insights.contract.InsightsUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class InsightsViewModel @Inject constructor(
    private val insightsRepository: InsightsRepository,
    private val savedStateHandle: SavedStateHandle,
) : MviViewModel<InsightsUiState, InsightsEvent, InsightsEffect>(InsightsUiState(period = savedStateHandle.restorePeriod())) {

    private val period = MutableStateFlow(uiState.value.period)

    /** Bumped by retry: the repository flow completes after a failure, so recovery means re-collecting. */
    private val reloadCount = MutableStateFlow(0)

    /** Collection feeding the open action sheet; cancelled when the sheet closes or the period changes. */
    private var breakdownJob: Job? = null

    init {
        observeSummary()
    }

    override fun onEvent(event: InsightsEvent) {
        when (event) {
            is InsightsEvent.OnPeriodChange -> changePeriod(event.period)
            InsightsEvent.OnRetry -> retry()
            is InsightsEvent.OnChartMetricChange -> changeChartMetric(event.metric)
            // Tiles and totals are window-bound, so their destinations get the same window start.
            InsightsEvent.OnCapturedClick -> sendEffect(InsightsEffect.NavigateToInbox(NotificationStatusFilter.ALL, windowStart()))
            InsightsEvent.OnHandledClick -> sendEffect(InsightsEffect.NavigateToInbox(NotificationStatusFilter.PROCESSED, windowStart()))
            InsightsEvent.OnValuesExtractedClick,
            is InsightsEvent.OnFieldTotalClick,
            -> onValuesEvent(event)
            is InsightsEvent.OnTopAppClick -> navigateFromSheet(
                InsightsEffect.NavigateToInbox(NotificationStatusFilter.ALL, windowStart(), event.packageName),
            )
            is InsightsEvent.OnRuleClick -> navigateFromSheet(InsightsEffect.NavigateToRuleDetails(event.ruleId))
            is InsightsEvent.OnActionClick,
            InsightsEvent.OnActionsRunTileClick,
            InsightsEvent.OnActionBreakdownDismiss,
            is InsightsEvent.OnActionBreakdownRuleClick,
            -> onBreakdownEvent(event)
            InsightsEvent.OnActivityLogClick,
            InsightsEvent.OnWebhooksClick,
            -> onScreenLinkEvent(event)
            is InsightsEvent.OnBreakdownTabSelect,
            InsightsEvent.OnSeeAllClick,
            InsightsEvent.OnFullListSheetDismiss,
            InsightsEvent.OnAttentionClick,
            InsightsEvent.OnAttentionSheetDismiss,
            -> onSheetEvent(event)
            is InsightsEvent.OnMuteWarning -> mute(event)
            is InsightsEvent.OnUnmuteWarning -> unmute(event)
        }
    }

    /** Rows of the full-list and attention sheets reuse the regular events: close those sheets, then navigate. */
    private fun navigateFromSheet(effect: InsightsEffect) {
        closeListSheets()
        sendEffect(effect)
    }

    private fun closeListSheets() {
        setState { copy(fullListSheet = null, isAttentionSheetOpen = false) }
    }

    /** Links to whole screens that take no argument. */
    private fun onScreenLinkEvent(event: InsightsEvent) {
        when (event) {
            InsightsEvent.OnActivityLogClick -> sendEffect(InsightsEffect.NavigateToActivityLog)
            InsightsEvent.OnWebhooksClick -> navigateFromSheet(InsightsEffect.NavigateToWebhooks)
            else -> Unit
        }
    }

    private fun onValuesEvent(event: InsightsEvent) {
        when (event) {
            InsightsEvent.OnValuesExtractedClick -> sendEffect(InsightsEffect.NavigateToDataBrowser(since = windowStart()))
            is InsightsEvent.OnFieldTotalClick -> sendEffect(InsightsEffect.NavigateToDataBrowser(event.ruleId, windowStart()))
            else -> Unit
        }
    }

    private fun onSheetEvent(event: InsightsEvent) {
        when (event) {
            is InsightsEvent.OnBreakdownTabSelect -> setState { copy(selectedBreakdownTab = event.tab) }
            InsightsEvent.OnSeeAllClick -> seeAll()
            InsightsEvent.OnFullListSheetDismiss -> setState { copy(fullListSheet = null) }
            InsightsEvent.OnAttentionClick -> setState { copy(isAttentionSheetOpen = true) }
            InsightsEvent.OnAttentionSheetDismiss -> setState { copy(isAttentionSheetOpen = false) }
            else -> Unit
        }
    }

    private fun mute(event: InsightsEvent.OnMuteWarning) {
        viewModelScope.launch {
            insightsRepository.muteWarning(event.type, event.ruleId, event.duration).onFailure(::reportMuteFailure)
        }
    }

    private fun unmute(event: InsightsEvent.OnUnmuteWarning) {
        viewModelScope.launch {
            insightsRepository.unmuteWarning(event.type, event.ruleId).onFailure(::reportMuteFailure)
        }
    }

    private fun reportMuteFailure(e: Throwable) {
        Timber.e(e, "Failed to update muted warning")
        sendEffect(InsightsEffect.ShowError(UiText.StringResource(R.string.insights_mute_error)))
    }

    private fun seeAll() {
        when (val tab = uiState.value.selectedBreakdownTab) {
            InsightsBreakdownTab.VALUES -> sendEffect(InsightsEffect.NavigateToDataBrowser())
            else -> setState { copy(fullListSheet = tab) }
        }
    }

    private fun onBreakdownEvent(event: InsightsEvent) {
        when (event) {
            is InsightsEvent.OnActionClick -> openActionBreakdown(event.type)
            InsightsEvent.OnActionsRunTileClick -> openActionBreakdown(null)
            InsightsEvent.OnActionBreakdownDismiss -> dismissActionBreakdown()
            is InsightsEvent.OnActionBreakdownRuleClick -> {
                dismissActionBreakdown()
                sendEffect(InsightsEffect.NavigateToRuleDetails(event.ruleId))
            }
            else -> Unit
        }
    }

    /** Start of the window the shown counts use; null only before the first summary (tiles are not shown then). */
    private fun windowStart(): Long? = uiState.value.summary?.windowStart

    private fun changePeriod(newPeriod: InsightsPeriod) {
        val normalized = newPeriod.clamped()
        if (normalized == period.value) return
        dismissActionBreakdown() // its rows belong to the old period
        setState { copy(period = normalized, isLoading = true, error = null, fullListSheet = null) }
        savedStateHandle.savePeriod(normalized)
        period.value = normalized
    }

    private fun changeChartMetric(metric: TrendMetric) {
        setState { copy(chartMetric = metric) }
    }

    private fun openActionBreakdown(type: ActionType?) {
        breakdownJob?.cancel()
        setState { copy(fullListSheet = null, isAttentionSheetOpen = false, actionBreakdown = ActionBreakdownUiState(type = type)) }
        breakdownJob = viewModelScope.launch {
            insightsRepository.observeActionBreakdown(type, period.value).collect { result ->
                result
                    .onSuccess { rows -> setState { copy(actionBreakdown = ActionBreakdownUiState(type, isLoading = false, rows = rows)) } }
                    .onFailure { e ->
                        Timber.e(e, "Failed to load action breakdown")
                        dismissActionBreakdown()
                        sendEffect(InsightsEffect.ShowError(UiText.StringResource(R.string.insights_error_message)))
                    }
            }
        }
    }

    private fun dismissActionBreakdown() {
        breakdownJob?.cancel()
        breakdownJob = null
        setState { copy(actionBreakdown = null) }
    }

    /** The error stays until the result arrives, so the error card shows a retrying button instead of swapping to the skeleton. */
    private fun retry() {
        setState { copy(isLoading = true) }
        reloadCount.value += 1
    }

    /** Keeps an already loaded dashboard and reports through a snackbar; the full error state is only for "nothing to show". */
    private fun handleLoadFailure() {
        val message = UiText.StringResource(R.string.insights_error_message)
        if (uiState.value.summary == null) {
            setState { copy(isLoading = false, error = message) }
        } else {
            setState { copy(isLoading = false, error = null) }
            sendEffect(InsightsEffect.ShowError(message))
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun observeSummary() {
        viewModelScope.launch {
            combine(period, reloadCount) { selected, _ -> selected }
                .flatMapLatest { selected -> insightsRepository.observeSummary(selected) }
                .collect { result ->
                    result
                        .onSuccess { summary ->
                            // The attention sheet stays open across mute/unmute, but closes once no active issue remains.
                            setState {
                                copy(
                                    summary = summary,
                                    isLoading = false,
                                    error = null,
                                    isAttentionSheetOpen = isAttentionSheetOpen && InsightsAttention.from(summary).hasIssues,
                                )
                            }
                        }
                        .onFailure { e ->
                            Timber.e(e, "Failed to load insights")
                            handleLoadFailure()
                        }
                }
        }
    }
}

/** A custom range longer than [MAX_CUSTOM_DAYS] keeps its end and moves its start up, bounding the chart's bar count. */
private fun InsightsPeriod.clamped(): InsightsPeriod = when (this) {
    is InsightsPeriod.Custom -> if (dayCount > MAX_CUSTOM_DAYS) copy(startEpochDay = endEpochDay - (MAX_CUSTOM_DAYS - 1)) else this
    is InsightsPeriod.Preset -> this
}

private fun SavedStateHandle.savePeriod(period: InsightsPeriod) {
    when (period) {
        is InsightsPeriod.Preset -> {
            this[KEY_PRESET_DAYS] = period.days
            this[KEY_CUSTOM_START] = null
            this[KEY_CUSTOM_END] = null
        }
        is InsightsPeriod.Custom -> {
            this[KEY_PRESET_DAYS] = null
            this[KEY_CUSTOM_START] = period.startEpochDay
            this[KEY_CUSTOM_END] = period.endEpochDay
        }
    }
}

/** The period saved by [savePeriod]; the default (7 days) when nothing, or something unusable, was saved. */
private fun SavedStateHandle.restorePeriod(): InsightsPeriod {
    val days = get<Int>(KEY_PRESET_DAYS)
    val start = get<Long>(KEY_CUSTOM_START)
    val end = get<Long>(KEY_CUSTOM_END)
    return when {
        days != null && days > 0 -> InsightsPeriod.Preset(days)
        start != null && end != null && start <= end -> InsightsPeriod.Custom(start, end).clamped()
        else -> InsightsPeriod.DAYS_7
    }
}

/** Longest custom range, in days: a year of daily bars. */
internal const val MAX_CUSTOM_DAYS = 366
private const val KEY_PRESET_DAYS = "insights_period_days"
private const val KEY_CUSTOM_START = "insights_period_custom_start"
private const val KEY_CUSTOM_END = "insights_period_custom_end"
