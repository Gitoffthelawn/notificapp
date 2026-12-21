package dev.gaferneira.notificapp.features.ruletrace.domain

import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionResult
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleExecution
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.SelectedApp
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.testutil.createTestAction
import dev.gaferneira.notificapp.testutil.createTestCondition
import dev.gaferneira.notificapp.testutil.createTestField
import dev.gaferneira.notificapp.testutil.createTestNotification
import dev.gaferneira.notificapp.testutil.createTestRule
import dev.gaferneira.notificapp.testutil.createTestTimeRangeCondition
import dev.gaferneira.notificapp.testutil.fakes.FakeNotificationRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleExecutionRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeRuleRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeSelectedAppRepository
import dev.gaferneira.notificapp.testutil.fakes.FakeUserPreferencesRepository
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Test
import java.time.LocalTime

@OptIn(ExperimentalCoroutinesApi::class)
class TraceRuleUseCaseTest {

    private val dispatcher = UnconfinedTestDispatcher()
    private val notifications = FakeNotificationRepository()
    private val rules = FakeRuleRepository()
    private val executions = FakeRuleExecutionRepository()
    private val selectedApps = FakeSelectedAppRepository(listOf(SelectedApp("com.bank", "Bank")))
    private val preferences = FakeUserPreferencesRepository()

    private fun useCase(
        ruleRepository: RuleRepository = rules,
    ) = TraceRuleUseCase(ruleRepository, notifications, executions, selectedApps, preferences, RuleEngine(), dispatcher)

    private fun notification(
        title: String? = "Payment received",
        content: String? = "You got EUR 12",
        rawContent: String = "$title\n$content",
        timestamp: Long = 1_000L,
    ) = createTestNotification(id = "n1", packageName = "com.bank", appName = "Bank", title = title, content = content, rawContent = rawContent, timestamp = timestamp)

    private fun titleContains(text: String) = createTestCondition(id = "c-$text", condition = MatchingCondition.TITLE, operator = MatchingOperator.CONTAINS, value = text)

    @Suppress("LongParameterList") // test builder: one defaulted knob per scenario
    private fun rule(
        conditions: List<dev.gaferneira.notificapp.domain.model.RuleCondition> = listOf(titleContains("Payment")),
        actions: List<dev.gaferneira.notificapp.domain.model.RuleAction> = listOf(createTestAction(id = "a1", type = ActionType.DISMISS_NOTIFICATION)),
        isActive: Boolean = true,
        isDryRun: Boolean = false,
        apps: List<AppInfo>? = null,
        isIncludeMode: Boolean = true,
        updatedAt: Long = 0L,
    ): Rule = createTestRule(id = "r1", conditions = conditions, actions = actions, isActive = isActive, isDryRun = isDryRun, targetApps = apps, isIncludeMode = isIncludeMode, updatedAt = updatedAt)

    private suspend fun trace(rule: Rule, notification: Notification = notification()): RuleTraceReport {
        rules.setRules(listOf(rule))
        notifications.setNotifications(listOf(notification))
        return useCase()("r1", "n1").getOrThrow()
    }

    private inline fun <reified T : TraceStep> RuleTraceReport.step(): T = steps.filterIsInstance<T>().single()

    @Test
    fun `a healthy rule passes every step in order and has no failure`() = runTest {
        val report = trace(rule())

        report.steps.map { it.kind } shouldBe TraceStepKind.entries
        report.steps.filterNot { it is TraceStep.Extraction }.map { it.outcome }.all { it == StepOutcome.PASSED } shouldBe true
        report.matched shouldBe true
        report.firstFailure.shouldBeNull()
    }

    @Test
    fun `captured reports whether the app is monitored and whether monitoring is paused`() = runTest {
        preferences.setMonitoringPaused(true)
        selectedApps.setApps(listOf(SelectedApp("com.bank", "Bank", isEnabled = false)))

        val captured = trace(rule()).step<TraceStep.Captured>()

        captured.outcome shouldBe StepOutcome.PASSED
        captured.appMonitored shouldBe false
        captured.monitoringPaused shouldBe true
    }

    @Test
    fun `an app that was never selected is reported as not monitored`() = runTest {
        selectedApps.setApps(emptyList())

        trace(rule()).step<TraceStep.Captured>().appMonitored shouldBe false
    }

    @Test
    fun `an inactive rule fails the rule state step and is the first failure`() = runTest {
        val report = trace(rule(isActive = false))

        report.step<TraceStep.RuleState>().outcome shouldBe StepOutcome.FAILED
        report.firstFailure.shouldBeInstanceOf<TraceStep.RuleState>()
    }

