package dev.gaferneira.notificapp.core.data.repository

import dev.gaferneira.notificapp.core.common.toFailureResult
import dev.gaferneira.notificapp.core.data.local.dao.DailyOutcomesRow
import dev.gaferneira.notificapp.core.data.local.dao.ExtractedFieldValueDao
import dev.gaferneira.notificapp.core.data.local.dao.NotificationDao
import dev.gaferneira.notificapp.core.data.local.dao.RuleDao
import dev.gaferneira.notificapp.core.data.local.dao.RuleExecutionDao
import dev.gaferneira.notificapp.core.data.local.dao.RuleOutcomesRow
import dev.gaferneira.notificapp.core.data.local.dao.WebhookDeliveryDao
import dev.gaferneira.notificapp.core.data.local.mapper.RuleExecutionMapper
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.notification.action.CurrentTimeProvider
import dev.gaferneira.notificapp.domain.model.ActionBreakdownRow
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppActivity
import dev.gaferneira.notificapp.domain.model.AttentionItem
import dev.gaferneira.notificapp.domain.model.FieldTotal
import dev.gaferneira.notificapp.domain.model.InsightsPeriod
import dev.gaferneira.notificapp.domain.model.InsightsSummary
import dev.gaferneira.notificapp.domain.model.MuteDuration
import dev.gaferneira.notificapp.domain.model.OutcomeCounts
import dev.gaferneira.notificapp.domain.model.RuleActivity
import dev.gaferneira.notificapp.domain.model.TrendMetric
import dev.gaferneira.notificapp.domain.model.TrendPoint
import dev.gaferneira.notificapp.domain.model.WarningType
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookHealth
import dev.gaferneira.notificapp.domain.model.preferences.MutedWarning
import dev.gaferneira.notificapp.domain.repository.InsightsRepository
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import dev.gaferneira.notificapp.domain.repository.WebhookRepository
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import timber.log.Timber
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject

/**
 * Implementation of [InsightsRepository].
 *
 * Composes reactive DAO queries (Room re-emits when any observed table changes) plus the webhook
 * list into one [InsightsSummary] per emission. All DAO queries already exclude dry runs. The
 * period/quiet-rule cutoffs are resolved from [CurrentTimeProvider] once per collection, so a
 * long-lived collector keeps its original window until the period is re-observed.
 * Storage errors are mapped to `Failure` (ADR 006) and emitted as `Result.failure`.
 */
