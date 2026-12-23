package dev.gaferneira.notificapp.features.activitylog.viewmodel

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActivityLogEntry
import dev.gaferneira.notificapp.domain.model.ActivityLogFilter
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.ListItem
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.RuleOption
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEffect
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.UiEvent
import dev.gaferneira.notificapp.features.activitylog.contract.ActivityLogContract.VisitArgs
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.fakes.FakeActivityLogRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ActivityLogViewModelTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val log = FakeActivityLogRepository()
    private val mute = RuleAction.createMute(id = "mute", mode = MuteMode.ONLY_REPEATS, windowMinutes = 10)
    private val rules = FakeRuleRepository(listOf(createTestRule(id = "r1", name = "Chats", actions = listOf(mute))))

    @BeforeEach
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterEach
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(args: VisitArgs = VisitArgs(), savedState: SavedStateHandle = SavedStateHandle()) = ActivityLogViewModel(args, savedState, log, rules)

    private fun entry(ruleId: String? = "r1", notificationId: String? = "n1", createdAt: Long = 0L) = ActivityLogEntry(
        executionId = "e",
        ruleId = ruleId,
        ruleName = "Chats",
        notificationId = notificationId,
        packageName = "com.chat",
        appName = "Chat",
        createdAt = createdAt,
        wasDryRun = false,
        actions = emptyList(),
    )

    @Test
    fun `starts with every live run`() {
        val state = viewModel().uiState.value

        state.filter shouldBe ActivityLogFilter()
        state.isFiltered shouldBe false
    }

    @Test
    fun `the route seeds the rule and test-mode filters`() = runTest(dispatcher) {
        val viewModel = viewModel(VisitArgs(ruleId = "r1", includeDryRun = true))

        viewModel.items.first()

        log.requestedFilters shouldBe listOf(ActivityLogFilter(ruleId = "r1", includeDryRun = true))
    }

    @Test
    fun `each filter change asks for a new list and clearing resets them all`() = runTest(dispatcher) {
        val viewModel = viewModel(VisitArgs(ruleId = "r1"))
        viewModel.items.test {
            awaitItem()
            viewModel.onEvent(UiEvent.OnResultChange(ActionOutcome.FAILED))
            awaitItem()
            viewModel.onEvent(UiEvent.OnAppToggle("com.chat"))
            awaitItem()
            viewModel.onEvent(UiEvent.OnDryRunChange(true))
            awaitItem()

            log.requestedFilters.last() shouldBe ActivityLogFilter("r1", setOf("com.chat"), ActionOutcome.FAILED, true)
            viewModel.uiState.value.activeFilterCount shouldBe 4

            viewModel.onEvent(UiEvent.OnClearFilters)
            awaitItem()

            log.requestedFilters.last() shouldBe ActivityLogFilter()
        }
    }

    @Test
    fun `toggling an app twice removes it and a null rule shows every rule`() {
        val viewModel = viewModel(VisitArgs(ruleId = "r1"))

        viewModel.onEvent(UiEvent.OnAppToggle("com.chat"))
        viewModel.onEvent(UiEvent.OnAppToggle("com.chat"))
        viewModel.onEvent(UiEvent.OnRuleChange(null))

        viewModel.uiState.value.filter shouldBe ActivityLogFilter()
    }

    @Test
    fun `edited filters survive process death instead of the route arguments`() {
        val savedState = SavedStateHandle()
        viewModel(VisitArgs(ruleId = "r1"), savedState).onEvent(UiEvent.OnRuleChange(null))

        viewModel(VisitArgs(ruleId = "r1"), savedState).uiState.value.filter shouldBe ActivityLogFilter()
    }

    @Test
    fun `offers the current rules and the mute window of an existing rule and action`() {
        val state = viewModel().uiState.value

        state.rules shouldBe listOf(RuleOption("r1", "Chats"))
        state.muteWindow(entry(), "mute") shouldBe 10
        state.muteWindow(entry(), "removed").shouldBeNull()
        state.muteWindow(entry(ruleId = null), "mute").shouldBeNull()
        state.muteWindow(entry(ruleId = "gone"), "mute").shouldBeNull()
    }

    @Test
    fun `knows whether anything was ever recorded`() {
        log.hasExecutions.value = false

        viewModel().uiState.value.hasExecutions shouldBe false
    }

    @Test
    fun `tapping a run opens its rule check`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnRunClick(entry()))

            awaitItem() shouldBe UiEffect.NavigateToRuleTrace("r1", "n1")
        }
    }

    @Test
    fun `a run whose rule or notification is gone opens nothing`() = runTest(dispatcher) {
        val viewModel = viewModel()
        viewModel.effect.test {
            viewModel.onEvent(UiEvent.OnRunClick(entry(ruleId = null)))
            viewModel.onEvent(UiEvent.OnRunClick(entry(notificationId = null)))

            expectNoEvents()
        }
    }

    @Test
    fun `a day header opens the list and each new day`() {
        val day = 86_400_000L
        val first = ListItem.Run(entry(createdAt = day + 2))
        val sameDay = ListItem.Run(entry(createdAt = day + 1))
        val older = ListItem.Run(entry(createdAt = 1))

        dayHeaderBetween(null, first, ZoneOffset.UTC) shouldBe ListItem.DayHeader(1)
        dayHeaderBetween(first, sameDay, ZoneOffset.UTC).shouldBeNull()
        dayHeaderBetween(sameDay, older, ZoneOffset.UTC) shouldBe ListItem.DayHeader(0)
        dayHeaderBetween(older, null, ZoneOffset.UTC).shouldBeNull()
    }
}
