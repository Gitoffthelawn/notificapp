package dev.gaferneira.notificapp.features.ruletrace.viewmodel

import dev.gaferneira.notificapp.core.extraction.ConditionTrace
import dev.gaferneira.notificapp.core.extraction.ConditionsTrace
import dev.gaferneira.notificapp.core.extraction.ExtractionResult
import dev.gaferneira.notificapp.core.extraction.FieldTrace
import dev.gaferneira.notificapp.core.extraction.Observed
import dev.gaferneira.notificapp.core.extraction.TraceOutcome
import dev.gaferneira.notificapp.core.ui.text.toUiText
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ActionLineUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ConditionNodeUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.ExtractedFieldUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.LoadStatus
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.SeenValue
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.SourceNotification
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.TraceStepUi
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.UiState
import dev.gaferneira.notificapp.features.ruletrace.contract.RuleTraceContract.Verdict
import dev.gaferneira.notificapp.features.ruletrace.domain.RuleTraceReport
import dev.gaferneira.notificapp.features.ruletrace.domain.StepOutcome
import dev.gaferneira.notificapp.features.ruletrace.domain.TraceStep
import dev.gaferneira.notificapp.features.ruletrace.domain.TraceStepKind

/**
 * Maps the engine's [RuleTraceReport] to the feature-owned UI models of the screen, so the contract
 * never sees `core.extraction` types.
 */
internal object RuleTraceUiMapper {

    fun toUiState(report: RuleTraceReport, rule: Rule, notification: Notification): UiState {
        val fieldNames = rule.saveDataFields().associate { it.id to it.name }
        val steps = report.steps.map { it.toUi(notification.appName, fieldNames) }
        return UiState(
            loadStatus = LoadStatus.LOADED,
            ruleName = rule.name,
            verdict = verdict(report, steps),
            contentRedacted = report.contentRedacted,
            ruleChangedSinceNotification = report.ruleChangedSinceNotification,
            steps = steps,
            fieldNames = fieldNames,
            source = SourceNotification(notification.packageName, notification.appName, notification.title, notification.timestamp),
            expanded = initiallyExpanded(report),
        )
    }

    /**
     * Only the one-sentence answer, for callers that list many rules (the notification detail's "didn't run" rows)
     * and have no use for the rest of the screen state. Same logic as [toUiState], so both always agree.
     */
    fun verdictFor(report: RuleTraceReport, rule: Rule): Verdict {
        val fieldNames = rule.saveDataFields().associate { it.id to it.name }
        return verdict(report, report.steps.map { it.toUi(appName = "", fieldNames = fieldNames) })
    }

    /** The failing step is open; with no failure, anything worth a look (warning / inconclusive) is. */
    private fun initiallyExpanded(report: RuleTraceReport): Set<TraceStepKind> {
        report.firstFailure?.let { return setOf(it.kind) }
        return report.steps.filter { it.outcome == StepOutcome.WARNING || it.outcome == StepOutcome.INFO }.map { it.kind }.toSet()
    }

    private fun verdict(report: RuleTraceReport, steps: List<TraceStepUi>): Verdict {
        val conditions = steps.filterIsInstance<TraceStepUi.Conditions>().single()
        return when (report.firstFailure?.kind) {
            TraceStepKind.RULE_STATE -> Verdict.RuleOff
            TraceStepKind.APP_SCOPE -> Verdict.AppExcluded
            TraceStepKind.CONDITIONS -> conditionsFailed(conditions)
            TraceStepKind.ACTIONS -> Verdict.ActionFailed
            else -> noFailureVerdict(report, steps, conditions)
        }
    }

    private fun conditionsFailed(conditions: TraceStepUi.Conditions): Verdict {
        val failedLeaf = conditions.nodes.filterIsInstance<ConditionNodeUi.Leaf>().firstOrNull { it.outcome == StepOutcome.FAILED }
        val root = conditions.nodes.firstOrNull() as? ConditionNodeUi.Group
        val noneMatched = root != null && root.condition == null && root.combinator == ConditionCombinator.ANY
        return Verdict.ConditionsFailed(failedLeaf?.condition, noneMatched)
    }

