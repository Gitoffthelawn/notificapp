package dev.gaferneira.notificapp.features.insights.viewmodel

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ActionBreakdownRow
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AttentionItem
import dev.gaferneira.notificapp.domain.model.InsightsPeriod
import dev.gaferneira.notificapp.domain.model.MuteDuration
import dev.gaferneira.notificapp.domain.model.OutcomeCounts
import dev.gaferneira.notificapp.domain.model.TrendMetric
import dev.gaferneira.notificapp.domain.model.WarningType
import dev.gaferneira.notificapp.domain.model.WebhookDeliveryStatus
import dev.gaferneira.notificapp.domain.model.WebhookHealth
import dev.gaferneira.notificapp.domain.model.preferences.NotificationStatusFilter
import dev.gaferneira.notificapp.features.insights.contract.ActionBreakdownUiState
import dev.gaferneira.notificapp.features.insights.contract.InsightsBreakdownTab
import dev.gaferneira.notificapp.features.insights.contract.InsightsEffect
import dev.gaferneira.notificapp.features.insights.contract.InsightsEvent
import dev.gaferneira.notificapp.testutil.fakes.FakeInsightsRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeInsightsRepository.Companion.WINDOW_START
import dev.gaferneira.notificapp.testutil.fakes.FakeInsightsRepository.Companion.emptySummary
import io.kotest.matchers.collections.shouldContainExactly
import io.kotest.matchers.shouldBe
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class InsightsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var repository: FakeInsightsRepository

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        repository = FakeInsightsRepository(populated(captured = 10))
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun populated(captured: Int) = emptySummary(hasAnyRules = true).copy(capturedCount = captured)

    private fun createViewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) = InsightsViewModel(repository, savedStateHandle)

    @Test
    fun `initial load observes DAYS_7 and exposes the summary`() = runTest(testDispatcher) {
        // Given / When
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Then
        repository.requestedPeriods shouldBe listOf(InsightsPeriod.DAYS_7)
        val state = viewModel.uiState.value
        state.period shouldBe InsightsPeriod.DAYS_7
        state.isLoading shouldBe false
        state.error shouldBe null
        state.summary?.capturedCount shouldBe 10
    }

    @Test
    fun `period change requests DAYS_30 and shows its data`() = runTest(testDispatcher) {
        // Given
        repository.setSummary(populated(captured = 99), InsightsPeriod.DAYS_30)
        val viewModel = createViewModel()
        advanceUntilIdle()

        // When
        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_30))
        advanceUntilIdle()

        // Then
        repository.requestedPeriods shouldBe listOf(InsightsPeriod.DAYS_7, InsightsPeriod.DAYS_30)
        viewModel.uiState.value.period shouldBe InsightsPeriod.DAYS_30
        viewModel.uiState.value.summary?.capturedCount shouldBe 99
    }

    @Test
    fun `period change to 90 days requests that preset`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_90))
        advanceUntilIdle()

        repository.requestedPeriods shouldBe listOf(InsightsPeriod.DAYS_7, InsightsPeriod.DAYS_90)
        viewModel.uiState.value.period shouldBe InsightsPeriod.DAYS_90
    }

    @Test
    fun `selecting a custom range requests it and exposes it as the period`() = runTest(testDispatcher) {
        val custom = InsightsPeriod.Custom(startEpochDay = 20_000L, endEpochDay = 20_009L)
        repository.setSummary(populated(captured = 42), custom)
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onEvent(InsightsEvent.OnPeriodChange(custom))
        advanceUntilIdle()

        repository.requestedPeriods shouldBe listOf(InsightsPeriod.DAYS_7, custom)
        viewModel.uiState.value.period shouldBe custom
        viewModel.uiState.value.summary?.capturedCount shouldBe 42
    }

    @Test
    fun `a custom range longer than a year keeps its end and is shortened`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.Custom(startEpochDay = 10_000L, endEpochDay = 20_000L)))
        advanceUntilIdle()

        val period = viewModel.uiState.value.period as InsightsPeriod.Custom
        period.endEpochDay shouldBe 20_000L
        period.dayCount shouldBe MAX_CUSTOM_DAYS
    }

    @Test
    fun `a selected custom range survives recreation through the saved state`() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        val custom = InsightsPeriod.Custom(startEpochDay = 20_000L, endEpochDay = 20_009L)
        createViewModel(handle).onEvent(InsightsEvent.OnPeriodChange(custom))
        advanceUntilIdle()

        val restored = createViewModel(handle)
        advanceUntilIdle()

        restored.uiState.value.period shouldBe custom
        repository.requestedPeriods.last() shouldBe custom
    }

    @Test
    fun `a selected preset survives recreation and replaces a previous custom range`() = runTest(testDispatcher) {
        val handle = SavedStateHandle()
        val first = createViewModel(handle)
        first.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.Custom(20_000L, 20_009L)))
        first.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_90))
        advanceUntilIdle()

        createViewModel(handle).uiState.value.period shouldBe InsightsPeriod.DAYS_90
    }

    @Test
    fun `selecting the current period does not reload`() = runTest(testDispatcher) {
        // Given
        val viewModel = createViewModel()
        advanceUntilIdle()

        // When
        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_7))
        advanceUntilIdle()

        // Then
        repository.requestedPeriods shouldBe listOf(InsightsPeriod.DAYS_7)
    }

    @Test
    fun `failure sets the error state and stops loading`() = runTest(testDispatcher) {
        // Given
        repository.setFailure(IllegalStateException("db down"))

        // When
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Then
        val state = viewModel.uiState.value
        state.isLoading shouldBe false
        state.summary shouldBe null
        state.error shouldBe UiText.StringResource(R.string.insights_error_message)
    }

    @Test
    fun `retry re-collects and recovers from a failure`() = runTest(testDispatcher) {
        // Given
        repository.setFailure(IllegalStateException("db down"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.setSummary(populated(captured = 7))

        // When
        viewModel.onEvent(InsightsEvent.OnRetry)
        advanceUntilIdle()

        // Then
        repository.requestedPeriods.size shouldBe 2
        val state = viewModel.uiState.value
        state.error shouldBe null
        state.isLoading shouldBe false
        state.summary?.capturedCount shouldBe 7
    }

    @Test
    fun `retry keeps the error while it reloads and clears it on success`() = runTest(testDispatcher) {
        // Given
        repository.setFailure(IllegalStateException("db down"))
        val viewModel = createViewModel()
        advanceUntilIdle()
        repository.setSummary(populated(captured = 7))

        // When
        viewModel.onEvent(InsightsEvent.OnRetry)

        // Then the card stays up (error kept, loading shown) until the result arrives
        viewModel.uiState.value.error shouldBe UiText.StringResource(R.string.insights_error_message)
        viewModel.uiState.value.isLoading shouldBe true
        advanceUntilIdle()
        viewModel.uiState.value.error shouldBe null
        viewModel.uiState.value.isLoading shouldBe false
    }

    @Test
    fun `live updates from the repository replace the summary`() = runTest(testDispatcher) {
        // Given
        val viewModel = createViewModel()
        advanceUntilIdle()

        // When
        repository.setSummary(populated(captured = 11))
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.summary?.capturedCount shouldBe 11
    }

    @Test
    fun `the handled count is exposed from the summary`() = runTest(testDispatcher) {
        // Given
        repository.setSummary(populated(captured = 10).copy(handledCount = 4))

        // When
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.summary?.handledCount shouldBe 4
    }

    @Test
    fun `only handled notifications are not the global empty state`() = runTest(testDispatcher) {
        // Given
        repository.setSummary(emptySummary(hasAnyRules = false).copy(handledCount = 2))

        // When
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.isGlobalEmpty shouldBe false
    }

    @Test
    fun `window-bound tiles navigate with the window start of the shown summary`() = runTest(testDispatcher) {
        // Given a 30-day summary with its own window start
        val thirtyDayStart = WINDOW_START - 23L * 24 * 60 * 60 * 1000
        repository.setSummary(populated(captured = 1).copy(windowStart = thirtyDayStart), InsightsPeriod.DAYS_30)
        val viewModel = createViewModel()
        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_30))
        advanceUntilIdle()

        viewModel.effect.test {
            // When
            viewModel.onEvent(InsightsEvent.OnHandledClick)
            advanceUntilIdle()

            // Then
            awaitItem() shouldBe InsightsEffect.NavigateToInbox(NotificationStatusFilter.PROCESSED, since = thirtyDayStart)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `click events emit the matching navigation effects`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        val expectations = listOf(
            InsightsEvent.OnActivityLogClick to InsightsEffect.NavigateToActivityLog,
            InsightsEvent.OnCapturedClick to InsightsEffect.NavigateToInbox(NotificationStatusFilter.ALL, since = WINDOW_START),
            InsightsEvent.OnHandledClick to InsightsEffect.NavigateToInbox(NotificationStatusFilter.PROCESSED, since = WINDOW_START),
            InsightsEvent.OnValuesExtractedClick to InsightsEffect.NavigateToDataBrowser(since = WINDOW_START),
            InsightsEvent.OnFieldTotalClick("rule-1") to InsightsEffect.NavigateToDataBrowser("rule-1", since = WINDOW_START),
            InsightsEvent.OnTopAppClick("com.bank") to InsightsEffect.NavigateToInbox(NotificationStatusFilter.ALL, since = WINDOW_START, app = "com.bank"),
            InsightsEvent.OnRuleClick("rule-2") to InsightsEffect.NavigateToRuleDetails("rule-2"),
            InsightsEvent.OnWebhooksClick to InsightsEffect.NavigateToWebhooks,
        )

        viewModel.effect.test {
            expectations.forEach { (event, effect) ->
                // When
                viewModel.onEvent(event)
                advanceUntilIdle()

                // Then
                awaitItem() shouldBe effect
            }
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `no rules and no data is the global empty state`() = runTest(testDispatcher) {
        // Given
        repository.setSummary(emptySummary(hasAnyRules = false))

        // When
        val viewModel = createViewModel()
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.isGlobalEmpty shouldBe true
    }

    @Test
    fun `existing rules or any data is not the global empty state`() = runTest(testDispatcher) {
        // Given a rule exists but nothing happened yet
        repository.setSummary(emptySummary(hasAnyRules = true))
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.uiState.value.isGlobalEmpty shouldBe false

        // When data exists without rules (e.g. rules deleted after capturing)
        repository.setSummary(emptySummary(hasAnyRules = false).copy(capturedCount = 3))
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.isGlobalEmpty shouldBe false
    }

    @Test
    fun `summary and its period are kept while a period switch is loading`() = runTest(testDispatcher) {
        // Given a loaded DAYS_7 dashboard
        val viewModel = createViewModel()
        advanceUntilIdle()

        // When the user switches period and the new data has not arrived yet
        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_30))

        // Then the toggle moves but the old snapshot keeps its own period
        val state = viewModel.uiState.value
        state.period shouldBe InsightsPeriod.DAYS_30
        state.isLoading shouldBe true
        state.summary?.period shouldBe InsightsPeriod.DAYS_7
        state.summary?.capturedCount shouldBe 10

        // And once it arrives the snapshot follows the new period
        advanceUntilIdle()
        viewModel.uiState.value.summary?.period shouldBe InsightsPeriod.DAYS_30
        viewModel.uiState.value.isLoading shouldBe false
    }

    @Test
    fun `failure after a successful load keeps the summary and emits the snackbar effect`() = runTest(testDispatcher) {
        // Given a loaded dashboard
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.effect.test {
            // When a later emission fails
            repository.setFailure(IllegalStateException("db down"))
            advanceUntilIdle()

            // Then the dashboard stays and the error goes out as a one-off effect
            awaitItem() shouldBe InsightsEffect.ShowError(UiText.StringResource(R.string.insights_error_message))
            cancelAndIgnoreRemainingEvents()
        }
        val state = viewModel.uiState.value
        state.summary?.capturedCount shouldBe 10
        state.error shouldBe null
        state.isLoading shouldBe false
    }

    @Test
    fun `chart metric defaults to notifications and switches without reloading`() = runTest(testDispatcher) {
        // Given
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.uiState.value.chartMetric shouldBe TrendMetric.NOTIFICATIONS

        // When
        viewModel.onEvent(InsightsEvent.OnChartMetricChange(TrendMetric.ACTIONS_FAILED))
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.chartMetric shouldBe TrendMetric.ACTIONS_FAILED
        repository.requestedPeriods shouldBe listOf(InsightsPeriod.DAYS_7)
    }

    @Test
    fun `clicking an action loads its breakdown into the sheet state`() = runTest(testDispatcher) {
        // Given
        val rows = listOf(ActionBreakdownRow(ActionType.SEND_WEBHOOK, "r1", "Alpha", OutcomeCounts(success = 2, failed = 1)))
        repository.setBreakdown(rows)
        val viewModel = createViewModel()
        advanceUntilIdle()

        // When
        viewModel.onEvent(InsightsEvent.OnActionClick(ActionType.SEND_WEBHOOK))
        advanceUntilIdle()

        // Then
        repository.requestedBreakdowns shouldBe listOf(ActionType.SEND_WEBHOOK to InsightsPeriod.DAYS_7)
        val sheet = viewModel.uiState.value.actionBreakdown
        sheet?.type shouldBe ActionType.SEND_WEBHOOK
        sheet?.isLoading shouldBe false
        sheet?.rows shouldBe rows
    }

    @Test
    fun `the sheet is loading until the breakdown arrives`() = runTest(testDispatcher) {
        // Given
        val viewModel = createViewModel()
        advanceUntilIdle()

        // When
        viewModel.onEvent(InsightsEvent.OnActionClick(ActionType.SAVE_DATA))

        // Then
        viewModel.uiState.value.actionBreakdown shouldBe ActionBreakdownUiState(type = ActionType.SAVE_DATA, isLoading = true)
    }

    @Test
    fun `the Actions run tile opens the breakdown for every type`() = runTest(testDispatcher) {
        // Given
        val viewModel = createViewModel()
        advanceUntilIdle()

        // When
        viewModel.onEvent(InsightsEvent.OnActionsRunTileClick)
        advanceUntilIdle()

        // Then
        repository.requestedBreakdowns shouldBe listOf(null to InsightsPeriod.DAYS_7)
        viewModel.uiState.value.actionBreakdown?.type shouldBe null
        viewModel.uiState.value.actionBreakdown?.isLoading shouldBe false
    }

    @Test
    fun `dismissing the sheet closes it and stops collecting`() = runTest(testDispatcher) {
        // Given an open sheet
        val viewModel = createViewModel()
        viewModel.onEvent(InsightsEvent.OnActionsRunTileClick)
        advanceUntilIdle()
        repository.activeBreakdownCollectors shouldBe 1

        // When
        viewModel.onEvent(InsightsEvent.OnActionBreakdownDismiss)
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.actionBreakdown shouldBe null
        repository.activeBreakdownCollectors shouldBe 0
    }

    @Test
    fun `tapping a rule in the sheet closes it and opens the rule`() = runTest(testDispatcher) {
        // Given an open sheet
        val viewModel = createViewModel()
        viewModel.onEvent(InsightsEvent.OnActionsRunTileClick)
        advanceUntilIdle()

        viewModel.effect.test {
            // When
            viewModel.onEvent(InsightsEvent.OnActionBreakdownRuleClick("rule-7"))
            advanceUntilIdle()

            // Then
            awaitItem() shouldBe InsightsEffect.NavigateToRuleDetails("rule-7")
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.uiState.value.actionBreakdown shouldBe null
        repository.activeBreakdownCollectors shouldBe 0
    }

    @Test
    fun `changing the period while the sheet is open closes it`() = runTest(testDispatcher) {
        // Given an open sheet
        val viewModel = createViewModel()
        viewModel.onEvent(InsightsEvent.OnActionsRunTileClick)
        advanceUntilIdle()

        // When
        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_30))
        advanceUntilIdle()

        // Then
        viewModel.uiState.value.actionBreakdown shouldBe null
        repository.activeBreakdownCollectors shouldBe 0
    }

    @Test
    fun `a breakdown failure closes the sheet and reports the error`() = runTest(testDispatcher) {
        // Given
        repository.setBreakdownFailure(IllegalStateException("db down"))
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.effect.test {
            // When
            viewModel.onEvent(InsightsEvent.OnActionsRunTileClick)
            advanceUntilIdle()

            // Then
            awaitItem() shouldBe InsightsEffect.ShowError(UiText.StringResource(R.string.insights_error_message))
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.uiState.value.actionBreakdown shouldBe null
    }

    private fun webhook(status: WebhookDeliveryStatus, retries: Int = 0, id: String = "w") = WebhookHealth(id, "Hook $id", status, lastDeliveryAt = 1L, pendingRetries = retries)

    private fun loadedWith(summary: dev.gaferneira.notificapp.domain.model.InsightsSummary): InsightsViewModel {
        repository.setSummary(summary)
        return createViewModel().also { testDispatcher.scheduler.advanceUntilIdle() }
    }

    @Test
    fun `breakdown tab defaults to rules and switches on select`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.uiState.value.selectedBreakdownTab shouldBe InsightsBreakdownTab.RULES

        viewModel.onEvent(InsightsEvent.OnBreakdownTabSelect(InsightsBreakdownTab.APPS))

        viewModel.uiState.value.selectedBreakdownTab shouldBe InsightsBreakdownTab.APPS
    }

    @Test
    fun `see all opens the full list sheet for rules, apps and actions`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        listOf(InsightsBreakdownTab.RULES, InsightsBreakdownTab.APPS, InsightsBreakdownTab.ACTIONS).forEach { tab ->
            viewModel.onEvent(InsightsEvent.OnBreakdownTabSelect(tab))
            viewModel.onEvent(InsightsEvent.OnSeeAllClick)

            viewModel.uiState.value.fullListSheet shouldBe tab
            viewModel.onEvent(InsightsEvent.OnFullListSheetDismiss)
        }
    }

    @Test
    fun `see all on the values tab opens the data browser and no sheet`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnBreakdownTabSelect(InsightsBreakdownTab.VALUES))

        viewModel.effect.test {
            viewModel.onEvent(InsightsEvent.OnSeeAllClick)
            advanceUntilIdle()

            awaitItem() shouldBe InsightsEffect.NavigateToDataBrowser()
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.uiState.value.fullListSheet shouldBe null
    }

    @Test
    fun `dismissing the full list sheet closes it`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnSeeAllClick)

        viewModel.onEvent(InsightsEvent.OnFullListSheetDismiss)

        viewModel.uiState.value.fullListSheet shouldBe null
    }

    @Test
    fun `tapping a rule row in the full list closes the sheet and opens the rule`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnSeeAllClick)

        viewModel.effect.test {
            viewModel.onEvent(InsightsEvent.OnRuleClick("r1"))
            advanceUntilIdle()

            awaitItem() shouldBe InsightsEffect.NavigateToRuleDetails("r1")
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.uiState.value.fullListSheet shouldBe null
    }

    @Test
    fun `tapping an app row in the full list closes the sheet and opens the inbox`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnBreakdownTabSelect(InsightsBreakdownTab.APPS))
        viewModel.onEvent(InsightsEvent.OnSeeAllClick)

        viewModel.onEvent(InsightsEvent.OnTopAppClick("com.bank"))
        advanceUntilIdle()

        viewModel.uiState.value.fullListSheet shouldBe null
    }

    @Test
    fun `tapping an action row in the full list closes the list and opens its breakdown`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnBreakdownTabSelect(InsightsBreakdownTab.ACTIONS))
        viewModel.onEvent(InsightsEvent.OnSeeAllClick)

        viewModel.onEvent(InsightsEvent.OnActionClick(ActionType.DISMISS_NOTIFICATION))
        advanceUntilIdle()

        viewModel.uiState.value.fullListSheet shouldBe null
        viewModel.uiState.value.actionBreakdown?.type shouldBe ActionType.DISMISS_NOTIFICATION
    }

    @Test
    fun `changing the period closes the full list sheet`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnSeeAllClick)

        viewModel.onEvent(InsightsEvent.OnPeriodChange(InsightsPeriod.DAYS_30))

        viewModel.uiState.value.fullListSheet shouldBe null
    }

    @Test
    fun `no summary or a healthy summary has no attention issues`() = runTest(testDispatcher) {
        val healthy = populated(captured = 1).copy(
            webhooks = persistentListOf(webhook(WebhookDeliveryStatus.DELIVERED)),
            actionOutcomes = persistentMapOf(ActionType.DISMISS_NOTIFICATION to OutcomeCounts(success = 3, skipped = 1)),
        )
        val viewModel = loadedWith(healthy)

        viewModel.uiState.value.attention.hasIssues shouldBe false
        viewModel.uiState.value.attention.failingWebhooks shouldBe persistentListOf()
        InsightsViewModel(FakeInsightsRepository(), SavedStateHandle()).uiState.value.attention.hasIssues shouldBe false
    }

    @Test
    fun `a webhook delivered with no retries is not failing`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(webhooks = persistentListOf(webhook(WebhookDeliveryStatus.DELIVERED))))

        viewModel.uiState.value.attention.failingWebhooks shouldBe persistentListOf()
    }

    @Test
    fun `config error, unreachable and pending retries make a webhook failing`() = runTest(testDispatcher) {
        val failing = listOf(
            webhook(WebhookDeliveryStatus.CONFIG_ERROR, id = "a"),
            webhook(WebhookDeliveryStatus.UNREACHABLE, id = "b"),
            webhook(WebhookDeliveryStatus.DELIVERED, retries = 2, id = "c"),
        )
        val ok = webhook(WebhookDeliveryStatus.DELIVERED, id = "d")
        val viewModel = loadedWith(populated(1).copy(webhooks = persistentListOf(failing[0], failing[1], failing[2], ok)))

        val attention = viewModel.uiState.value.attention
        attention.failingWebhooks.shouldContainExactly(failing)
        attention.hasIssues shouldBe true
    }

    @Test
    fun `quiet rules are an attention issue`() = runTest(testDispatcher) {
        val quiet = AttentionItem.QuietRule("r1", "Quiet", 12)
        val viewModel = loadedWith(populated(1).copy(attentionItems = persistentListOf(quiet)))

        viewModel.uiState.value.attention.items.shouldContainExactly(quiet)
        viewModel.uiState.value.attention.hasIssues shouldBe true
    }

    private val quietItem = AttentionItem.QuietRule("r1", "Quiet", 12)

    @Test
    fun `mute event asks the repository to mute that warning`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(attentionItems = persistentListOf(quietItem)))

        viewModel.onEvent(InsightsEvent.OnMuteWarning(WarningType.QUIET_RULE, "r1", MuteDuration.THIRTY_DAYS))
        advanceUntilIdle()

        repository.mutes shouldBe listOf(Triple(WarningType.QUIET_RULE, "r1", MuteDuration.THIRTY_DAYS))
    }

    @Test
    fun `mute failure surfaces a transient error`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(attentionItems = persistentListOf(quietItem)))
        repository.muteFailure = IllegalStateException("disk full")

        viewModel.effect.test {
            viewModel.onEvent(InsightsEvent.OnMuteWarning(WarningType.QUIET_RULE, "r1", MuteDuration.FOREVER))
            advanceUntilIdle()
            awaitItem() shouldBe InsightsEffect.ShowError(UiText.StringResource(R.string.insights_mute_error))
        }
    }

    @Test
    fun `unmute event asks the repository to unmute that warning`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(mutedItems = persistentListOf(quietItem)))

        viewModel.onEvent(InsightsEvent.OnUnmuteWarning(WarningType.QUIET_RULE, "r1"))
        advanceUntilIdle()

        repository.unmutes shouldBe listOf(WarningType.QUIET_RULE to "r1")
    }

    @Test
    fun `only muted warnings hide the attention row`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(mutedItems = persistentListOf(quietItem)))

        val attention = viewModel.uiState.value.attention
        attention.hasIssues shouldBe false
        attention.isVisible shouldBe false
        attention.mutedItems.shouldContainExactly(quietItem)
    }

    @Test
    fun `an issue plus muted warnings keeps the row visible`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(attentionItems = persistentListOf(quietItem), mutedItems = persistentListOf(quietItem)))

        viewModel.uiState.value.attention.isVisible shouldBe true
    }

    @Test
    fun `attention sheet stays open when a warning is muted or unmuted while issues remain`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(attentionItems = persistentListOf(quietItem)))
        viewModel.onEvent(InsightsEvent.OnAttentionClick)

        repository.setSummary(populated(1).copy(attentionItems = persistentListOf(quietItem), mutedItems = persistentListOf(quietItem)))
        advanceUntilIdle()

        viewModel.uiState.value.isAttentionSheetOpen shouldBe true
    }

    @Test
    fun `attention sheet closes when muting leaves no active issue`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(attentionItems = persistentListOf(quietItem)))
        viewModel.onEvent(InsightsEvent.OnAttentionClick)

        repository.setSummary(populated(1).copy(mutedItems = persistentListOf(quietItem)))
        advanceUntilIdle()

        viewModel.uiState.value.isAttentionSheetOpen shouldBe false
    }

    @Test
    fun `tapping a rule warning row navigates to the rule and closes sheets`() = runTest(testDispatcher) {
        val viewModel = loadedWith(populated(1).copy(attentionItems = persistentListOf(quietItem)))
        viewModel.onEvent(InsightsEvent.OnAttentionClick)

        viewModel.effect.test {
            viewModel.onEvent(InsightsEvent.OnRuleClick("r1"))
            awaitItem() shouldBe InsightsEffect.NavigateToRuleDetails("r1")
        }
        viewModel.uiState.value.isAttentionSheetOpen shouldBe false
    }

    @Test
    fun `failed actions are summed across action types`() = runTest(testDispatcher) {
        val outcomes = persistentMapOf(
            ActionType.DISMISS_NOTIFICATION to OutcomeCounts(success = 5, failed = 2),
            ActionType.SNOOZE_NOTIFICATION to OutcomeCounts(failed = 3),
        )
        val viewModel = loadedWith(populated(1).copy(actionOutcomes = outcomes))

        viewModel.uiState.value.attention.failedActions shouldBe 5
        viewModel.uiState.value.attention.hasIssues shouldBe true
    }

    @Test
    fun `attention sheet opens and closes`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()

        viewModel.onEvent(InsightsEvent.OnAttentionClick)
        viewModel.uiState.value.isAttentionSheetOpen shouldBe true

        viewModel.onEvent(InsightsEvent.OnAttentionSheetDismiss)
        viewModel.uiState.value.isAttentionSheetOpen shouldBe false
    }

    @Test
    fun `attention webhook row closes the sheet and opens the webhooks`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnAttentionClick)

        viewModel.effect.test {
            viewModel.onEvent(InsightsEvent.OnWebhooksClick)
            advanceUntilIdle()

            awaitItem() shouldBe InsightsEffect.NavigateToWebhooks
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.uiState.value.isAttentionSheetOpen shouldBe false
    }

    @Test
    fun `attention quiet rule row closes the sheet and opens the rule`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnAttentionClick)

        viewModel.effect.test {
            viewModel.onEvent(InsightsEvent.OnRuleClick("quiet-1"))
            advanceUntilIdle()

            awaitItem() shouldBe InsightsEffect.NavigateToRuleDetails("quiet-1")
            cancelAndIgnoreRemainingEvents()
        }
        viewModel.uiState.value.isAttentionSheetOpen shouldBe false
    }

    @Test
    fun `attention failed actions row closes the sheet and opens the breakdown for every type`() = runTest(testDispatcher) {
        val viewModel = createViewModel()
        advanceUntilIdle()
        viewModel.onEvent(InsightsEvent.OnAttentionClick)

        viewModel.onEvent(InsightsEvent.OnActionsRunTileClick)
        advanceUntilIdle()

        viewModel.uiState.value.isAttentionSheetOpen shouldBe false
        viewModel.uiState.value.actionBreakdown?.type shouldBe null
        repository.requestedBreakdowns shouldBe listOf(null to InsightsPeriod.DAYS_7)
    }

    @Test
    fun `loading state is the initial state before the first emission`() {
        val viewModel = createViewModel()

        viewModel.uiState.value.isLoading shouldBe true
        viewModel.uiState.value.summary shouldBe null
    }
}
