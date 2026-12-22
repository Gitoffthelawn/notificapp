package dev.gaferneira.notificapp.features.home.contract

import androidx.compose.runtime.Immutable
import dev.gaferneira.notificapp.core.rulesharing.RuleTemplateInfo
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.RuleCoverage
import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

@Immutable
data class PendingRuleReview(val id: String, val name: String, val destinationLabel: UiText)

@Immutable
data class HomeUiState(
    val pendingReviews: ImmutableList<PendingRuleReview> = persistentListOf(),
    val monitoring: MonitoringStatus = MonitoringStatus(),
    val weekStats: WeekStats = WeekStats(),
    val recentActivity: ImmutableList<RecentActivityUi> = persistentListOf(),
    val section: HomeSection = HomeSection.None,
    val isLoading: Boolean = true,
    val hasError: Boolean = false,
)

@Immutable
data class MonitoringStatus(
    val isListenerEnabled: Boolean = false,
    val isPaused: Boolean = false,
    val monitoredAppCount: Int = 0,
    val ruleCount: Int = 0,
)

/**
 * Rolling last-7-days counters behind the Home stat tiles: [captured] notifications and those
 * [handled] by rules (processed), each matching the Inbox list its tile opens.
 */
@Immutable
data class WeekStats(
    val captured: Int = 0,
    val handled: Int = 0,
)

@Immutable
data class RecentActivityUi(
    /** Source notification id, `null` once retention removed it (the row is then not tappable). */
    val notificationId: String?,
    val ruleName: String,
    val title: String?,
    val subtitle: String?,
    val packageName: String,
    val appName: String,
    /** When the rule fired (epoch millis), shown as a relative time. */
    val executedAt: Long,
)

sealed interface HomeSection {
    data class StarterRules(val templates: ImmutableList<RuleTemplateInfo>) : HomeSection
    data class Recurring(val suggestions: ImmutableList<RecurringSuggestionUi>) : HomeSection
    data object None : HomeSection
}

@Immutable
data class RecurringSuggestionUi(
    val packageName: String,
    val appName: String,
    val normalizedTitleKey: String,
    val sampleTitle: String,
    val sampleContent: String?,
    val sampleNotificationId: String,
    val occurrences: Int,
    val coverage: RuleCoverage,
)

sealed interface HomeEvent {
    data class OnReviewRule(val ruleId: String) : HomeEvent
    data object OnSeeAllPendingReviews : HomeEvent
    data object OnResume : HomeEvent
    data object OnRetry : HomeEvent
    data object OnCreateRuleFromScratch : HomeEvent
    data class OnCreateRuleFromSuggestion(val suggestion: RecurringSuggestionUi) : HomeEvent
    data class OnSkipSimilar(val suggestion: RecurringSuggestionUi) : HomeEvent
    data class OnRecentActivityClick(val notificationId: String) : HomeEvent
    data object OnSeeAllActivity : HomeEvent
    data object OnResumeMonitoring : HomeEvent
    data object OnCapturedClick : HomeEvent
    data object OnHandledClick : HomeEvent
}

sealed interface HomeEffect {
    data class NavigateToRuleDetails(val ruleId: String) : HomeEffect
    data object NavigateToRules : HomeEffect
    data class NavigateToRuleEditor(val ruleId: String? = null, val notificationId: String? = null) : HomeEffect
    data class NavigateToNotificationDetail(val notificationId: String) : HomeEffect

    /**
     * [initialStatus] overrides the saved inbox filter for that visit only; null keeps it.
     * [since] limits that visit to notifications at or after it (epoch millis); null = no bound.
     */
    data class NavigateToInbox(val initialStatus: NotificationStatusFilter? = null, val since: Long? = null) : HomeEffect
    data class ShowError(val message: UiText) : HomeEffect
}