    @Test
    fun `a dry run rule passes the rule state step with the dry run flag and records only`() = runTest {
        val report = trace(rule(isDryRun = true))

        report.step<TraceStep.RuleState>().let {
            it.outcome shouldBe StepOutcome.PASSED
            it.dryRun shouldBe true
        }
        report.step<TraceStep.Actions>().let {
            it.basis shouldBe ActionsBasis.RECORD_ONLY
            it.actions shouldBe emptyList()
            it.outcome shouldBe StepOutcome.PASSED
        }
    }

    @Test
    fun `an excluded app fails the scope step`() = runTest {
        val report = trace(rule(apps = listOf(AppInfo("com.other", "Other"))))

        report.step<TraceStep.AppScope>().outcome shouldBe StepOutcome.FAILED
        report.firstFailure.shouldBeInstanceOf<TraceStep.AppScope>()
    }

    @Test
    fun `an exclude mode scope listing the app fails and one not listing it passes`() = runTest {
        trace(rule(apps = listOf(AppInfo("com.bank", "Bank")), isIncludeMode = false)).step<TraceStep.AppScope>().included shouldBe false
        trace(rule(apps = listOf(AppInfo("com.other", "Other")), isIncludeMode = false)).step<TraceStep.AppScope>().included shouldBe true
    }

    @Test
    fun `steps after a failing gate are still computed and name the gate that blocks them`() = runTest {
        val report = trace(rule(isActive = false, apps = listOf(AppInfo("com.other", "Other"))))

        // the first failing gate in step order wins
        report.step<TraceStep.Conditions>().let {
            it.outcome shouldBe StepOutcome.PASSED
            it.blockedBy shouldBe TraceStepKind.RULE_STATE
        }
        report.step<TraceStep.Extraction>().blockedBy shouldBe TraceStepKind.RULE_STATE
        report.step<TraceStep.Actions>().let {
            it.outcome shouldBe StepOutcome.NOT_EVALUATED
            it.basis shouldBe ActionsBasis.PLANNED
            it.actions.map { a -> a.actionId } shouldBe listOf("a1")
            it.blockedBy shouldBe TraceStepKind.RULE_STATE
        }
        report.step<TraceStep.RuleState>().blockedBy.shouldBeNull()
        report.step<TraceStep.AppScope>().blockedBy.shouldBeNull()
    }

    @Test
    fun `an excluded scope alone blocks later steps by app scope`() = runTest {
        val report = trace(rule(apps = listOf(AppInfo("com.other", "Other"))))

        report.step<TraceStep.Conditions>().blockedBy shouldBe TraceStepKind.APP_SCOPE
    }

    @Test
    fun `an ungated rule has no blocked steps`() = runTest {
        trace(rule()).steps.map { it.blockedBy }.all { it == null } shouldBe true
    }

    @Test
    fun `failing conditions are the first failure and actions are not evaluated`() = runTest {
        val report = trace(rule(conditions = listOf(titleContains("Refund"))))

        report.matched shouldBe false
        report.step<TraceStep.Conditions>().outcome shouldBe StepOutcome.FAILED
        report.step<TraceStep.Extraction>().let {
            it.fields.shouldBeNull()
            it.outcome shouldBe StepOutcome.NOT_EVALUATED
        }
        report.step<TraceStep.Actions>().let {
            it.basis shouldBe ActionsBasis.NOT_MATCHED
            it.outcome shouldBe StepOutcome.NOT_EVALUATED
        }
        report.firstFailure.shouldBeInstanceOf<TraceStep.Conditions>()
    }

    @Test
    fun `a rule without conditions passes the conditions step`() = runTest {
        trace(rule(conditions = emptyList())).step<TraceStep.Conditions>().outcome shouldBe StepOutcome.PASSED
    }

    private fun amountField(currency: String = "EUR") = createTestField(
        id = "f1",
        name = "Amount",
        method = RuleField.ExtractionMethod.RegexPattern("$currency (\\d+)"),
    )

    @Test
    fun `extraction passes when every field is extracted`() = runTest {
        val save = createTestAction(id = "save", type = ActionType.SAVE_DATA, fields = listOf(amountField()))

        val step = trace(rule(actions = listOf(save))).step<TraceStep.Extraction>()

        step.outcome shouldBe StepOutcome.PASSED
        step.fields?.size shouldBe 1
    }

