package dev.gaferneira.notificapp.core.extraction

import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleCondition
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/**
 * Pure Kotlin object for checking if a notification matches rule conditions.
 *
 * No Android dependencies - fully unit testable. "Now" arrives as a parameter (never read from a
 * clock internally) so day-of-week/time-range evaluation stays a pure function of its inputs -
 * `core/extraction` cannot depend on `core/notification`'s `CurrentTimeProvider` (reverse
 * dependency).
 */
object RuleMatcher {

    /**
     * Check if a notification matches the given conditions according to [combinator]. Exactly
     * `explain(...).outcome == PASSED`: there is a single evaluation path.
     *
     * @param notification The notification to check
     * @param conditions List of conditions to evaluate
     * @param now The evaluation instant, for day-of-week/time-range conditions
     * @param combinator How to combine the conditions: ALL (AND) or ANY (OR)
     * @param extracted The rule's extracted values by field id, for conditions on extracted values
     *   (a field missing from the map failed extraction, so its conditions are false)
     * @return true if the conditions match according to the combinator, false otherwise
     */
    fun matches(
        notification: Notification,
        conditions: List<RuleCondition>,
        now: LocalDateTime,
        combinator: ConditionCombinator = ConditionCombinator.ALL,
        extracted: Map<String, ExtractedValue> = emptyMap(),
    ): Boolean = explain(notification, conditions, now, combinator, extracted).outcome == TraceOutcome.PASSED

    /**
     * Evaluate [conditions] and report, per condition, whether it passed and what the notification
     * actually had. Short-circuits like `all`/`any` (ALL stops at the first FAILED, ANY at the first
     * PASSED); the conditions after that are reported as [TraceOutcome.NOT_EVALUATED]. An empty list
     * PASSES (a global rule). Never throws.
     */
    fun explain(
        notification: Notification,
        conditions: List<RuleCondition>,
        now: LocalDateTime,
        combinator: ConditionCombinator = ConditionCombinator.ALL,
        extracted: Map<String, ExtractedValue> = emptyMap(),
    ): ConditionsTrace {
        if (conditions.isEmpty()) return ConditionsTrace(combinator, emptyList(), TraceOutcome.PASSED)
        val children = traceAll(notification, conditions, now, combinator, extracted)
        return ConditionsTrace(combinator, children, outcomeOf(combinator, children))
    }

    private fun traceAll(
        notification: Notification,
        conditions: List<RuleCondition>,
        now: LocalDateTime,
        combinator: ConditionCombinator,
        extracted: Map<String, ExtractedValue>,
    ): List<ConditionTrace> {
        val traces = ArrayList<ConditionTrace>(conditions.size)
        var decided = false
        for (condition in conditions) {
            if (decided) {
                traces += skippedTrace(condition)
                continue
            }
            val trace = traceCondition(notification, condition, now, extracted)
            traces += trace
            decided = when (combinator) {
                ConditionCombinator.ALL -> trace.outcome == TraceOutcome.FAILED
                ConditionCombinator.ANY -> trace.outcome == TraceOutcome.PASSED
            }
        }
        return traces
    }

    private fun outcomeOf(combinator: ConditionCombinator, children: List<ConditionTrace>): TraceOutcome = when (combinator) {
        ConditionCombinator.ALL -> if (children.any { it.outcome == TraceOutcome.FAILED }) TraceOutcome.FAILED else TraceOutcome.PASSED
        ConditionCombinator.ANY -> if (children.any { it.outcome == TraceOutcome.PASSED }) TraceOutcome.PASSED else TraceOutcome.FAILED
    }

    private fun leaf(condition: RuleCondition, passed: Boolean, observed: Observed) = ConditionTrace.Leaf(condition, if (passed) TraceOutcome.PASSED else TraceOutcome.FAILED, observed)

    /**
     * Evaluate a single condition. Total and fail-closed: every sealed member resolves to a
     * PASSED/FAILED trace, never throws.
     */
    private fun traceCondition(
        notification: Notification,
        condition: RuleCondition,
        now: LocalDateTime,
        extracted: Map<String, ExtractedValue>,
    ): ConditionTrace = when (condition) {
        is RuleCondition.ContentMatchCondition -> traceContent(notification, condition)
        is RuleCondition.ExtractedValueCondition -> leaf(
            condition,
            ExtractedValueMatcher.matches(condition, extracted, now.toLocalDate()),
            Observed.Extracted(condition.fieldId, extracted[condition.fieldId]),
        )
        is RuleCondition.DetectedValueCondition -> leaf(
            condition,
            DetectedValueMatcher.matches(condition, notification.title, notification.content),
            Observed.Detected(condition, notification),
        )
        is RuleCondition.DayOfWeekCondition -> leaf(condition, now.dayOfWeek in condition.days, Observed.DayOfWeek(now.dayOfWeek))
        is RuleCondition.TimeRangeCondition -> {
            val time = now.toLocalTime().truncatedTo(ChronoUnit.MINUTES)
            leaf(condition, matchesTimeRange(condition, time), Observed.Time(time))
        }
        is RuleCondition.NotificationKindCondition -> notification.kind.let { kind ->
            leaf(condition, kind != null && kind in condition.kinds, Observed.Kind(kind))
        }
        // An empty group is fail-closed (unlike the top-level list, where empty means "global rule").
        is RuleCondition.Group -> if (condition.children.isEmpty()) {
            ConditionTrace.Group(condition, condition.combinator, emptyList(), TraceOutcome.FAILED)
        } else {
            val children = traceAll(notification, condition.children, now, condition.combinator, extracted)
            ConditionTrace.Group(condition, condition.combinator, children, outcomeOf(condition.combinator, children))
        }
    }

