package dev.gaferneira.notificapp.core.extraction

import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import java.time.LocalTime

/** How one condition (or group) fared when a rule's conditions were evaluated. */
enum class TraceOutcome {
    PASSED,
    FAILED,

    /** Skipped by an ALL/ANY short-circuit: an earlier sibling already decided the result. */
    NOT_EVALUATED,
}

/**
 * The result of evaluating a rule's conditions against a notification, with what the notification
 * actually had at every step. Produced by [RuleMatcher.explain]; [RuleMatcher.matches] is just
 * `explain(...).outcome == PASSED`, so the two can never disagree.
 *
 * An empty condition list is a "global rule" and PASSES; an empty [ConditionTrace.Group] FAILS (fail-closed).
 */
data class ConditionsTrace(
    val combinator: ConditionCombinator,
    val children: List<ConditionTrace>,
    val outcome: TraceOutcome,
)

/** One node of the evaluated condition tree: a [Leaf] condition or a nested [Group]. */
sealed interface ConditionTrace {
    val condition: RuleCondition
    val outcome: TraceOutcome

    /** [observed] is null only when [outcome] is [TraceOutcome.NOT_EVALUATED]. */
    data class Leaf(
        override val condition: RuleCondition,
        override val outcome: TraceOutcome,
        val observed: Observed?,
    ) : ConditionTrace

    /** A nested group; every child is present, the ones a short-circuit skipped are NOT_EVALUATED. */
    data class Group(
        override val condition: RuleCondition.Group,
        val combinator: ConditionCombinator,
        val children: List<ConditionTrace>,
        override val outcome: TraceOutcome,
    ) : ConditionTrace
}

/** What the notification (or the clock) actually had for a condition. Values are raw, not match-normalized. */
sealed interface Observed {
    /** Text of a single notification property ([field] is never TITLE_OR_CONTENT); null when the notification has none. */
    data class Text(val field: MatchingCondition, val value: String?) : Observed

    /** Both texts a TITLE_OR_CONTENT condition looks at (the condition is satisfied by either). */
    data class TitleOrContent(val title: String?, val content: String?) : Observed

    data class DayOfWeek(val actual: java.time.DayOfWeek) : Observed

    /** The evaluation time, truncated to the minute exactly as the matcher compares it. */
    data class Time(val actual: LocalTime) : Observed

    /** The kind the app declared; null when it was not saved for this notification. */
    data class Kind(val actual: NotificationKind?) : Observed

    /** The typed value extracted for [fieldId]; null when that field produced nothing (failed or unknown). */
    data class Extracted(val fieldId: String, val value: ExtractedValue?) : Observed

    /**
     * What a detected-value condition reads in the notification. [inspection] is computed lazily on
     * first access (span detection is not free and [RuleMatcher.matches] never reads it).
     */
    class Detected internal constructor(
        private val condition: RuleCondition.DetectedValueCondition,
        private val notification: Notification,
    ) : Observed {
        val inspection: DetectedValueInspection by lazy {
            DetectedValueMatcher.inspect(condition, notification.title, notification.content)
        }
    }

    /**
     * A regex value that could not be evaluated (invalid, unsupported or too complex). The condition
     * fails closed, even when negated; [description] is an English diagnostic for logs/debugging.
     */
    data class InvalidPattern(val pattern: String, val description: String) : Observed
}

internal fun skippedTrace(condition: RuleCondition): ConditionTrace = when (condition) {
    is RuleCondition.Group -> ConditionTrace.Group(
        condition,
        condition.combinator,
        condition.children.map(::skippedTrace),
        TraceOutcome.NOT_EVALUATED,
    )
    else -> ConditionTrace.Leaf(condition, TraceOutcome.NOT_EVALUATED, null)
}