@Suppress("LongParameterList") // Hilt-injected composition of five DAOs, two repositories, clock, dispatcher
internal class InsightsRepositoryImpl @Inject constructor(
    private val notificationDao: NotificationDao,
    private val ruleExecutionDao: RuleExecutionDao,
    private val extractedFieldValueDao: ExtractedFieldValueDao,
    private val ruleDao: RuleDao,
    private val webhookRepository: WebhookRepository,
    private val webhookDeliveryDao: WebhookDeliveryDao,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val currentTimeProvider: CurrentTimeProvider,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : InsightsRepository {

    override fun observeSummary(period: InsightsPeriod): Flow<Result<InsightsSummary>> = flow {
        emitAll(summaryFlow(period))
    }
        .conflate() // a burst of rule_executions writes re-triggers the whole combine; keep only the latest summary
        .map { Result.success(it) }
        .catch { e ->
            Timber.e(e, "Failed to observe insights summary")
            emit(e.toFailureResult())
        }
        .flowOn(ioDispatcher)

    override fun observeQuietRuleIds(): Flow<Result<Set<String>>> = flow {
        val now = currentTimeProvider.nowEpochMillis()
        emitAll(
            combine(quietRulesFlow(now), userPreferencesRepository.observeMutedWarnings()) { items, mutes ->
                partitionByMutes(items, mutes, now).first.mapTo(mutableSetOf()) { it.ruleId }
            },
        )
    }
        .distinctUntilChanged()
        .map { Result.success<Set<String>>(it) }
        .catch { e ->
            Timber.e(e, "Failed to observe quiet rules")
            emit(e.toFailureResult())
        }
        .flowOn(ioDispatcher)

    override suspend fun muteWarning(type: WarningType, ruleId: String, duration: MuteDuration): Result<Unit> {
        val now = currentTimeProvider.nowEpochMillis()
        val until = when (duration) {
            MuteDuration.THIRTY_DAYS -> now + AttentionThresholds.MUTE_DAYS * AttentionThresholds.DAY_MILLIS
            MuteDuration.FOREVER -> null
        }
        return userPreferencesRepository.muteWarning(MutedWarning(type.name, ruleId, until), now)
    }

    override suspend fun unmuteWarning(type: WarningType, ruleId: String): Result<Unit> = userPreferencesRepository.unmuteWarning(type.name, ruleId)

    override fun observeActionBreakdown(
        type: ActionType?,
        period: InsightsPeriod,
    ): Flow<Result<ImmutableList<ActionBreakdownRow>>> = flow {
        val window = resolveWindow(period, currentTimeProvider.nowEpochMillis())
        emitAll(
            ruleExecutionDao.observeRuleActionResultsBetween(window.startMillis, window.endMillis)
                .map { rows -> aggregateActionBreakdown(rows, type).toImmutableList() },
        )
    }
        .map { Result.success(it) }
        .catch { e ->
            Timber.e(e, "Failed to observe action breakdown")
            emit(e.toFailureResult())
        }
        .flowOn(ioDispatcher)

    /** Resolved [period]: its first and last local day plus the epoch-millis bounds `[startMillis, endMillis)` every query uses. */
    private data class Window(val firstDay: LocalDate, val dayCount: Int, val startMillis: Long, val endMillis: Long)

    private fun resolveWindow(period: InsightsPeriod, nowMillis: Long): Window {
        // Assumes the device zone matches SQLite's 'localtime' used by the daily-count queries
        // (e.g. RuleExecutionDao.observeDailyCountsBetween); the zero-fill below and that bucketing must agree.
        val zone = ZoneId.systemDefault()
        val (firstDay, lastDay) = when (period) {
            is InsightsPeriod.Preset -> {
                val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
                today.minusDays((period.days - 1).toLong()) to today
            }
            is InsightsPeriod.Custom -> LocalDate.ofEpochDay(period.startEpochDay) to LocalDate.ofEpochDay(period.endEpochDay)
        }
        return Window(
            firstDay = firstDay,
            dayCount = period.dayCount,
            startMillis = firstDay.atStartOfDay(zone).toInstant().toEpochMilli(),
            // Exclusive: the local midnight after the last day, so the whole last day counts (DST-safe).
            endMillis = lastDay.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
        )
    }

    private fun summaryFlow(period: InsightsPeriod): Flow<InsightsSummary> {
        val nowMillis = currentTimeProvider.nowEpochMillis()
        val window = resolveWindow(period, nowMillis)
        val since = window.startMillis
        val until = window.endMillis

        return combine(
            overviewFlow(since, until),
            breakdownFlow(since, until),
            actionStatsFlow(since, until),
            combine(webhookHealthFlow(), attentionFlow(nowMillis)) { webhooks, attention -> webhooks to attention },
            trendsFlow(since, until),
        ) { overview, breakdown, actions, (webhooks, attention), dailySeries ->
            InsightsSummary(
                period = period,
                windowStart = since,
                windowEnd = until,
                capturedCount = overview.captured,
                handledCount = overview.handled,
                actionsRunCount = actions.runCount,
                actionsFailedCount = actions.failedCount,
                valuesExtractedCount = overview.values,
                trends = dailySeries.mapValues { (_, daily) -> zeroFill(daily, window.firstDay, window.dayCount).toImmutableList() }.toImmutableMap(),
                fieldTotals = breakdown.fieldTotals.toImmutableList(),
                topRules = breakdown.topRules.toImmutableList(),
                attentionItems = attention.shown.toImmutableList(),
                mutedItems = attention.muted.toImmutableList(),
                actionOutcomes = actions.byType.toImmutableMap(),
                webhooks = webhooks.toImmutableList(),
                topApps = breakdown.topApps.toImmutableList(),
                hasAnyRules = overview.ruleCount > 0,
            )
        }
    }

    private fun overviewFlow(since: Long, until: Long): Flow<Overview> = combine(
        notificationDao.observeCountBetween(since, until),
        notificationDao.observeProcessedCountBetween(since, until),
        extractedFieldValueDao.observeCountBetween(since, until),
        ruleDao.observeCount(),
    ) { captured, handled, values, rules -> Overview(captured, handled, values, rules) }

    private fun breakdownFlow(since: Long, until: Long): Flow<Breakdown> = combine(
        extractedFieldValueDao.observeNumericTotalsBetween(since, until),
        ruleExecutionDao.observeTopRulesBetween(since, until, TOP_LIMIT),
        notificationDao.observeTopAppsBetween(since, until, TOP_LIMIT),
    ) { totals, top, apps -> Breakdown(totals, top, apps) }

    /**
     * Per-rule warnings (independent of the selected period, each with its own fixed window) split by the
     * user's mutes. [nowMillis] is fixed per collection, so a 30-day mute expires on the next re-observation.
     */
    private fun attentionFlow(nowMillis: Long): Flow<Attention> {
        val day = AttentionThresholds.DAY_MILLIS
        val quiet = quietRulesFlow(nowMillis)
        val dryRun = ruleDao.observeDryRunRulesSavedBefore(nowMillis - AttentionThresholds.DRY_RUN_DAYS * day)
            .map { rows -> rows.map { it.toDryRunItem(nowMillis) } }
        val unmonitored = ruleDao.observeUnmonitoredTargets().map { unmonitoredAppItems(it) }
        val broadSince = nowMillis - AttentionThresholds.BROAD_WINDOW_DAYS * day
        val broad = combine(
            ruleExecutionDao.observeEnabledRuleRunCountsSince(broadSince),
            notificationDao.observeCountBetween(broadSince, nowMillis + 1),
        ) { runs, total -> tooBroadItems(runs, total) }
        val failing = ruleExecutionDao
            .observeRuleActionResultsBetween(nowMillis - AttentionThresholds.FAILURE_WINDOW_DAYS * day, nowMillis + 1)
            .map { failingActionItems(it) }
        return combine(
            combine(quiet, unmonitored, dryRun, broad, failing) { q, u, d, b, f -> q + u + d + b + f },
            userPreferencesRepository.observeMutedWarnings(),
        ) { items, mutes ->
            val (shown, muted) = partitionByMutes(items, mutes, nowMillis)
            Attention(shown, muted)
        }
    }

    private fun quietRulesFlow(nowMillis: Long): Flow<List<AttentionItem>> = ruleDao.observeQuietRulesSince(
        since = nowMillis - AttentionThresholds.QUIET_WINDOW_DAYS * AttentionThresholds.DAY_MILLIS,
        settledBefore = nowMillis - AttentionThresholds.QUIET_GRACE_DAYS * AttentionThresholds.DAY_MILLIS,
    ).map { rows -> rows.map { it.toQuietItem(nowMillis) } }

    /** Sparse daily counts per [TrendMetric], in enum order; each series uses the predicate of its tile. */
    private fun trendsFlow(since: Long, until: Long): Flow<Map<TrendMetric, List<TrendPoint>>> = combine(
        notificationDao.observeDailyCountsBetween(since, until),
        notificationDao.observeDailyProcessedCountsBetween(since, until),
        ruleExecutionDao.observeDailyCountsBetween(since, until),
        ruleExecutionDao.observeDailyActionResultsBetween(since, until),
    ) { captured, handled, ruleRuns, outcomes ->
        mapOf(
            TrendMetric.NOTIFICATIONS to captured,
            TrendMetric.HANDLED to handled,
            TrendMetric.RULE_RUNS to ruleRuns,
            TrendMetric.ACTIONS_FAILED to dailyFailedCounts(outcomes),
        )
    }

    private fun actionStatsFlow(since: Long, until: Long): Flow<ActionStats> = ruleExecutionDao.observeActionResultsBetween(since, until)
        .map { rawResults -> aggregateActionResults(rawResults) }

    private fun webhookHealthFlow(): Flow<List<WebhookHealth>> = combine(
        webhookRepository.observeWebhooks(),
        webhookDeliveryDao.observeUnresolvedCounts(),
    ) { webhooks, pending ->
        val pendingByWebhook = pending.associate { it.webhookId to it.count }
        webhooks.map { it.toHealth(pendingByWebhook[it.id] ?: 0) }
    }

    private fun Webhook.toHealth(pending: Int) = WebhookHealth(
        webhookId = id,
        name = name,
        lastStatus = lastDeliveryStatus,
        lastDeliveryAt = lastDeliveryAt,
        pendingRetries = pending,
    )

    private fun zeroFill(daily: List<TrendPoint>, firstDay: LocalDate, days: Int): List<TrendPoint> {
        val countsByDate = daily.associate { it.date to it.count }
        return (0 until days).map { offset ->
            val date = firstDay.plusDays(offset.toLong()).format(DateTimeFormatter.ISO_LOCAL_DATE)
            TrendPoint(date = date, count = countsByDate[date] ?: 0)
        }
    }

    private data class Attention(val shown: List<AttentionItem>, val muted: List<AttentionItem>)

    private data class Overview(val captured: Int, val handled: Int, val values: Int, val ruleCount: Int)

    private data class Breakdown(
        val fieldTotals: List<FieldTotal>,
        val topRules: List<RuleActivity>,
        val topApps: List<AppActivity>,
    )

    private companion object {
        // The dashboard card shows the first rows; the "See all" sheets list the rest, so load more than fit on screen.
        const val TOP_LIMIT = 50
    }
}

/** Aggregated action outcomes: totals plus per-[ActionType] counts. */
internal data class ActionStats(
    val runCount: Int,
    val failedCount: Int,
    val byType: Map<ActionType, OutcomeCounts>,
)

/**
 * Folds raw `action_results` JSON blobs into [ActionStats]. `SUCCESS` and `FAILED` count as "run";
 * `SKIPPED` and `SUPPRESSED` both land in [OutcomeCounts.skipped]. Each result carries its own action
 * type snapshot, so results of actions since edited or deleted are still attributed. Results with no
 * recorded outcome (unknown outcome name) are ignored.
 */
internal fun aggregateActionResults(rawResults: List<String>): ActionStats {
    val byType = mutableMapOf<ActionType, OutcomeCounts>()
    var runCount = 0
    var failedCount = 0
    rawResults.forEach { raw ->
        RuleExecutionMapper.decodeActionResults(raw).forEach { result ->
            val outcome = result.outcome ?: return@forEach
            if (outcome == ActionOutcome.SUCCESS || outcome == ActionOutcome.FAILED) runCount++
            if (outcome == ActionOutcome.FAILED) failedCount++
            byType[result.type] = (byType[result.type] ?: OutcomeCounts()).withOutcome(outcome)
        }
    }
    return ActionStats(runCount, failedCount, byType.toSortedMap())
}

/** Grouping key of [aggregateActionBreakdown]; deleted rules (null id) are told apart by their snapshot name. */
internal data class BreakdownKey(val type: ActionType, val ruleId: String?, val ruleName: String)

private fun OutcomeCounts.withOutcome(outcome: ActionOutcome): OutcomeCounts = when (outcome) {
    ActionOutcome.SUCCESS -> copy(success = success + 1)
    ActionOutcome.FAILED -> copy(failed = failed + 1)
    ActionOutcome.SKIPPED, ActionOutcome.SUPPRESSED -> copy(skipped = skipped + 1)
}

/** Failed outcomes per day, counted like [ActionStats.failedCount] so the series sums to the "failed" tile. */
internal fun dailyFailedCounts(rows: List<DailyOutcomesRow>): List<TrendPoint> = rows
    .groupBy { it.date }
    .map { (date, dayRows) ->
        val failed = dayRows.sumOf { row -> RuleExecutionMapper.decodeActionResults(row.actionResults).count { it.outcome == ActionOutcome.FAILED } }
        TrendPoint(date = date, count = failed)
    }
    .filter { it.count > 0 }
    .sortedBy { it.date }

/**
 * Groups raw results into one [ActionBreakdownRow] per (action type, rule), counted like
 * [aggregateActionResults] (suppressed counts as skipped). [type] keeps only that action type. Rows with
 * the most failures come first, then the busiest, then by name.
 */
internal fun aggregateActionBreakdown(
    rows: List<RuleOutcomesRow>,
    type: ActionType?,
): List<ActionBreakdownRow> {
    val grouped = mutableMapOf<BreakdownKey, OutcomeCounts>()
    rows.forEach { row ->
        RuleExecutionMapper.decodeActionResults(row.actionResults).forEach { result ->
            val outcome = result.outcome ?: return@forEach
            if (type != null && result.type != type) return@forEach
            val key = BreakdownKey(result.type, row.ruleId, if (row.ruleId == null) row.ruleName else "")
            grouped[key] = (grouped[key] ?: OutcomeCounts()).withOutcome(outcome)
        }
    }
    val names = rows.associate { (it.ruleId ?: it.ruleName) to it.ruleName }
    return grouped.map { (key, counts) ->
        ActionBreakdownRow(key.type, key.ruleId, names.getValue(key.ruleId ?: key.ruleName), counts)
    }.sortedWith(
        compareByDescending<ActionBreakdownRow> { it.counts.failed }
            .thenByDescending { it.counts.success + it.counts.skipped }
            .thenBy { it.ruleName }
            .thenBy { it.type },
    )
}