    @Test
    fun `a field that cannot be extracted is a warning, never the first failure, because the rule still runs`() = runTest {
        val save = createTestAction(id = "save", type = ActionType.SAVE_DATA, fields = listOf(amountField(currency = "USD")))

        val report = trace(rule(actions = listOf(save)))

        report.step<TraceStep.Extraction>().outcome shouldBe StepOutcome.WARNING
        report.firstFailure shouldBe null
        report.matched shouldBe true
    }

    @Test
    fun `extraction with no fields to extract is informational`() = runTest {
        trace(rule()).step<TraceStep.Extraction>().outcome shouldBe StepOutcome.INFO
    }

    @Test
    fun `a recorded execution shows each action's recorded outcome`() = runTest {
        executions.setExecutions(
            "n1",
            listOf(
                RuleExecution(
                    id = "e1",
                    notificationId = "n1",
                    ruleId = "r1",
                    ruleName = "r",
                    actionResults = listOf(
                        ActionResult("a1", ActionType.DISMISS_NOTIFICATION, ActionOutcome.SUCCESS),
                        ActionResult("a2", ActionType.SNOOZE_NOTIFICATION, ActionOutcome.SUPPRESSED, "superseded_by_dismiss"),
                    ),
                ),
                RuleExecution(id = "other", notificationId = "n1", ruleId = "r2", ruleName = "x"),
            ),
        )

        val step = trace(rule()).step<TraceStep.Actions>()

        step.basis shouldBe ActionsBasis.RECORDED
        step.outcome shouldBe StepOutcome.PASSED
        step.actions.map { it.outcome } shouldBe listOf(ActionOutcome.SUCCESS, ActionOutcome.SUPPRESSED)
        step.actions[1].reason shouldBe "superseded_by_dismiss"
    }

    @Test
    fun `a recorded failed action fails the actions step even if the rule is off now`() = runTest {
        executions.setExecutions(
            "n1",
            listOf(
                RuleExecution(
                    id = "e1",
                    notificationId = "n1",
                    ruleId = "r1",
                    ruleName = "r",
                    actionResults = listOf(ActionResult("a1", ActionType.DISMISS_NOTIFICATION, ActionOutcome.FAILED)),
                ),
            ),
        )

        val step = trace(rule(isActive = false)).step<TraceStep.Actions>()

        step.outcome shouldBe StepOutcome.FAILED
        step.blockedBy.shouldBeNull()
    }

    @Test
    fun `a recorded dry run execution is record only`() = runTest {
        executions.setExecutions("n1", listOf(RuleExecution(id = "e1", notificationId = "n1", ruleId = "r1", ruleName = "r", wasDryRun = true)))

        trace(rule()).step<TraceStep.Actions>().basis shouldBe ActionsBasis.RECORD_ONLY
    }

    @Test
    fun `without a recorded execution only the enabled actions are planned`() = runTest {
        val actions = listOf(
            createTestAction(id = "on", type = ActionType.DISMISS_NOTIFICATION),
            createTestAction(id = "off", type = ActionType.SNOOZE_NOTIFICATION, isEnabled = false),
        )

        val step = trace(rule(actions = actions)).step<TraceStep.Actions>()

        step.basis shouldBe ActionsBasis.PLANNED
        step.actions.map { it.actionId } shouldBe listOf("on")
        step.actions.single().outcome.shouldBeNull()
    }

    @Test
    fun `planned quick actions carry configured buttons in order`() = runTest {
        val buttons = listOf(QuickActionButton(QuickActionKind.SHARE), QuickActionButton(QuickActionKind.COPY, label = "Copy tracking code"))
        val action = RuleAction.createQuickActions("quick-actions", buttons)

        val step = trace(rule(actions = listOf(action))).step<TraceStep.Actions>()

        step.actions.single().quickActionButtons shouldBe buttons
    }

    @Test
    fun `a matching rule with no enabled actions is informational`() = runTest {
        trace(rule(actions = emptyList())).step<TraceStep.Actions>().outcome shouldBe StepOutcome.INFO
    }

    @Test
    fun `time conditions are evaluated at the notification's arrival time with its offset, not now`() = runTest {
        // 1970-01-01T22:00Z with a +2h offset is 00:00 local; the rule wants 23:30-00:30.
        val night = createTestTimeRangeCondition(id = "night", start = LocalTime.of(23, 30), end = LocalTime.of(0, 30))
        val posted = 22L * 3_600_000
        val arrived = createTestNotification(id = "n1", packageName = "com.bank", timestamp = posted, utcOffsetMinutes = 120)

        trace(rule(conditions = listOf(night)), arrived).step<TraceStep.Conditions>().outcome shouldBe StepOutcome.PASSED

        val elsewhere = arrived.copy(utcOffsetMinutes = -300) // 17:00 local
        trace(rule(conditions = listOf(night)), elsewhere).step<TraceStep.Conditions>().outcome shouldBe StepOutcome.FAILED
    }

