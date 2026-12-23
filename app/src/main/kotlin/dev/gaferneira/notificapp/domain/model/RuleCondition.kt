package dev.gaferneira.notificapp.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * Domain model representing a rule trigger (matching condition).
 *
 * Sealed interface so a rule can be gated on heterogeneous condition families - notification
 * content, day-of-week, time-range, and (in the future) device state - each with its own shape.
 * Not `@Serializable`: see [Rule]. Serialization to storage/wire is delegated to the DTO layer in
 * `core/rulesharing/dto/ConditionDto.kt`.
 */
@Immutable
sealed interface RuleCondition {
    val id: String

    /**
     * Matches based on a notification-derived string value (title, content, app name, ...).
     */
    @Immutable
    data class ContentMatchCondition(
        override val id: String,
        val condition: MatchingCondition,
        val operator: MatchingOperator,
        /**
         * Texts to match, at least one. The condition is satisfied when ANY value satisfies the
         * [operator] (with [negate]: when NONE does). Blank entries are not allowed.
         */
        val values: List<String>,
        /** Case-insensitive matching (default). Applies to every operator, regex included. */
        val ignoreCase: Boolean = true,
        /**
         * Inverts the result ("does not contain any of", ...): satisfied when no value matches. A missing title/content
         * is treated as empty text, so a negated condition on it matches.
         */
        val negate: Boolean = false,
    ) : RuleCondition

    /**
     * Matches on a value the rule itself extracts (an Extract data field of the same rule), e.g.
     * `Amount > 500` or `Delivery is today`. [comparator] must fit the field's type (see
     * [ValueComparator.appliesTo]); a mismatch, a field that no longer exists, or a field whose
     * extraction failed makes the condition false - [negate] only inverts a present value, so a
     * missing one never satisfies even a negated condition.
     */
    @Immutable
    data class ExtractedValueCondition(
        override val id: String,
        /** Id of a [RuleField] of this rule's Extract data action. */
        val fieldId: String,
        val comparator: ValueComparator,
        /**
         * The operand: a plain number (`.` decimal) for NUMBER/CURRENCY, an ISO `yyyy-MM-dd` date
         * for BEFORE/AFTER/ON, the text for CONTAINS/EQUALS; empty for IS_TODAY, IS_TRUE, IS_FALSE
         * and IS_PRESENT.
         */
        val value: String = "",
        val negate: Boolean = false,
    ) : RuleCondition

    /**
     * Matches on a number or amount detected directly in the notification text (the Smart amount /
     * Smart number detectors), without an Extract data field, e.g. `Amount > 500 EUR`. Fail-closed:
     * nothing detected, an unparseable operand or a [comparator] outside
     * [ValueComparator.forDetectedValue] makes it false, also when [negate] is set.
     */
    @Immutable
    data class DetectedValueCondition(
        override val id: String,
        val detector: ValueDetector,
        /** Only TITLE, TEXT_CONTENT and TITLE_OR_CONTENT are meaningful. */
        val source: MatchingCondition = MatchingCondition.TITLE_OR_CONTENT,
        /** Which candidate: null = Auto, N >= 1 the Nth in text order, -1 the last. */
        val occurrence: Int? = null,
        val comparator: ValueComparator,
        /** A plain number (`.` decimal); empty for IS_PRESENT. */
        val value: String = "",
        /** Optional canonical unit the detected value must carry (ISO currency code, `GB`, `%`...). */
        val unit: String? = null,
        val negate: Boolean = false,
    ) : RuleCondition

    /**
     * Matches when the current day of week is a member of [days]. An empty [days] set matches no
     * day (fail-closed, not "match every day").
     */
    @Immutable
    data class DayOfWeekCondition(
        override val id: String,
        val days: Set<DayOfWeek>,
    ) : RuleCondition

    /**
     * Matches when the current time falls within `[start, end]` inclusive. When `start` is after
     * `end`, the range wraps across midnight. When `start == end`, matches only that exact instant.
     */
    @Immutable
    data class TimeRangeCondition(
        override val id: String,
        val start: LocalTime,
        val end: LocalTime,
    ) : RuleCondition

    /**
     * Matches when the [Notification.kind] (what the app declares it to be) is one of [kinds]. Fail
     * closed: an empty set, or a notification whose kind is unknown, never matches - not even
     * [NotificationKind.NOT_SPECIFIED], which means the app is known to have declared nothing usable.
     */
    @Immutable
    data class NotificationKindCondition(
        override val id: String,
        val kinds: Set<NotificationKind>,
    ) : RuleCondition

    /**
     * A nested group of conditions, combined by its own [combinator] - the recursive shape that
     * lets a rule express `(A AND B) OR C`-style trees. Group-of-group nesting is allowed, bounded
     * by `RuleWireMapper.MAX_CONDITION_DEPTH` on import to keep a hand-crafted import from being a
     * stack-overflow DoS. The rule editor treats an imported [Group] as read-only: it survives a
     * load/save round trip but has no in-app editor - see `WhenSection`'s condition list UI.
     */
    @Immutable
    data class Group(
        override val id: String,
        val combinator: ConditionCombinator,
        val children: ImmutableList<RuleCondition>,
    ) : RuleCondition
}

/**
 * Returns a copy of this condition with a new [id], preserving every other field. A sealed
 * interface has no generated `copy()` of its own (only its data class members do), so callers
 * that need to re-id a condition without caring which subtype it is (e.g. import identity
 * regeneration) use this instead of a `when` at every call site.
 */
