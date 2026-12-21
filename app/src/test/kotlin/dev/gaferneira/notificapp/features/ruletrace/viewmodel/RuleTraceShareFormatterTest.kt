package dev.gaferneira.notificapp.features.ruletrace.viewmodel

import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ActionLineUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ConditionNodeUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ExtractedFieldUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.LoadStatus
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.SeenValue
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.SourceNotification
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.TraceStepUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.UiState
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.Verdict
import dev.gaferneira.notificapp.features.ruletrace.domain.ActionsBasis
import dev.gaferneira.notificapp.features.ruletrace.domain.StepOutcome
import dev.gaferneira.notificapp.features.ruletrace.domain.TraceStepKind
import dev.gaferneira.notificapp.testutil.createTestCondition
import io.kotest.matchers.string.shouldContain
import io.kotest.matchers.string.shouldNotContain
import org.junit.jupiter.api.Test

class RuleTraceShareFormatterTest {

    private val condition = createTestCondition(id = "c1", condition = MatchingCondition.TITLE, value = "Payment")
    private val texts = mapOf("c1" to "Title contains 'Payment'")

    private fun state(
        verdict: Verdict,
        steps: List<TraceStepUi>,
        redacted: Boolean = false,
        changed: Boolean = false,
    ) = UiState(
        loadStatus = LoadStatus.LOADED,
        ruleName = "Bank payments",
        verdict = verdict,
        contentRedacted = redacted,
        ruleChangedSinceNotification = changed,
        steps = steps,
        source = SourceNotification("com.bank", "Bank", title = "SECRET TITLE", timestamp = 0L),
    )

    private val conditionNodes = listOf(
        ConditionNodeUi.Group(null, ConditionCombinator.ALL, 0, StepOutcome.FAILED),
        ConditionNodeUi.Leaf(condition, SeenValue.Text(MatchingCondition.TITLE, "SECRET SEEN TEXT"), 1, StepOutcome.FAILED),
        ConditionNodeUi.Leaf(condition.copy(id = "c2"), null, 1, StepOutcome.NOT_EVALUATED),
    )

    private fun failingConditionsState() = state(
        verdict = Verdict.ConditionsFailed(condition, noneMatched = false),
        steps = listOf(
            TraceStepUi.Captured("Bank", appMonitored = true, monitoringPaused = false),
            TraceStepUi.RuleState(isActive = true, dryRun = false),
            TraceStepUi.AppScope(RuleSummary.AppScope.Only(listOf(AppInfo("com.bank", "Bank"))), "Bank", included = true),
            TraceStepUi.Extraction(null, contentRedacted = false, outcome = StepOutcome.NOT_EVALUATED, blockedBy = null),
            TraceStepUi.Conditions(conditionNodes, StepOutcome.FAILED, blockedBy = null),
            TraceStepUi.Actions(ActionsBasis.NOT_MATCHED, emptyList(), StepOutcome.NOT_EVALUATED, blockedBy = null),
        ),
    )

    @Test
    fun `given a failing condition when formatted then it states the verdict and the failed condition`() {
        val text = RuleTraceShareFormatter.format(failingConditionsState(), texts)

        text shouldContain "Rule: Bank payments"
        text shouldContain "Result: Stopped at Conditions: Title contains 'Payment' didn't match"
        text shouldContain "5. [FAILED] Conditions: did not match"
        text shouldContain "- [FAILED] Title contains 'Payment'"
        text shouldContain "- [NOT CHECKED] condition"
        text shouldContain "App scope: only Bank, Bank is included"
    }

    @Test
    fun `given notification content when formatted then no title or seen value is shared`() {
        val text = RuleTraceShareFormatter.format(failingConditionsState(), texts)

        text shouldNotContain "SECRET TITLE"
        text shouldNotContain "SECRET SEEN TEXT"
    }