    @Test
    fun `a rule edited after the notification arrived is flagged`() = runTest {
        trace(rule(updatedAt = 5_000L), notification(timestamp = 1_000L)).ruleChangedSinceNotification shouldBe true
        trace(rule(updatedAt = 500L), notification(timestamp = 1_000L)).ruleChangedSinceNotification shouldBe false
    }

    @Test
    fun `redacted content marks text conditions unavailable instead of failed`() = runTest {
        val redacted = notification(title = null, content = null, rawContent = "")

        val report = trace(rule(), redacted)

        report.contentRedacted shouldBe true
        report.step<TraceStep.Conditions>().let {
            it.outcome shouldBe StepOutcome.INFO
            it.unavailableConditionIds shouldBe setOf("c-Payment")
        }
        report.firstFailure.shouldBeNull()
    }

    @Test
    fun `redaction does not hide a failure on a condition that can still be judged`() = runTest {
        val redacted = notification(title = null, content = null, rawContent = "")
        val packageIs = createTestCondition(id = "pkg", condition = MatchingCondition.PACKAGE_NAME, operator = MatchingOperator.EQUALS, value = "com.other")

        val report = trace(rule(conditions = listOf(packageIs, titleContains("Payment"))), redacted)

        report.step<TraceStep.Conditions>().let {
            it.outcome shouldBe StepOutcome.FAILED
            it.unavailableConditionIds shouldBe emptySet()
        }
    }

    @Test
    fun `a notification that is not redacted has no unavailable conditions`() = runTest {
        trace(rule()).let {
            it.contentRedacted shouldBe false
            it.step<TraceStep.Conditions>().unavailableConditionIds shouldBe emptySet()
        }
    }

    @Test
    fun `a missing notification is a not found failure`() = runTest {
        rules.setRules(listOf(rule()))

        val failure = useCase()("r1", "missing").exceptionOrNull()

        failure.shouldBeInstanceOf<RuleTraceFailure.NotificationNotFound>()
    }

    @Test
    fun `a missing rule is a not found failure`() = runTest {
        notifications.setNotifications(listOf(notification()))

        val failure = useCase()("missing", "n1").exceptionOrNull()

        failure.shouldBeInstanceOf<RuleTraceFailure.RuleNotFound>()
    }

    @Test
    fun `a repository failure is mapped to a Failure and never thrown`() = runTest {
        notifications.setNotifications(listOf(notification()))
        val broken = mockk<RuleRepository>()
        coEvery { broken.getRule(any()) } returns Result.failure(IllegalStateException("db"))

        val failure = useCase(broken)("r1", "n1").exceptionOrNull()

        failure.shouldBeInstanceOf<Failure.ApplicationException>()
    }

    @Test
    fun `unexpected exceptions become a failure result`() = runTest {
        notifications.setNotifications(listOf(notification()))
        val broken = mockk<RuleRepository>()
        coEvery { broken.getRule(any()) } throws RuntimeException("boom")

        useCase(broken)("r1", "n1").exceptionOrNull().shouldBeInstanceOf<Failure.UnknownException>()
    }
    private fun ruleWith(
        id: String,
        isActive: Boolean = true,
        apps: List<AppInfo>? = null,
        isIncludeMode: Boolean = true,
        title: String = "Payment",
    ): Rule = createTestRule(
        id = id,
        name = "Rule $id",
        conditions = listOf(titleContains(title)),
        actions = listOf(createTestAction(id = "a-$id", type = ActionType.DISMISS_NOTIFICATION)),
        isActive = isActive,
        targetApps = apps,
        isIncludeMode = isIncludeMode,
    )