fun RuleCondition.withId(id: String): RuleCondition = when (this) {
    is RuleCondition.ContentMatchCondition -> copy(id = id)
    is RuleCondition.ExtractedValueCondition -> copy(id = id)
    is RuleCondition.DetectedValueCondition -> copy(id = id)
    is RuleCondition.DayOfWeekCondition -> copy(id = id)
    is RuleCondition.TimeRangeCondition -> copy(id = id)
    is RuleCondition.NotificationKindCondition -> copy(id = id)
    is RuleCondition.Group -> copy(id = id)
}

/**
 * What notification property to match against.
 */
@Serializable
enum class MatchingCondition {
    @SerialName("text_content")
    TEXT_CONTENT,

    @SerialName("title")
    TITLE,

    @SerialName("app_name")
    APP_NAME,

    @SerialName("package_name")
    PACKAGE_NAME,

    /** Satisfied when the condition holds for the title OR for the content (each evaluated alone). */
    @SerialName("title_or_content")
    TITLE_OR_CONTENT,
}

/** What a [RuleCondition.DetectedValueCondition] looks for in the notification text. */
@Serializable
enum class ValueDetector {
    @SerialName("amount")
    AMOUNT,

    @SerialName("number")
    NUMBER,
}

/**
 * How to perform the match.
 */
@Serializable
enum class MatchingOperator {
    @SerialName("contains")
    CONTAINS,

    @SerialName("starts_with")
    STARTS_WITH,

    @SerialName("ends_with")
    ENDS_WITH,

    @SerialName("equals")
    EQUALS,

    @SerialName("regex_match")
    REGEX_MATCH,

    /** Whole-word match: the value must not be glued to other letters/digits ("pin" is not in "pinned"). */
    @SerialName("contains_word")
    CONTAINS_WORD,
}

/** Whether this condition tree (groups included) has a condition on extracted values. */
fun RuleCondition.usesExtractedValues(): Boolean = when (this) {
    is RuleCondition.ExtractedValueCondition -> true
    is RuleCondition.Group -> children.any { it.usesExtractedValues() }
    else -> false
}

/** Copy of this condition tree with every extracted-value condition's `fieldId` translated through [fieldIds] (unknown ids are kept). */
fun RuleCondition.remapFieldIds(fieldIds: Map<String, String>): RuleCondition = when (this) {
    is RuleCondition.ExtractedValueCondition -> copy(fieldId = fieldIds[fieldId] ?: fieldId)
    is RuleCondition.Group -> copy(children = children.map { it.remapFieldIds(fieldIds) }.toImmutableList())
    else -> this
}

/** Every [RuleCondition.ExtractedValueCondition] in this condition tree, groups included. */
fun RuleCondition.extractedValueConditions(): List<RuleCondition.ExtractedValueCondition> = when (this) {
    is RuleCondition.ExtractedValueCondition -> listOf(this)
    is RuleCondition.Group -> children.flatMap { it.extractedValueConditions() }
    else -> emptyList()
}

/**
 * How to compare an extracted value. Which ones make sense depends on the field's type, see [appliesTo].
 */
@Serializable
enum class ValueComparator {
    @SerialName("greater_than")
    GREATER_THAN,

    @SerialName("greater_or_equal")
    GREATER_OR_EQUAL,

    @SerialName("less_than")
    LESS_THAN,

    @SerialName("less_or_equal")
    LESS_OR_EQUAL,

    /** NUMBER/CURRENCY: numeric equality; STRING: whole-text equality ignoring case. */
    @SerialName("equals")
    EQUALS,

    /** DATE: the extracted day is the day the notification arrived. */
    @SerialName("is_today")
    IS_TODAY,

    @SerialName("before")
    BEFORE,

    @SerialName("after")
    AFTER,

    /** DATE: the extracted day is exactly the given one. */
    @SerialName("on")
    ON,

    /** STRING: the extracted text contains the value, ignoring case. */
    @SerialName("contains")
    CONTAINS,

    @SerialName("is_true")
    IS_TRUE,

    @SerialName("is_false")
    IS_FALSE,

    /** Any type: the extraction succeeded. */
    @SerialName("is_present")
    IS_PRESENT,
    ;

    /** True when this comparator can be used on a field of [type]. */
    fun appliesTo(type: RuleField.FieldType): Boolean = this in forFieldType(type)

    /** True when the condition needs a typed operand ([RuleCondition.ExtractedValueCondition.value]). */
    val needsValue: Boolean
        get() = this !in setOf(IS_TODAY, IS_TRUE, IS_FALSE, IS_PRESENT)

    companion object {
        /** The comparators a [RuleCondition.DetectedValueCondition] accepts, in display order. */
        val forDetectedValue: List<ValueComparator> =
            listOf(GREATER_THAN, GREATER_OR_EQUAL, LESS_THAN, LESS_OR_EQUAL, EQUALS, IS_PRESENT)

        /** The comparators offered for a field of [type], in display order. */
        fun forFieldType(type: RuleField.FieldType): List<ValueComparator> = when (type) {
            RuleField.FieldType.NUMBER, RuleField.FieldType.CURRENCY ->
                listOf(GREATER_THAN, GREATER_OR_EQUAL, LESS_THAN, LESS_OR_EQUAL, EQUALS, IS_PRESENT)
            RuleField.FieldType.DATE -> listOf(IS_TODAY, BEFORE, AFTER, ON, IS_PRESENT)
            RuleField.FieldType.STRING -> listOf(CONTAINS, EQUALS, IS_PRESENT)
            RuleField.FieldType.BOOLEAN -> listOf(IS_TRUE, IS_FALSE, IS_PRESENT)
        }
    }
}
