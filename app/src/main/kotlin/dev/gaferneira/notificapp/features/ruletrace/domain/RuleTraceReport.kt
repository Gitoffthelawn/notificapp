package dev.gaferneira.notificapp.features.ruletrace.domain

import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.extraction.ConditionsTrace
import dev.gaferneira.notificapp.core.extraction.FieldTrace
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.domain.model.TapActionTarget

/** The question "why didn't this rule run on this notification?", answered step by step. */
data class RuleTraceReport(
    val ruleId: String,
    val notificationId: String,
    /** Always the six steps, in [TraceStepKind] order. */
    val steps: List<TraceStep>,
    /** Whether the rule's conditions matched the notification (independent of rule state and app scope). */
    val matched: Boolean,
    /** The notification's text was scrubbed by a rule; content-based checks cannot be replayed. */
    val contentRedacted: Boolean,
    /** The rule was edited after the notification arrived: the trace replays the CURRENT rule. */
    val ruleChangedSinceNotification: Boolean,
) {
    /** The first step that failed, in step order: the answer to "why didn't it run". Null when nothing failed. */
    val firstFailure: TraceStep? get() = steps.firstOrNull { it.outcome == StepOutcome.FAILED }
}

enum class TraceStepKind { CAPTURED, RULE_STATE, APP_SCOPE, EXTRACTION, CONDITIONS, ACTIONS }

enum class StepOutcome {
    PASSED,
    FAILED,
    NOT_EVALUATED,

    /** Informational or inconclusive (e.g. content was removed so it cannot be judged); never a failure. */
    INFO,

    /**
     * Something went wrong that does not stop the rule, e.g. a data field could not be extracted: the engine still
     * matches and runs the rule, so this is never [RuleTraceReport.firstFailure].
     */
    WARNING,
}

/**
 * One step of the trace. Steps after a failing gate ([TraceStepKind.RULE_STATE], [TraceStepKind.APP_SCOPE])
 * are still computed, so the user sees e.g. the conditions too; [blockedBy] names that gate and means
 * "this would not run because of it". It is null on the gates themselves and on [TraceStepKind.CAPTURED].
 */
sealed interface TraceStep {
    val kind: TraceStepKind
    val outcome: StepOutcome
    val blockedBy: TraceStepKind?

    /** A stored notification was captured by definition; the flags are informational. */
    data class Captured(
        /** Whether the source app is currently monitored (can differ from when it was captured). */
        val appMonitored: Boolean?,
        /** Whether monitoring is paused right now. */
        val monitoringPaused: Boolean,
    ) : TraceStep {
        override val kind = TraceStepKind.CAPTURED
        override val outcome = StepOutcome.PASSED
        override val blockedBy: TraceStepKind? = null
    }

    /** FAILED when the rule is off; PASSED otherwise, where [dryRun] means matches are only recorded. */
    data class RuleState(val isActive: Boolean, val dryRun: Boolean) : TraceStep {
        override val kind = TraceStepKind.RULE_STATE
        override val outcome = if (isActive) StepOutcome.PASSED else StepOutcome.FAILED
        override val blockedBy: TraceStepKind? = null
    }

    data class AppScope(
        val scope: RuleSummary.AppScope,
        val packageName: String,
        val included: Boolean,
    ) : TraceStep {
        override val kind = TraceStepKind.APP_SCOPE
        override val outcome = if (included) StepOutcome.PASSED else StepOutcome.FAILED
        override val blockedBy: TraceStepKind? = null
    }

    /** [fields] is null when the engine would not extract (rule did not match): NOT_EVALUATED. */
    data class Extraction(
        val fields: List<FieldTrace>?,
        val contentRedacted: Boolean,
        override val outcome: StepOutcome,
        override val blockedBy: TraceStepKind?,
    ) : TraceStep {
        override val kind = TraceStepKind.EXTRACTION
    }

    /**
     * [unavailableConditionIds] are the leaves that read the notification's text, which was removed:
     * they are "unavailable", not failed. When one of them decided the result the outcome is [StepOutcome.INFO].
     */
    data class Conditions(
        val trace: ConditionsTrace,
        val unavailableConditionIds: Set<String>,
        override val outcome: StepOutcome,
        override val blockedBy: TraceStepKind?,
    ) : TraceStep {
        override val kind = TraceStepKind.CONDITIONS
    }

    data class Actions(
        val basis: ActionsBasis,
        val actions: List<ActionLine>,
        override val outcome: StepOutcome,
        override val blockedBy: TraceStepKind?,
    ) : TraceStep {
        override val kind = TraceStepKind.ACTIONS
    }
}

enum class ActionsBasis {
    /** A real execution exists; [ActionLine.outcome] is what happened. */
    RECORDED,

    /** No execution: the enabled actions that would run now. */
    PLANNED,

    /** Dry run: the match is only recorded, no action runs. */
    RECORD_ONLY,

    /** The conditions did not match, so no action is relevant. */
    NOT_MATCHED,
}

/** [outcome] is null for planned actions and for a recorded outcome this build does not know. */
data class ActionLine(
    val actionId: String,
    val type: ActionType,
    val outcome: ActionOutcome?,
    val reason: String? = null,
    val tapTarget: TapActionTarget? = null,
    val quickActionButtons: List<QuickActionButton> = emptyList(),
    val lockedBehavior: LockedBehavior? = null,
    val openAppName: String? = null,
    val muteRepeatsWindowMinutes: Int? = null,
)

/** Why a trace could not be built (ADR 006). */
sealed class RuleTraceFailure : Failure.FeatureFailure(null) {
    class NotificationNotFound(val notificationId: String) : RuleTraceFailure() {
        override val message = "Notification $notificationId not found"
    }

    class RuleNotFound(val ruleId: String) : RuleTraceFailure() {
        override val message = "Rule $ruleId not found"
    }
}