    @Test
    fun `traceNotRun traces every covering rule without an execution, in one pass`() = runTest {
        val other = AppInfo("com.other", "Other")
        val bank = AppInfo("com.bank", "Bank")
        rules.setRules(
            listOf(
                ruleWith("ran"),
                ruleWith("off", isActive = false),
                ruleWith("miss", title = "Invoice"),
                ruleWith("only-bank", apps = listOf(bank)),
                ruleWith("only-other", apps = listOf(other), title = "Invoice"),
                ruleWith("except-bank", apps = listOf(bank), isIncludeMode = false),
                ruleWith("except-other", apps = listOf(other), isIncludeMode = false),
            ),
        )
        notifications.setNotifications(listOf(notification()))
        executions.setExecutions("n1", listOf(RuleExecution(id = "e1", notificationId = "n1", ruleId = "ran", ruleName = "Rule ran")))

        val traced = useCase().traceNotRun("n1").getOrThrow()

        traced.map { it.rule.id } shouldBe listOf("except-bank", "except-other", "miss", "off", "only-bank")
        traced.associate { it.rule.id to it.report.firstFailure?.kind } shouldBe mapOf(
            "except-bank" to TraceStepKind.APP_SCOPE,
            "except-other" to null,
            "miss" to TraceStepKind.CONDITIONS,
            "off" to TraceStepKind.RULE_STATE,
            "only-bank" to null,
        )
        traced.all { it.report.notificationId == "n1" } shouldBe true
    }

    @Test
    fun `traceNotRun flags rules scoped to other apps only when their conditions match, listing them first`() = runTest {
        val other = AppInfo("com.other", "Other")
        rules.setRules(
            listOf(
                ruleWith("a-miss", title = "Invoice"),
                ruleWith("z-wrong-app", apps = listOf(other)),
                ruleWith("wrong-app-off", apps = listOf(other), isActive = false),
                ruleWith("hidden", apps = listOf(other), title = "Invoice"),
                ruleWith("except-other-hit", apps = listOf(other), isIncludeMode = false),
            ),
        )
        notifications.setNotifications(listOf(notification()))

        val traced = useCase().traceNotRun("n1").getOrThrow()

        traced.map { it.rule.id } shouldBe listOf("wrong-app-off", "z-wrong-app", "a-miss", "except-other-hit")
        traced.associate { it.rule.id to it.isWrongApp } shouldBe mapOf(
            "wrong-app-off" to true,
            "z-wrong-app" to true,
            "a-miss" to false,
            "except-other-hit" to false,
        )
        traced.first { it.rule.id == "z-wrong-app" }.report.firstFailure?.kind shouldBe TraceStepKind.APP_SCOPE
    }

    @Test
    fun `traceNotRun reports the same step results as tracing the rule on its own`() = runTest {
        val miss = ruleWith("miss", title = "Invoice")
        rules.setRules(listOf(miss))
        notifications.setNotifications(listOf(notification()))

        val batch = useCase().traceNotRun("n1").getOrThrow().single().report
        val single = useCase()("miss", "n1").getOrThrow()

        batch shouldBe single
    }

    @Test
    fun `traceNotRun loads the notification and the executions once however many rules there are`() = runTest {
        val countingNotifications = mockk<NotificationRepository>()
        coEvery { countingNotifications.getNotification("n1") } returns Result.success(notification())
        rules.setRules((1..4).map { ruleWith("r$it") })
        val countingExecutions = mockk<RuleExecutionRepository>()
        every { countingExecutions.observeExecutionsForNotification("n1") } returns flowOf(emptyList())
        val useCase = TraceRuleUseCase(rules, countingNotifications, countingExecutions, selectedApps, preferences, RuleEngine(), dispatcher)

        useCase.traceNotRun("n1").getOrThrow().size shouldBe 4

        coVerify(exactly = 1) { countingNotifications.getNotification("n1") }
        verify(exactly = 1) { countingExecutions.observeExecutionsForNotification("n1") }
    }

    @Test
    fun `traceNotRun with no covering rules is an empty success`() = runTest {
        notifications.setNotifications(listOf(notification()))

        useCase().traceNotRun("n1").getOrThrow() shouldBe emptyList()
    }

    @Test
    fun `traceNotRun fails with not found for a missing notification and maps repository failures`() = runTest {
        useCase().traceNotRun("missing").exceptionOrNull().shouldBeInstanceOf<RuleTraceFailure.NotificationNotFound>()

        notifications.setNotifications(listOf(notification()))
        val broken = mockk<RuleRepository>()
        coEvery { broken.getAllRules() } returns Result.failure(IllegalStateException("db"))
        useCase(broken).traceNotRun("n1").exceptionOrNull().shouldBeInstanceOf<Failure.ApplicationException>()

        coEvery { broken.getAllRules() } throws RuntimeException("boom")
        useCase(broken).traceNotRun("n1").exceptionOrNull().shouldBeInstanceOf<Failure.UnknownException>()
    }
}