    private fun traceContent(notification: Notification, condition: RuleCondition.ContentMatchCondition): ConditionTrace.Leaf {
        val satisfied = when (condition.condition) {
            MatchingCondition.TITLE_OR_CONTENT -> anyField(notification.title, notification.content, condition)
            else -> matchesField(getValueForCondition(notification, condition.condition), condition)
        }
        // An unevaluable regex (too slow / too complex) fails closed: false even when negated.
        val passed = satisfied != null && satisfied != condition.negate
        val observed = when {
            satisfied == null -> invalidPattern(condition)
            condition.condition == MatchingCondition.TITLE_OR_CONTENT -> Observed.TitleOrContent(notification.title, notification.content)
            else -> Observed.Text(condition.condition, getValueForCondition(notification, condition.condition))
        }
        return leaf(condition, passed, observed)
    }

    /** The first regex value of [condition] that cannot be evaluated; only called on that (rare) path. */
    private fun invalidPattern(condition: RuleCondition.ContentMatchCondition): Observed.InvalidPattern {
        for (value in condition.values) {
            val description = when (val outcome = UserRegex.containsMatch(value, condition.ignoreCase, "")) {
                is UserRegex.Outcome.InvalidPattern -> outcome.description
                UserRegex.Outcome.Unsupported -> "unsupported regex syntax"
                UserRegex.Outcome.TooComplex -> "regex too complex"
                is UserRegex.Outcome.Value -> null
            }
            if (description != null) return Observed.InvalidPattern(value, description)
        }
        return Observed.InvalidPattern(condition.values.firstOrNull().orEmpty(), "pattern could not be evaluated")
    }

    /** True if either field satisfies [condition]; null only when none did and one could not be evaluated. */
    private fun anyField(first: String?, second: String?, condition: RuleCondition.ContentMatchCondition): Boolean? {
        val a = matchesField(first, condition)
        if (a == true) return true
        val b = matchesField(second, condition)
        return if (b == true) {
            true
        } else if (a == null || b == null) {
            null
        } else {
            false
        }
    }

    /** A missing title/content is empty text, so a negated condition on it matches. */
    private fun matchesField(text: String?, condition: RuleCondition.ContentMatchCondition): Boolean? = matchesAnyValue(TextMatcher.normalize(text.orEmpty()), condition)

    /**
     * True when any value of [condition] matches [subject]; null when none did and one could not be
     * evaluated (an unevaluable regex), so a bad pattern never makes the condition pass.
     */
    private fun matchesAnyValue(subject: String, condition: RuleCondition.ContentMatchCondition): Boolean? {
        var unevaluable = false
        for (value in condition.values) {
            when (TextMatcher.matchesNormalized(subject, value, condition.operator, condition.ignoreCase)) {
                true -> return true
                null -> unevaluable = true
                false -> Unit
            }
        }
        return if (unevaluable) null else false
    }

    /**
     * Evaluate a [RuleCondition.TimeRangeCondition] against a minute-truncated [t]. Closed-inclusive:
     * `start <= end` matches `[start, end]`; `start > end` wraps midnight, matching `t >= start` OR
     * `t <= end`. A degenerate `start == end` range therefore matches only that exact minute.
     */
    private fun matchesTimeRange(condition: RuleCondition.TimeRangeCondition, t: LocalTime): Boolean = if (condition.start <= condition.end) {
        t >= condition.start && t <= condition.end
    } else {
        t >= condition.start || t <= condition.end
    }

    /**
     * Extract the relevant value from the notification based on the condition type.
     */
    private fun getValueForCondition(
        notification: Notification,
        condition: MatchingCondition,
    ): String? = when (condition) {
        MatchingCondition.TEXT_CONTENT -> notification.content
        MatchingCondition.TITLE -> notification.title
        MatchingCondition.APP_NAME -> notification.appName
        MatchingCondition.PACKAGE_NAME -> notification.packageName
        MatchingCondition.TITLE_OR_CONTENT -> null // evaluated per field in traceContent
    }
}
