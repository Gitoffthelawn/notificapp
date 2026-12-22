package dev.gaferneira.notificapp.features.ruletrace.viewmodel

import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ActionLineUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ConditionNodeUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.TraceStepUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.UiState
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.Verdict
import dev.gaferneira.notificapp.features.ruletrace.domain.ActionsBasis
import dev.gaferneira.notificapp.features.ruletrace.domain.StepOutcome
import dev.gaferneira.notificapp.features.ruletrace.domain.TraceStepKind
import java.time.Instant

/**
 * Plain-text version of a rule trace for bug reports. Pure: no resources, no Android.
 *
 * The report structure is English. Condition wording and action descriptions can use the
 * localized text that the UI supplies.
 * Notification content is deliberately left out: no title, no body, no "saw" values and no extracted
 * values, only the structure, the outcomes and the rule's own configuration.
 */
object RuleTraceShareFormatter {

    fun format(
        state: UiState,
        conditionText: Map<String, String>,
        actionText: Map<ActionLineUi, String> = emptyMap(),
    ): String = buildString {
        appendLine("Notificapp rule check")
        state.ruleName?.let { appendLine("Rule: $it") }
        state.source?.let { appendLine("Notification: ${it.appName} (${it.packageName}), posted ${Instant.ofEpochMilli(it.timestamp)}") }
        state.verdict?.let { appendLine("Result: ${verdictText(it, conditionText)}") }
        if (state.contentRedacted) appendLine("Note: the notification's text was removed by a rule, so content checks could not be replayed.")
        if (state.ruleChangedSinceNotification) appendLine("Note: the rule was edited after the notification arrived; this replays the current rule.")
        appendLine()
        state.steps.forEachIndexed { index, step ->
            appendLine("${index + 1}. [${tag(step.outcome)}] ${stepText(step)}${blockedText(step.blockedBy)}")
            detailLines(step, conditionText, actionText).forEach { appendLine("   $it") }
        }
    }.trimEnd()

    private fun verdictText(verdict: Verdict, conditionText: Map<String, String>): String = when (verdict) {
        Verdict.Ran -> "The rule matched and ran"
        Verdict.DryRun -> "Matched, dry run only records"
        Verdict.RuleOff -> "The rule is off"
        Verdict.AppExcluded -> "The app is excluded by the rule's scope"
        is Verdict.ConditionsFailed -> when {
            verdict.noneMatched -> "Stopped at Conditions: none of the conditions matched"
            verdict.condition != null -> "Stopped at Conditions: ${conditionText[verdict.condition.id] ?: "a condition"} didn't match"
            else -> "Stopped at Conditions: they didn't match"
        }
        Verdict.ActionFailed -> "The rule matched, but an action failed"
        Verdict.Inconclusive -> "Can't tell: the notification's text was removed"
    }

    private fun tag(outcome: StepOutcome): String = when (outcome) {
        StepOutcome.PASSED -> "OK"
        StepOutcome.FAILED -> "FAILED"
        StepOutcome.NOT_EVALUATED -> "NOT CHECKED"
        StepOutcome.INFO -> "INFO"
        StepOutcome.WARNING -> "WARNING"
    }

    private fun blockedText(gate: TraceStepKind?): String = when (gate) {
        null -> ""
        TraceStepKind.RULE_STATE -> " (wouldn't run: the rule is off)"
        TraceStepKind.APP_SCOPE -> " (wouldn't run: the app is excluded)"
        else -> ""
    }

    @Suppress("CyclomaticComplexMethod") // flat exhaustive when over the step/seen variants: one branch per case
    private fun stepText(step: TraceStepUi): String = when (step) {
        is TraceStepUi.Captured -> buildString {
            append("Captured from ${step.appName}")
            if (step.appMonitored == false) append(", app is not monitored now")
            if (step.monitoringPaused) append(", monitoring is paused")
        }
        is TraceStepUi.RuleState -> when {
            !step.isActive -> "Rule state: off"
            step.dryRun -> "Rule state: on, dry run (matches are only recorded)"
            else -> "Rule state: on"
        }
        is TraceStepUi.AppScope -> "App scope: ${scopeText(step.scope)}, ${step.appName} is ${if (step.included) "included" else "excluded"}"
        is TraceStepUi.Extraction -> "Extraction: " + when {
            step.fields == null -> "not run"
            step.fields.isEmpty() -> "no data fields"
            else -> "${step.fields.count { it.failure == null }} of ${step.fields.size} fields extracted"
        }
        is TraceStepUi.Conditions -> "Conditions: " + when (step.outcome) {
            StepOutcome.PASSED -> if (step.hasConditions) "matched" else "none set, matches every notification"
            StepOutcome.FAILED -> "did not match"
            StepOutcome.INFO -> "can't tell, text removed"
            else -> "not checked"
        }
        is TraceStepUi.Actions -> "Actions: " + when (step.basis) {
            ActionsBasis.RECORDED -> "recorded outcomes"
            ActionsBasis.PLANNED -> "would run"
            ActionsBasis.RECORD_ONLY -> "record only (dry run)"
            ActionsBasis.NOT_MATCHED -> "not relevant, conditions did not match"
        }
    }

    private fun scopeText(scope: RuleSummary.AppScope): String = when (scope) {
        RuleSummary.AppScope.AllApps -> "all apps"
        is RuleSummary.AppScope.Only -> "only " + scope.apps.joinToString { it.name }
        is RuleSummary.AppScope.Except -> "all except " + scope.apps.joinToString { it.name }
    }

    private fun detailLines(
        step: TraceStepUi,
        conditionText: Map<String, String>,
        actionText: Map<ActionLineUi, String>,
    ): List<String> = when (step) {
        is TraceStepUi.Extraction -> step.fields.orEmpty().map { field ->
            "- ${field.name}: " + (field.failureMessage?.let { "failed ($it)" } ?: "extracted")
        }
        is TraceStepUi.Conditions -> step.nodes.map { node -> conditionLine(node, conditionText) }
        is TraceStepUi.Actions -> step.actions.map { action ->
            val label = actionText[action] ?: action.fallbackLabel()
            "- $label: " + (action.outcome?.name ?: "pending") + (action.reason?.let { " ($it)" } ?: "")
        }
        else -> emptyList()
    }

    private fun ActionLineUi.fallbackLabel(): String = when (type) {
        ActionType.QUICK_ACTIONS -> "Quick actions"
        ActionType.OPEN_NOTIFICATION -> "Open the notification"
        ActionType.OPEN_APP -> "Open an app"
        ActionType.SEND_BROADCAST -> "Send to another app"
        else -> type.name
    }

    private fun conditionLine(node: ConditionNodeUi, conditionText: Map<String, String>): String {
        val indent = "  ".repeat(node.depth)
        val label = when (node) {
            is ConditionNodeUi.Group -> if (node.combinator == ConditionCombinator.ALL) "All of" else "Any of"
            is ConditionNodeUi.Leaf -> conditionText[node.condition.id] ?: "condition"
        }
        return "$indent- [${tag(node.outcome)}] $label"
    }
}
