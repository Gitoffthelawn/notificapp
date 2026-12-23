package dev.gaferneira.notificapp.features.ruletrace.contract

import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleSummary
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.features.ruletrace.domain.ActionsBasis
import dev.gaferneira.notificapp.features.ruletrace.domain.StepOutcome
import dev.gaferneira.notificapp.features.ruletrace.domain.TraceStepKind
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Contract for the Rule trace screen: "why did (or didn't) this rule run on this notification?".
 *
 * The models here are feature-owned and mapped from the engine's trace at the ViewModel boundary,
 * so nothing in this file depends on `core.extraction`.
 */
object RuleTraceContract {

    enum class LoadStatus {
        LOADING,
        LOADED,
        RULE_NOT_FOUND,
        NOTIFICATION_NOT_FOUND,
        ERROR,
    }

    data class UiState(
        val loadStatus: LoadStatus = LoadStatus.LOADING,
        val ruleName: String? = null,
        /** The one-sentence answer; null until loaded. */
        val verdict: Verdict? = null,
        /** The notification's text was removed by a rule: content checks could not be replayed. */
        val contentRedacted: Boolean = false,
        /** The rule was edited after the notification arrived: the trace replays the CURRENT rule. */
        val ruleChangedSinceNotification: Boolean = false,
        /** Always the six steps, in order, once loaded. */
        val steps: List<TraceStepUi> = emptyList(),
        /** Names of the rule's data fields by id, to render "extracted value" conditions. */
        val fieldNames: Map<String, String> = emptyMap(),
        val source: SourceNotification? = null,
        /** Steps whose details are open: the failing one by default. */
        val expanded: Set<TraceStepKind> = emptySet(),
    ) {
        val isLoaded: Boolean get() = loadStatus == LoadStatus.LOADED
    }

    /** The notification the rule was replayed against. [title] is notification content (shown, never shared). */
    data class SourceNotification(
        val packageName: String,
        val appName: String,
        val title: String?,
        val timestamp: Long,
    )

    /** The answer to "why didn't it run?", derived from the first failing step. */
    sealed interface Verdict {
        /** The rule matched, is on and applies to the app: it ran (or would run). */
        data object Ran : Verdict

        /** The rule matched but is in dry run: the match is only recorded. */
        data object DryRun : Verdict

        data object RuleOff : Verdict

        data object AppExcluded : Verdict

        /**
         * A condition did not match. [condition] is the first leaf that failed; [noneMatched] is true when the
         * rule needs ANY condition and none matched.
         */
        data class ConditionsFailed(val condition: RuleCondition?, val noneMatched: Boolean) : Verdict

        /** The rule matched but a recorded action failed. */
        data object ActionFailed : Verdict

        /** Content-based checks could not be judged because the notification's text was removed. */
        data object Inconclusive : Verdict
    }

    sealed interface TraceStepUi {
        val kind: TraceStepKind
        val outcome: StepOutcome

        /** The gate that stops this step from running, shown as "Wouldn't run: ..."; null when nothing blocks it. */
        val blockedBy: TraceStepKind?

        data class Captured(
            val appName: String,
            val appMonitored: Boolean?,
            val monitoringPaused: Boolean,
        ) : TraceStepUi {
            override val kind = TraceStepKind.CAPTURED
            override val outcome = StepOutcome.PASSED
            override val blockedBy: TraceStepKind? = null
        }

        data class RuleState(val isActive: Boolean, val dryRun: Boolean) : TraceStepUi {
            override val kind = TraceStepKind.RULE_STATE
            override val outcome = if (isActive) StepOutcome.PASSED else StepOutcome.FAILED
            override val blockedBy: TraceStepKind? = null
        }

        data class AppScope(
            val scope: RuleSummary.AppScope,
            val appName: String,
            val included: Boolean,
        ) : TraceStepUi {
            override val kind = TraceStepKind.APP_SCOPE
            override val outcome = if (included) StepOutcome.PASSED else StepOutcome.FAILED
            override val blockedBy: TraceStepKind? = null
        }

