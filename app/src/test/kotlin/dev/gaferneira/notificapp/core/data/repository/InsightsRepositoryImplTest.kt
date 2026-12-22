package dev.gaferneira.notificapp.core.data.repository

import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.data.local.dao.DailyOutcomesRow
import dev.gaferneira.notificapp.core.data.local.dao.ExtractedFieldValueDao
import dev.gaferneira.notificapp.core.data.local.dao.NotificationDao
import dev.gaferneira.notificapp.core.data.local.dao.QuietRuleRow
import dev.gaferneira.notificapp.core.data.local.dao.RuleDao
import dev.gaferneira.notificapp.core.data.local.dao.RuleExecutionDao
import dev.gaferneira.notificapp.core.data.local.dao.RuleOutcomesRow
import dev.gaferneira.notificapp.core.data.local.dao.UnmonitoredTargetRow
import dev.gaferneira.notificapp.core.data.local.dao.WebhookDeliveryDao
import dev.gaferneira.notificapp.core.data.local.dao.WebhookPendingCount
import dev.gaferneira.notificapp.core.notification.action.CurrentTimeProvider
import dev.gaferneira.notificapp.domain.model.ActionBreakdownRow
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppActivity
import dev.gaferneira.notificapp.domain.model.AttentionItem
import dev.gaferneira.notificapp.domain.model.FieldTotal
import dev.gaferneira.notificapp.domain.model.InsightsPeriod
import dev.gaferneira.notificapp.domain.model.InsightsSummary
import dev.gaferneira.notificapp.domain.model.MuteDuration
import dev.gaferneira.notificapp.domain.model.OutcomeCounts
import dev.gaferneira.notificapp.domain.model.RuleActivity
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.TrendMetric
import dev.gaferneira.notificapp.domain.model.TrendPoint
import dev.gaferneira.notificapp.domain.model.WarningType
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookDeliveryStatus
import dev.gaferneira.notificapp.domain.model.preferences.MutedWarning
import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeWebhookRepository
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsRepositoryImplTest {

    private val notificationDao = mockk<NotificationDao>()
    private val ruleExecutionDao = mockk<RuleExecutionDao>()
    private val extractedFieldValueDao = mockk<ExtractedFieldValueDao>()
    private val ruleDao = mockk<RuleDao>()
    private val webhookRepository = FakeWebhookRepository()
    private val pendingCounts = MutableStateFlow<List<WebhookPendingCount>>(emptyList())
    private val deliveryDao = mockk<WebhookDeliveryDao> {
        every { observeUnresolvedCounts() } returns pendingCounts
    }
    private val userPreferences = FakeUserPreferencesRepository()
    private val currentTimeProvider = mockk<CurrentTimeProvider> {
        every { nowEpochMillis() } returns NOW
    }

    private fun TestScope.repository() = InsightsRepositoryImpl(
        notificationDao = notificationDao,
        ruleExecutionDao = ruleExecutionDao,
        extractedFieldValueDao = extractedFieldValueDao,
        ruleDao = ruleDao,
        webhookRepository = webhookRepository,
        webhookDeliveryDao = deliveryDao,
        userPreferencesRepository = userPreferences,
        currentTimeProvider = currentTimeProvider,
        ioDispatcher = UnconfinedTestDispatcher(testScheduler),
    )

    @Suppress("LongParameterList") // test stub builder: one named, defaulted knob per DAO stream
    private fun stubDaos(
        captured: Int = 0,
        handled: Int = 0,
        values: Int = 0,
        ruleCount: Int = 1,
        daily: List<TrendPoint> = emptyList(),
        totals: List<FieldTotal> = emptyList(),
        topRules: List<RuleActivity> = emptyList(),
        quiet: List<QuietRuleRow> = emptyList(),
        dryRun: List<QuietRuleRow> = emptyList(),
        unmonitored: List<UnmonitoredTargetRow> = emptyList(),
        runCounts: List<RuleActivity> = emptyList(),
        topApps: List<AppActivity> = emptyList(),
        outcomes: List<String> = emptyList(),
        dailyFlow: Flow<List<TrendPoint>> = flowOf(daily),
        capturedDaily: List<TrendPoint> = emptyList(),
        handledDaily: List<TrendPoint> = emptyList(),
        failedDaily: List<DailyOutcomesRow> = emptyList(),
        ruleOutcomes: List<RuleOutcomesRow> = emptyList(),
    ) {
        every { notificationDao.observeCountBetween(any(), any()) } returns flowOf(captured)
        every { notificationDao.observeProcessedCountBetween(any(), any()) } returns flowOf(handled)
        every { extractedFieldValueDao.observeCountBetween(any(), any()) } returns flowOf(values)
        every { ruleDao.observeCount() } returns flowOf(ruleCount)
        every { ruleExecutionDao.observeDailyCountsBetween(any(), any()) } returns dailyFlow
        every { notificationDao.observeDailyCountsBetween(any(), any()) } returns flowOf(capturedDaily)
        every { notificationDao.observeDailyProcessedCountsBetween(any(), any()) } returns flowOf(handledDaily)
        every { ruleExecutionDao.observeDailyActionResultsBetween(any(), any()) } returns flowOf(failedDaily)
        every { ruleExecutionDao.observeRuleActionResultsBetween(any(), any()) } returns flowOf(ruleOutcomes)
        every { extractedFieldValueDao.observeNumericTotalsBetween(any(), any()) } returns flowOf(totals)
        every { ruleExecutionDao.observeTopRulesBetween(any(), any(), any()) } returns flowOf(topRules)
        every { ruleDao.observeQuietRulesSince(any(), any()) } returns flowOf(quiet)
        every { ruleDao.observeDryRunRulesSavedBefore(any()) } returns flowOf(dryRun)
        every { ruleDao.observeUnmonitoredTargets() } returns flowOf(unmonitored)
        every { ruleExecutionDao.observeEnabledRuleRunCountsSince(any()) } returns flowOf(runCounts)
        every { notificationDao.observeTopAppsBetween(any(), any(), any()) } returns flowOf(topApps)
        every { ruleExecutionDao.observeActionResultsBetween(any(), any()) } returns flowOf(outcomes)
    }

    private suspend fun TestScope.summary(period: InsightsPeriod = InsightsPeriod.DAYS_7): InsightsSummary = repository().observeSummary(period).first().getOrThrow()

    @Test
    fun `given sparse daily counts, when observing 7 days, then trend is zero-filled oldest first`() = runTest {
        stubDaos(daily = listOf(TrendPoint("2026-03-13", 4)))

        val trend = summary().trends.getValue(TrendMetric.RULE_RUNS)

        trend.map { it.date } shouldBe (9..15).map { "2026-03-%02d".format(it) }
        trend.map { it.count } shouldBe listOf(0, 0, 0, 0, 4, 0, 0)
    }

    @Test
    fun `given daily rows for every metric, when observing, then each series is zero-filled and bucketed on its own`() = runTest {
        stubDaos(
            capturedDaily = listOf(TrendPoint("2026-03-14", 6)),
            handledDaily = listOf(TrendPoint("2026-03-15", 2)),
            daily = listOf(TrendPoint("2026-03-13", 4)),
            failedDaily = listOf(
                DailyOutcomesRow("2026-03-12", results(WEBHOOK to "FAILED", DISMISS to "SUCCESS")),
                DailyOutcomesRow("2026-03-12", results(WEBHOOK to "FAILED", DISMISS to "FAILED")),
                DailyOutcomesRow("2026-03-11", results(WEBHOOK to "SUCCESS")),
                DailyOutcomesRow("2026-03-10", "not json"),
            ),
        )

        val trends = summary().trends

        trends.keys.toList() shouldBe TrendMetric.entries
        trends.values.forEach { it.size shouldBe 7 }
        trends.getValue(TrendMetric.NOTIFICATIONS).map { it.count } shouldBe listOf(0, 0, 0, 0, 0, 6, 0)
        trends.getValue(TrendMetric.HANDLED).map { it.count } shouldBe listOf(0, 0, 0, 0, 0, 0, 2)
        trends.getValue(TrendMetric.RULE_RUNS).map { it.count } shouldBe listOf(0, 0, 0, 0, 4, 0, 0)
        trends.getValue(TrendMetric.ACTIONS_FAILED).map { it.count } shouldBe listOf(0, 0, 0, 3, 0, 0, 0)
    }

    @Test
    fun `given the 30 day period, when observing, then trend spans 30 days and since is the first local midnight`() = runTest {
        stubDaos()
        val sinceSlot = mutableListOf<Long>()
        every { ruleExecutionDao.observeDailyCountsBetween(capture(sinceSlot), any()) } returns flowOf(emptyList())

        val trend = summary(InsightsPeriod.DAYS_30).trends.getValue(TrendMetric.RULE_RUNS)

        trend.size shouldBe 30
        trend.first().date shouldBe "2026-02-14"
        trend.last().date shouldBe "2026-03-15"
        sinceSlot.single() shouldBe LocalDate.of(2026, 2, 14).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    @Test
    fun `given counts from the DAOs, when observing, then overview and empty-state flag map through`() = runTest {
        stubDaos(captured = 12, handled = 5, values = 7, ruleCount = 0)

        val result = summary()

        result.capturedCount shouldBe 12
        result.handledCount shouldBe 5
        result.valuesExtractedCount shouldBe 7
        result.hasAnyRules shouldBe false
    }

    @Test
    fun `given the 7 day period, when observing, then windowStart is the bound every overview count uses`() = runTest {
        stubDaos()
        val bounds = mutableListOf<Long>()
        val untilBounds = mutableListOf<Long>()
        every { notificationDao.observeCountBetween(capture(bounds), capture(untilBounds)) } returns flowOf(0)
        every { notificationDao.observeProcessedCountBetween(capture(bounds), capture(untilBounds)) } returns flowOf(0)
        every { extractedFieldValueDao.observeCountBetween(capture(bounds), capture(untilBounds)) } returns flowOf(0)
        every { extractedFieldValueDao.observeNumericTotalsBetween(capture(bounds), capture(untilBounds)) } returns flowOf(emptyList())

        val result = summary()

        result.windowStart shouldBe LocalDate.of(2026, 3, 9).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        bounds.filter { it != NOW - THIRTY_DAYS_MILLIS } shouldBe List(4) { result.windowStart }
        // Upper bound is the local midnight after today, so the whole current day counts.
        result.windowEnd shouldBe LocalDate.of(2026, 3, 16).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        untilBounds.filter { it != NOW + 1 } shouldBe List(4) { result.windowEnd }
    }

    @Test
    fun `given a custom range, when observing, then every query is bounded to its first midnight and the midnight after its last day`() = runTest {
        stubDaos()
        val sinceBounds = mutableListOf<Long>()
        val untilBounds = mutableListOf<Long>()
        every { notificationDao.observeCountBetween(capture(sinceBounds), capture(untilBounds)) } returns flowOf(0)
        every { notificationDao.observeDailyCountsBetween(capture(sinceBounds), capture(untilBounds)) } returns flowOf(emptyList())
        every { ruleExecutionDao.observeTopRulesBetween(capture(sinceBounds), capture(untilBounds), any()) } returns flowOf(emptyList())
        every { ruleExecutionDao.observeActionResultsBetween(capture(sinceBounds), capture(untilBounds)) } returns flowOf(emptyList())
        val first = LocalDate.of(2026, 1, 10)
        val last = LocalDate.of(2026, 1, 12)

        val result = summary(InsightsPeriod.Custom(first.toEpochDay(), last.toEpochDay()))

        val zone = ZoneId.systemDefault()
        result.windowStart shouldBe first.atStartOfDay(zone).toInstant().toEpochMilli()
        result.windowEnd shouldBe last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        // The too-broad warning has its own fixed 30-day window (NOW-30d .. NOW+1), not the period.
        sinceBounds.filter { it != NOW - THIRTY_DAYS_MILLIS } shouldBe List(4) { result.windowStart }
        untilBounds.filter { it != NOW + 1 } shouldBe List(4) { result.windowEnd }
    }

    @Test
    fun `given a custom range in the past, when observing, then trend buckets cover exactly its days`() = runTest {
        stubDaos(daily = listOf(TrendPoint("2026-01-11", 4)))

        val trend = summary(InsightsPeriod.Custom(LocalDate.of(2026, 1, 10).toEpochDay(), LocalDate.of(2026, 1, 13).toEpochDay()))
            .trends.getValue(TrendMetric.RULE_RUNS)

        trend.map { it.date } shouldBe listOf("2026-01-10", "2026-01-11", "2026-01-12", "2026-01-13")
        trend.map { it.count } shouldBe listOf(0, 4, 0, 0)
    }

    @Test
    fun `given a one-day custom range, when observing, then the trend has a single bucket`() = runTest {
        stubDaos()
        val day = LocalDate.of(2026, 2, 1).toEpochDay()

        summary(InsightsPeriod.Custom(day, day)).trends.getValue(TrendMetric.NOTIFICATIONS).map { it.date } shouldBe listOf("2026-02-01")
    }

    @Test
    fun `given the 90 day preset, when observing, then the trend spans 90 days ending today`() = runTest {
        stubDaos()

        val trend = summary(InsightsPeriod.DAYS_90).trends.getValue(TrendMetric.RULE_RUNS)

        trend.size shouldBe 90
        trend.last().date shouldBe "2026-03-15"
    }

    @Test
    fun `given a custom range, when quiet rules are observed, then they still use the fixed 30 day window`() = runTest {
        stubDaos()
        val quietSince = mutableListOf<Long>()
        every { ruleDao.observeQuietRulesSince(capture(quietSince), any()) } returns flowOf(emptyList())

        summary(InsightsPeriod.Custom(LocalDate.of(2025, 1, 1).toEpochDay(), LocalDate.of(2025, 1, 5).toEpochDay()))

        quietSince shouldBe listOf(NOW - THIRTY_DAYS_MILLIS)
    }

    @Test
    fun `given a custom range, when observing the breakdown, then the query is bounded on both ends`() = runTest {
        val sinceSlot = mutableListOf<Long>()
        val untilSlot = mutableListOf<Long>()
        every { ruleExecutionDao.observeRuleActionResultsBetween(capture(sinceSlot), capture(untilSlot)) } returns flowOf(emptyList())
        val first = LocalDate.of(2026, 1, 10)
        val last = LocalDate.of(2026, 1, 12)

        repository().observeActionBreakdown(null, InsightsPeriod.Custom(first.toEpochDay(), last.toEpochDay())).first()

        val zone = ZoneId.systemDefault()
        sinceSlot.single() shouldBe first.atStartOfDay(zone).toInstant().toEpochMilli()
        untilSlot.single() shouldBe last.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
    }

    @Test
    fun `given processed notifications, when observing, then handled comes from the processed count, not executions`() = runTest {
        stubDaos(handled = 3)
        every { ruleExecutionDao.observeExecutionCountSince(any()) } returns flowOf(99)

        val result = summary()

        result.handledCount shouldBe 3
        verify(exactly = 0) { ruleExecutionDao.observeExecutionCountSince(any()) }
    }

    @Test
    fun `given mixed action outcomes, when observing, then they aggregate per type with skipped and suppressed merged`() = runTest {
        stubDaos(
            outcomes = listOf(
                results(WEBHOOK to "SUCCESS", DISMISS to "FAILED"),
                results(WEBHOOK to "FAILED"),
                results(WEBHOOK to "SKIPPED", WEBHOOK to "SUCCESS"),
                results(WEBHOOK to "SUPPRESSED"),
                """[{"actionId":"x","type":"REMOVED_TYPE","outcome":"SUCCESS"},{"actionId":"y","type":"SEND_WEBHOOK"}]""",
                "not json",
            ),
        )

        val result = summary()

        result.actionOutcomes shouldBe mapOf(
            ActionType.DISMISS_NOTIFICATION to OutcomeCounts(failed = 1),
            ActionType.SEND_WEBHOOK to OutcomeCounts(success = 2, failed = 1, skipped = 2),
        )
        // run = SUCCESS + FAILED; unknown types and results without an outcome are ignored
        result.actionsRunCount shouldBe 4
        result.actionsFailedCount shouldBe 2
    }

    @Test
    fun `given top rules and apps, when observing, then the DAOs are capped at 50 and results pass through`() = runTest {
        val rules = (1..5).map { RuleActivity("r$it", "Rule $it", 10 - it) }
        val apps = (1..5).map { AppActivity("com.app$it", "App $it", 10 - it) }
        stubDaos(topRules = rules, topApps = apps)

        val result = summary()

        result.topRules shouldBe rules
        result.topApps shouldBe apps
        verify { ruleExecutionDao.observeTopRulesBetween(any(), any(), 50) }
        verify { notificationDao.observeTopAppsBetween(any(), any(), 50) }
    }

    @Test
    fun `given each period, when observing, then quiet rules always look back 30 days`() = runTest {
        stubDaos()
        val quietSince = mutableListOf<Long>()
        every { ruleDao.observeQuietRulesSince(capture(quietSince), any()) } returns flowOf(listOf(QuietRuleRow("q", "Quiet", NOW - THIRTY_DAYS_MILLIS - 1)))

        val sevenDays = summary(InsightsPeriod.DAYS_7)
        summary(InsightsPeriod.DAYS_30)

        sevenDays.attentionItems shouldBe listOf(AttentionItem.QuietRule("q", "Quiet", 30))
        quietSince shouldBe listOf(NOW - THIRTY_DAYS_MILLIS, NOW - THIRTY_DAYS_MILLIS)
    }

    @Test
    fun `given a rule saved less than a week ago, when observing, then it is not yet considered quiet`() = runTest {
        stubDaos()
        val settledBefore = mutableListOf<Long>()
        every { ruleDao.observeQuietRulesSince(any(), capture(settledBefore)) } returns flowOf(emptyList())

        summary()

        settledBefore shouldBe listOf(NOW - SEVEN_DAYS_MILLIS)
    }

    @Test
    fun `given a rule saved 10 days ago, when observing, then its quiet span is 10 days`() = runTest {
        stubDaos(quiet = listOf(QuietRuleRow("q", "Quiet", NOW - 10 * DAY_MILLIS - 5_000L)))

        summary().attentionItems shouldBe listOf(AttentionItem.QuietRule("q", "Quiet", 10))
    }

    @Test
    fun `given a rule saved over 30 days ago, when observing, then its quiet span is capped at the window`() = runTest {
        stubDaos(quiet = listOf(QuietRuleRow("q", "Quiet", NOW - 90 * DAY_MILLIS)))

        summary().attentionItems shouldBe listOf(AttentionItem.QuietRule("q", "Quiet", 30))
    }

    @Test
    fun `given an include-mode rule on unmonitored apps, when observing, then one item lists its apps`() = runTest {
        stubDaos(
            unmonitored = listOf(
                UnmonitoredTargetRow("r1", "Bank", "com.bank", "Bank App"),
                UnmonitoredTargetRow("r1", "Bank", "com.old", "com.old"),
                UnmonitoredTargetRow("r2", "Chat", "com.chat", "Chat"),
            ),
        )

        summary().attentionItems shouldBe listOf(
            AttentionItem.UnmonitoredApp("r1", "Bank", persistentListOf("Bank App", "com.old")),
            AttentionItem.UnmonitoredApp("r2", "Chat", persistentListOf("Chat")),
        )
    }

    @Test
    fun `given a dry-run rule saved 20 days ago, when observing, then it is flagged with its dry-run span`() = runTest {
        val savedBefore = mutableListOf<Long>()
        stubDaos(dryRun = listOf(QuietRuleRow("d", "Trial", NOW - 20 * DAY_MILLIS - 5_000L)))
        every { ruleDao.observeDryRunRulesSavedBefore(capture(savedBefore)) } returns flowOf(listOf(QuietRuleRow("d", "Trial", NOW - 20 * DAY_MILLIS - 5_000L)))

        summary().attentionItems shouldBe listOf(AttentionItem.LongDryRun("d", "Trial", 20))
        savedBefore.single() shouldBe NOW - 14 * DAY_MILLIS
    }

    @Test
    fun `given a rule matching over 30 percent of 40 notifications, when observing, then it is too broad`() = runTest {
        stubDaos(captured = 40, runCounts = listOf(RuleActivity("b", "Broad", 13), RuleActivity("n", "Narrow", 12)))

        summary().attentionItems shouldBe listOf(AttentionItem.TooBroad("b", "Broad", matched = 13, total = 40, percent = 33))
    }

    @Test
    fun `given fewer than 20 notifications, when observing, then no rule is too broad`() = runTest {
        stubDaos(captured = 19, runCounts = listOf(RuleActivity("b", "Broad", 19)))

        summary().attentionItems shouldBe emptyList()
    }

    @Test
    fun `given the too-broad window, when observing, then it covers the last 30 days of notifications and runs`() = runTest {
        stubDaos()
        val sinceRuns = mutableListOf<Long>()
        every { ruleExecutionDao.observeEnabledRuleRunCountsSince(capture(sinceRuns)) } returns flowOf(emptyList())

        summary()

        sinceRuns.single() shouldBe NOW - THIRTY_DAYS_MILLIS
        verify { notificationDao.observeCountBetween(NOW - THIRTY_DAYS_MILLIS, NOW + 1) }
    }

    @Test
    fun `given a rule with 3 failed actions in 7 days, when observing, then it is flagged but 2 is not`() = runTest {
        stubDaos(
            ruleOutcomes = listOf(
                RuleOutcomesRow("f", "Flaky", results(WEBHOOK to "FAILED", WEBHOOK to "SUCCESS")),
                RuleOutcomesRow("f", "Flaky", results(WEBHOOK to "FAILED", DISMISS to "FAILED")),
                RuleOutcomesRow("o", "Ok", results(WEBHOOK to "FAILED", WEBHOOK to "FAILED")),
                RuleOutcomesRow(null, "Deleted", results(WEBHOOK to "FAILED", WEBHOOK to "FAILED", WEBHOOK to "FAILED")),
            ),
        )
        val windows = mutableListOf<Pair<Long, Long>>()
        val rows = listOf(RuleOutcomesRow("f", "Flaky", results(WEBHOOK to "FAILED", WEBHOOK to "FAILED", DISMISS to "FAILED")))
        every { ruleExecutionDao.observeRuleActionResultsBetween(any(), any()) } answers {
            windows += firstArg<Long>() to secondArg<Long>()
            flowOf(rows)
        }

        val items = summary().attentionItems

        items shouldBe listOf(AttentionItem.FailingActions("f", "Flaky", 3))
        windows shouldBe listOf((NOW - 7 * DAY_MILLIS) to (NOW + 1))
    }

    @Test
    fun `quiet rule ids leave out the muted rules`() = runTest {
        stubDaos(quiet = listOf(QuietRuleRow("q", "Quiet", NOW - 10 * DAY_MILLIS), QuietRuleRow("muted", "Muted", NOW - 10 * DAY_MILLIS)))
        userPreferences.muteWarning(MutedWarning(WarningType.QUIET_RULE.name, "muted", null), NOW)

        repository().observeQuietRuleIds().first() shouldBe Result.success(setOf("q"))
    }

    @Test
    fun `given an active mute, when observing, then the warning moves from attention to muted`() = runTest {
        stubDaos(quiet = listOf(QuietRuleRow("q", "Quiet", NOW - 10 * DAY_MILLIS)))
        userPreferences.muteWarning(MutedWarning(WarningType.QUIET_RULE.name, "q", NOW + 1), NOW)

        val result = summary()

        result.attentionItems shouldBe emptyList()
        result.mutedItems shouldBe listOf(AttentionItem.QuietRule("q", "Quiet", 10))
    }

    @Test
    fun `given a mute of another warning type on the same rule, when observing, then the warning still shows`() = runTest {
        stubDaos(quiet = listOf(QuietRuleRow("q", "Quiet", NOW - 10 * DAY_MILLIS)))
        userPreferences.muteWarning(MutedWarning(WarningType.TOO_BROAD.name, "q", null), NOW)

        summary().attentionItems shouldBe listOf(AttentionItem.QuietRule("q", "Quiet", 10))
    }

    @Test
    fun `given an expired mute, when observing, then the warning reappears`() = runTest {
        stubDaos(quiet = listOf(QuietRuleRow("q", "Quiet", NOW - 10 * DAY_MILLIS)))
        userPreferences.muteWarning(MutedWarning(WarningType.QUIET_RULE.name, "q", NOW), NOW - 1)

        val result = summary()

        result.attentionItems shouldBe listOf(AttentionItem.QuietRule("q", "Quiet", 10))
        result.mutedItems shouldBe emptyList()
    }

    @Test
    fun `given a forever mute, when observing, then the warning stays muted`() = runTest {
        stubDaos(quiet = listOf(QuietRuleRow("q", "Quiet", NOW - 10 * DAY_MILLIS)))
        userPreferences.muteWarning(MutedWarning(WarningType.QUIET_RULE.name, "q", null), NOW)

        summary().mutedItems.size shouldBe 1
    }

    @Test
    fun `given a mute for a rule that no longer warns, when observing, then nothing is muted or shown`() = runTest {
        stubDaos()
        userPreferences.muteWarning(MutedWarning(WarningType.QUIET_RULE.name, "gone", null), NOW)

        val result = summary()

        result.attentionItems shouldBe emptyList()
        result.mutedItems shouldBe emptyList()
    }

    @Test
    fun `when muting for 30 days, then the mute ends 30 days from now`() = runTest {
        repository().muteWarning(WarningType.TOO_BROAD, "r", MuteDuration.THIRTY_DAYS)

        userPreferences.current().mutedWarnings shouldBe listOf(MutedWarning("TOO_BROAD", "r", NOW + THIRTY_DAYS_MILLIS))
    }

    @Test
    fun `when muting always then unmuting, then the mute is stored without end and removed`() = runTest {
        val repository = repository()
        repository.muteWarning(WarningType.TOO_BROAD, "r", MuteDuration.FOREVER)
        userPreferences.current().mutedWarnings shouldBe listOf(MutedWarning("TOO_BROAD", "r", null))

        repository.unmuteWarning(WarningType.TOO_BROAD, "r")

        userPreferences.current().mutedWarnings shouldBe emptyList()
    }

    @Test
    fun `given an expired mute stored earlier, when muting another warning, then the expired one is pruned`() = runTest {
        userPreferences.muteWarning(MutedWarning("QUIET_RULE", "old", NOW - 1), NOW - 10)

        repository().muteWarning(WarningType.TOO_BROAD, "r", MuteDuration.FOREVER)

        userPreferences.current().mutedWarnings.map { it.ruleId } shouldBe listOf("r")
    }

    @Test
    fun `given numeric field totals, when observing, then they pass through unchanged`() = runTest {
        val totals = listOf(FieldTotal("r1", "ICA", "f1", "Amount", RuleField.FieldType.CURRENCY, 2340.0, 12))
        stubDaos(totals = totals)

        summary().fieldTotals shouldBe totals
    }

    @Test
    fun `given unresolved deliveries, when observing, then pending retries come from the per-webhook counts`() = runTest {
        stubDaos()
        webhookRepository.setWebhooks(
            listOf(
                Webhook(id = "w1", name = "Hook 1", url = "https://a.example", lastDeliveryStatus = WebhookDeliveryStatus.UNREACHABLE, lastDeliveryAt = 99L),
                Webhook(id = "w2", name = "Hook 2", url = "https://b.example", lastDeliveryStatus = WebhookDeliveryStatus.DELIVERED, lastDeliveryAt = 50L),
            ),
        )
        pendingCounts.value = listOf(WebhookPendingCount("w1", 2))

        val webhooks = summary().webhooks

        webhooks.map { it.webhookId to it.pendingRetries } shouldBe listOf("w1" to 2, "w2" to 0)
        webhooks.first().lastStatus shouldBe WebhookDeliveryStatus.UNREACHABLE
        webhooks.first().lastDeliveryAt shouldBe 99L
    }

    @Test
    fun `given the delivery queue changes, when observing, then pending retries refresh live`() = runTest {
        stubDaos()
        webhookRepository.setWebhooks(listOf(Webhook(id = "w1", name = "Hook 1", url = "https://a.example")))
        val emissions = mutableListOf<Int>()
        val job = launch(UnconfinedTestDispatcher(testScheduler)) {
            repository().observeSummary(InsightsPeriod.DAYS_7).collect { emissions += it.getOrThrow().webhooks.single().pendingRetries }
        }

        pendingCounts.value = listOf(WebhookPendingCount("w1", 3))
        job.cancel()

        emissions.first() shouldBe 0
        emissions.last() shouldBe 3
    }

    @Test
    fun `given a failing DAO flow, when observing, then a mapped Failure result is emitted`() = runTest {
        stubDaos(dailyFlow = flow { throw IllegalStateException("db exploded") })

        val result = repository().observeSummary(InsightsPeriod.DAYS_7).first()

        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<Failure.ApplicationException>()
    }

    @Test
    fun `given outcomes across rules, when observing the breakdown, then rows group per type and rule with failures first`() = runTest {
        stubDaos(
            ruleOutcomes = listOf(
                RuleOutcomesRow("r1", "Alpha", results(WEBHOOK to "SUCCESS", DISMISS to "FAILED")),
                RuleOutcomesRow("r1", "Alpha", results(WEBHOOK to "SUPPRESSED")),
                RuleOutcomesRow("r2", "Beta", results(WEBHOOK to "FAILED")),
                RuleOutcomesRow(null, "Deleted", results(WEBHOOK to "SUCCESS")),
            ),
        )

        val rows = repository().observeActionBreakdown(null, InsightsPeriod.DAYS_7).first().getOrThrow()

        rows shouldBe listOf(
            ActionBreakdownRow(ActionType.DISMISS_NOTIFICATION, "r1", "Alpha", OutcomeCounts(failed = 1)),
            ActionBreakdownRow(ActionType.SEND_WEBHOOK, "r2", "Beta", OutcomeCounts(failed = 1)),
            ActionBreakdownRow(ActionType.SEND_WEBHOOK, "r1", "Alpha", OutcomeCounts(success = 1, skipped = 1)),
            ActionBreakdownRow(ActionType.SEND_WEBHOOK, null, "Deleted", OutcomeCounts(success = 1)),
        )
    }

    @Test
    fun `given a type filter, when observing the breakdown, then only that type is kept and the window starts at the period start`() = runTest {
        stubDaos(
            ruleOutcomes = listOf(RuleOutcomesRow("r1", "Alpha", results(WEBHOOK to "SUCCESS", DISMISS to "FAILED"))),
        )
        val sinceSlot = mutableListOf<Long>()
        every { ruleExecutionDao.observeRuleActionResultsBetween(capture(sinceSlot), any()) } returns flowOf(listOf(RuleOutcomesRow("r1", "Alpha", results(WEBHOOK to "SUCCESS", DISMISS to "FAILED"))))

        val rows = repository().observeActionBreakdown(ActionType.SEND_WEBHOOK, InsightsPeriod.DAYS_7).first().getOrThrow()

        rows shouldBe listOf(ActionBreakdownRow(ActionType.SEND_WEBHOOK, "r1", "Alpha", OutcomeCounts(success = 1)))
        sinceSlot.single() shouldBe LocalDate.of(2026, 3, 9).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    @Test
    fun `given a failing DAO flow, when observing the breakdown, then a mapped Failure result is emitted`() = runTest {
        stubDaos()
        every { ruleExecutionDao.observeRuleActionResultsBetween(any(), any()) } returns flow { throw IllegalStateException("db exploded") }

        val result = repository().observeActionBreakdown(null, InsightsPeriod.DAYS_7).first()

        result.isFailure shouldBe true
        result.exceptionOrNull().shouldBeInstanceOf<Failure.ApplicationException>()
    }

    /** `action_results` JSON for (action type, outcome name) pairs; ids are irrelevant to aggregation. */
    private fun results(vararg pairs: Pair<ActionType, String>): String = pairs.withIndex().joinToString(",", "[", "]") { (i, pair) ->
        """{"actionId":"a$i","type":"${pair.first.name}","outcome":"${pair.second}"}"""
    }

    private companion object {
        val WEBHOOK = ActionType.SEND_WEBHOOK
        val DISMISS = ActionType.DISMISS_NOTIFICATION
        val NOW: Long = ZonedDateTime.of(2026, 3, 15, 12, 0, 0, 0, ZoneId.systemDefault()).toInstant().toEpochMilli()
        const val THIRTY_DAYS_MILLIS = 30L * 24 * 60 * 60 * 1000
        const val DAY_MILLIS = 24L * 60 * 60 * 1000
        const val SEVEN_DAYS_MILLIS = 7L * 24 * 60 * 60 * 1000
    }
}