    private fun noFailureVerdict(report: RuleTraceReport, steps: List<TraceStepUi>, conditions: TraceStepUi.Conditions): Verdict {
        val dryRun = steps.filterIsInstance<TraceStepUi.RuleState>().single().dryRun
        return when {
            conditions.outcome == StepOutcome.INFO || !report.matched -> Verdict.Inconclusive
            dryRun -> Verdict.DryRun
            else -> Verdict.Ran
        }
    }

    private fun TraceStep.toUi(appName: String, fieldNames: Map<String, String>): TraceStepUi = when (this) {
        is TraceStep.Captured -> TraceStepUi.Captured(appName, appMonitored, monitoringPaused)
        is TraceStep.RuleState -> TraceStepUi.RuleState(isActive, dryRun)
        is TraceStep.AppScope -> TraceStepUi.AppScope(scope, appName, included)
        is TraceStep.Extraction -> TraceStepUi.Extraction(fields?.map { it.toUi() }, contentRedacted, outcome, blockedBy)
        is TraceStep.Conditions -> TraceStepUi.Conditions(trace.toNodes(unavailableConditionIds, fieldNames), outcome, blockedBy)
        is TraceStep.Actions -> TraceStepUi.Actions(
            basis,
            actions.map { ActionLineUi(it.type, it.outcome, it.reason, it.tapTarget, it.quickActionButtons, it.lockedBehavior, it.openAppName, it.muteRepeatsWindowMinutes) },
            outcome,
            blockedBy,
        )
    }

    private fun FieldTrace.toUi(): ExtractedFieldUi = when (val r = result) {
        is ExtractionResult.Success -> ExtractedFieldUi(field.id, field.name, r.value, failure = null, failureMessage = null)
        is ExtractionResult.Failure -> ExtractedFieldUi(field.id, field.name, value = null, failure = r.reason.toUiText(), failureMessage = r.message)
    }

    /**
     * Flattens the condition tree into depth-annotated rows. The rule's own ALL/ANY header is only worth a
     * row when there are several conditions to combine.
     */
    private fun ConditionsTrace.toNodes(unavailable: Set<String>, fieldNames: Map<String, String>): List<ConditionNodeUi> {
        val showRoot = children.size > 1
        val nodes = mutableListOf<ConditionNodeUi>()
        if (showRoot) nodes += ConditionNodeUi.Group(condition = null, combinator = combinator, depth = 0, outcome = outcome.toStep())
        val childDepth = if (showRoot) 1 else 0
        children.forEach { it.flattenInto(nodes, childDepth, unavailable, fieldNames) }
        return nodes
    }

    private fun ConditionTrace.flattenInto(
        out: MutableList<ConditionNodeUi>,
        depth: Int,
        unavailable: Set<String>,
        fieldNames: Map<String, String>,
    ) {
        when (this) {
            is ConditionTrace.Group -> {
                out += ConditionNodeUi.Group(condition, combinator, depth, outcome.toStep())
                children.forEach { it.flattenInto(out, depth + 1, unavailable, fieldNames) }
            }
            is ConditionTrace.Leaf -> {
                val isUnavailable = condition.id in unavailable
                out += ConditionNodeUi.Leaf(
                    condition = condition,
                    seen = if (isUnavailable) SeenValue.Unavailable else observed?.toSeen(fieldNames),
                    depth = depth,
                    outcome = if (isUnavailable) StepOutcome.INFO else outcome.toStep(),
                )
            }
        }
    }

    private fun TraceOutcome.toStep(): StepOutcome = when (this) {
        TraceOutcome.PASSED -> StepOutcome.PASSED
        TraceOutcome.FAILED -> StepOutcome.FAILED
        TraceOutcome.NOT_EVALUATED -> StepOutcome.NOT_EVALUATED
    }

    private fun Observed.toSeen(fieldNames: Map<String, String>): SeenValue = when (this) {
        is Observed.Text -> SeenValue.Text(field, value)
        is Observed.TitleOrContent -> SeenValue.TitleOrContent(title, content)
        is Observed.DayOfWeek -> SeenValue.Day(actual)
        is Observed.Time -> SeenValue.Time(actual)
        is Observed.Kind -> SeenValue.Kind(actual)
        is Observed.Extracted -> SeenValue.Extracted(fieldNames[fieldId], value?.text)
        is Observed.Detected -> SeenValue.Detected(inspection.reading?.text)
        is Observed.InvalidPattern -> SeenValue.InvalidPattern(pattern)
    }
}