        /** [fields] is null when the engine would not extract (the rule did not match). */
        data class Extraction(
            val fields: List<ExtractedFieldUi>?,
            val contentRedacted: Boolean,
            override val outcome: StepOutcome,
            override val blockedBy: TraceStepKind?,
        ) : TraceStepUi {
            override val kind = TraceStepKind.EXTRACTION
        }

        data class Conditions(
            /** Flat, depth-annotated tree; empty for a rule without conditions. */
            val nodes: List<ConditionNodeUi>,
            override val outcome: StepOutcome,
            override val blockedBy: TraceStepKind?,
        ) : TraceStepUi {
            override val kind = TraceStepKind.CONDITIONS
            val hasConditions: Boolean get() = nodes.isNotEmpty()
        }

        data class Actions(
            val basis: ActionsBasis,
            val actions: List<ActionLineUi>,
            override val outcome: StepOutcome,
            override val blockedBy: TraceStepKind?,
        ) : TraceStepUi {
            override val kind = TraceStepKind.ACTIONS
        }
    }

    /**
     * One data field of the extraction step: either a [value] or why there is none.
     * [value] is notification content (shown, never shared); [failureMessage] is the English reason for sharing.
     */
    data class ExtractedFieldUi(
        val fieldId: String,
        val name: String,
        val value: String?,
        val failure: UiText?,
        val failureMessage: String?,
    )

    data class ActionLineUi(
        val type: ActionType,
        val outcome: ActionOutcome?,
        val reason: String?,
        val tapTarget: TapActionTarget? = null,
        val quickActionButtons: List<QuickActionButton> = emptyList(),
        val lockedBehavior: LockedBehavior? = null,
        val openAppName: String? = null,
        val muteRepeatsWindowMinutes: Int? = null,
    )

    /** A row of the flattened condition tree. [outcome] is PASSED, FAILED, NOT_EVALUATED or INFO (content removed). */
    sealed interface ConditionNodeUi {
        val depth: Int
        val outcome: StepOutcome

        /** An ALL/ANY header. [condition] is null for the rule's own top-level combinator. */
        data class Group(
            val condition: RuleCondition.Group?,
            val combinator: ConditionCombinator,
            override val depth: Int,
            override val outcome: StepOutcome,
        ) : ConditionNodeUi

        /** [seen] is null for a condition a short-circuit skipped (NOT_EVALUATED). */
        data class Leaf(
            val condition: RuleCondition,
            val seen: SeenValue?,
            override val depth: Int,
            override val outcome: StepOutcome,
        ) : ConditionNodeUi
    }

    /** What the notification (or the clock) actually had for a condition, as plain data for the UI to word. */
    sealed interface SeenValue {
        data class Text(val field: MatchingCondition, val value: String?) : SeenValue

        data class TitleOrContent(val title: String?, val content: String?) : SeenValue

        data class Day(val day: DayOfWeek) : SeenValue

        data class Time(val time: LocalTime) : SeenValue

        /** The kind the app declared; null when it was not saved for this notification. */
        data class Kind(val kind: NotificationKind?) : SeenValue

        /** [text] is null when the field produced no value. */
        data class Extracted(val fieldName: String?, val text: String?) : SeenValue

        /** [text] is the detected reading (e.g. `612.40 EUR`), null when nothing was detected. */
        data class Detected(val text: String?) : SeenValue

        data class InvalidPattern(val pattern: String) : SeenValue

        /** The notification's text was removed, so this cannot be judged. */
        data object Unavailable : SeenValue
    }

    sealed class UiEvent {
        data object OnBackClicked : UiEvent()

        data object OnRetryClicked : UiEvent()

        /** Open or close the details of a step. */
        data class OnStepToggled(val kind: TraceStepKind) : UiEvent()

        /** Open the rule editor for the traced rule. */
        data object OnEditRuleClicked : UiEvent()

        /**
         * Share the trace. [text] is built by the UI (condition wording is resolved from resources) with
         * `RuleTraceShareFormatter`, which leaves notification content out.
         */
        data class OnShareClicked(val text: String) : UiEvent()
    }

    sealed class UiEffect {
        /** Open the system share sheet with plain [text]. */
        data class ShareText(val text: String) : UiEffect()
    }
}