    @Test
    fun `given extracted values when formatted then names and outcomes are shared but not the values`() {
        val extraction = TraceStepUi.Extraction(
            fields = listOf(
                ExtractedFieldUi("f1", "Amount", value = "SECRET 12.50", failure = null, failureMessage = null),
                ExtractedFieldUi("f2", "Merchant", value = null, failure = UiText.DynamicString("localized"), failureMessage = "Start anchor \"from\" not found"),
            ),
            contentRedacted = false,
            outcome = StepOutcome.WARNING,
            blockedBy = null,
        )

        val text = RuleTraceShareFormatter.format(state(Verdict.Ran, listOf(extraction)), texts)

        text shouldContain "1. [WARNING] Extraction: 1 of 2 fields extracted"
        text shouldContain "- Amount: extracted"
        text shouldContain "- Merchant: failed (Start anchor \"from\" not found)"
        text shouldNotContain "SECRET 12.50"
    }

    @Test
    fun `given a rule that is off when formatted then later steps say they would not run`() {
        val steps = listOf(
            TraceStepUi.RuleState(isActive = false, dryRun = false),
            TraceStepUi.Actions(
                ActionsBasis.PLANNED,
                listOf(ActionLineUi(ActionType.DISMISS_NOTIFICATION, null, null)),
                StepOutcome.NOT_EVALUATED,
                blockedBy = TraceStepKind.RULE_STATE,
            ),
        )

        val text = RuleTraceShareFormatter.format(state(Verdict.RuleOff, steps), texts)

        text shouldContain "Result: The rule is off"
        text shouldContain "1. [FAILED] Rule state: off"
        text shouldContain "2. [NOT CHECKED] Actions: would run (wouldn't run: the rule is off)"
        text shouldContain "- DISMISS_NOTIFICATION: pending"
    }

    @Test
    fun `given recorded actions when formatted then each outcome is listed`() {
        val steps = listOf(
            TraceStepUi.Actions(
                ActionsBasis.RECORDED,
                listOf(ActionLineUi(ActionType.SAVE_DATA, ActionOutcome.SUCCESS, null), ActionLineUi(ActionType.CREATE_ALARM, ActionOutcome.FAILED, "no permission")),
                StepOutcome.FAILED,
                blockedBy = null,
            ),
        )

        val text = RuleTraceShareFormatter.format(state(Verdict.ActionFailed, steps), texts)

        text shouldContain "- SAVE_DATA: SUCCESS"
        text shouldContain "- CREATE_ALARM: FAILED (no permission)"
    }

    @Test
    fun `given localized quick actions wording when formatted then it is shared with the outcome`() {
        val action = ActionLineUi(ActionType.QUICK_ACTIONS, null, null)
        val steps = listOf(TraceStepUi.Actions(ActionsBasis.PLANNED, listOf(action), StepOutcome.PASSED, blockedBy = null))
        val actionText = mapOf(action to "Mostrar acciones rápidas: Añadir al calendario, Copiar código")

        val text = RuleTraceShareFormatter.format(state(Verdict.Ran, steps), texts, actionText)

        text shouldContain "- Mostrar acciones rápidas: Añadir al calendario, Copiar código: pending"
    }

    @Test
    fun `given recorded quick actions when formatted without UI wording then it uses a readable label`() {
        val action = ActionLineUi(ActionType.QUICK_ACTIONS, ActionOutcome.SUCCESS, null)
        val steps = listOf(TraceStepUi.Actions(ActionsBasis.RECORDED, listOf(action), StepOutcome.PASSED, blockedBy = null))

        RuleTraceShareFormatter.format(state(Verdict.Ran, steps), texts) shouldContain "- Quick actions: SUCCESS"
    }

    @Test
    fun `given notes on the trace when formatted then redaction and rule edits are called out`() {
        val text = RuleTraceShareFormatter.format(state(Verdict.Inconclusive, emptyList(), redacted = true, changed = true), texts)

        text shouldContain "Result: Can't tell"
        text shouldContain "text was removed by a rule"
        text shouldContain "rule was edited after the notification arrived"
    }
}
