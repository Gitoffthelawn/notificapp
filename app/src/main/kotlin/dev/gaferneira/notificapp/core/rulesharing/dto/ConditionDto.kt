package dev.gaferneira.notificapp.core.rulesharing.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Wire *and* storage representation of the `RuleCondition` domain model.
 * `@SerialName`-discriminated sealed hierarchy, mirroring [ExtractionMethodDto]. [ContentMatch]'s
 * [ContentMatch.condition]/[ContentMatch.operator] cross the wire as raw strings rather than the
 * domain enums, so `RuleWireMapper` controls exactly how an unrecognized value is handled
 * (currently: fail the import - a rule that can't evaluate its conditions is meaningless) instead
 * of kotlinx's default enum-decoding behavior.
 *
 * [Group] is the recursive nested-condition-group variant: additive to the wire format, so
 * `RULE_EXPORT_SCHEMA_VERSION` does not need to change to introduce it. `RuleWireMapper` enforces
 * `MAX_CONDITION_DEPTH` on import so a hand-crafted file with deeply nested groups can't be used
 * as a stack-overflow DoS on decode.
 */
@Serializable
sealed class ConditionDto {
    abstract val id: String

    @Serializable
    @SerialName("content_match")
    data class ContentMatch(
        @SerialName("id") override val id: String,
        @SerialName("condition") val condition: String,
        @SerialName("operator") val operator: String,
        /** The texts to match (any of them). */
        @SerialName("values") val values: List<String> = emptyList(),
        /** Absent means case-insensitive. */
        @SerialName("ignoreCase") val ignoreCase: Boolean = true,
        /** Inverts the match ("does not contain"...). Absent means `false`. */
        @SerialName("negate") val negate: Boolean = false,
    ) : ConditionDto()

    @Serializable
    @SerialName("extracted_value")
    data class ExtractedValue(
        @SerialName("id") override val id: String,
        /** Id of a field of the rule's `save_data` action. */
        @SerialName("fieldId") val fieldId: String,
        /** Wire: snake_case name of a `ValueComparator` (e.g. `greater_than`). */
        @SerialName("comparator") val comparator: String,
        @SerialName("value") val value: String = "",
        @SerialName("negate") val negate: Boolean = false,
    ) : ConditionDto()

    @Serializable
    @SerialName("detected_value")
    data class DetectedValue(
        @SerialName("id") override val id: String,
        /** Wire: snake_case name of a `ValueDetector` (`amount`, `number`). */
        @SerialName("detector") val detector: String,
        /** Wire: snake_case name of a `MatchingCondition` (`title`, `text_content`, `title_or_content`). */
        @SerialName("source") val source: String,
        /** Absent/null = Auto, N >= 1 the Nth candidate, -1 the last. */
        @SerialName("occurrence") val occurrence: Int? = null,
        /** Wire: snake_case name of a `ValueComparator` (`greater_than`..`is_present`). */
        @SerialName("comparator") val comparator: String,
        @SerialName("value") val value: String = "",
        /** Optional canonical unit the detected value must carry. */
        @SerialName("unit") val unit: String? = null,
        @SerialName("negate") val negate: Boolean = false,
    ) : ConditionDto()

    @Serializable
    @SerialName("notification_kind")
    data class NotificationKind(
        @SerialName("id") override val id: String,
        /** snake_case names of a `NotificationKind` (`message`..`not_specified`). */
        @SerialName("kinds") val kinds: List<String>,
    ) : ConditionDto()

    @Serializable
    @SerialName("day_of_week")
    data class DayOfWeek(
        @SerialName("id") override val id: String,
        /** ISO day names, e.g. `MONDAY`..`SUNDAY`. */
        @SerialName("days") val days: List<String>,
    ) : ConditionDto()

    @Serializable
    @SerialName("time_range")
    data class TimeRange(
        @SerialName("id") override val id: String,
        /** `HH:mm` formatted local time. */
        @SerialName("start") val start: String,
        /** `HH:mm` formatted local time. */
        @SerialName("end") val end: String,
    ) : ConditionDto()

    @Serializable
    @SerialName("group")
    data class Group(
        @SerialName("id") override val id: String,
        /** `ALL` or `ANY` - see [dev.gaferneira.notificapp.domain.model.ConditionCombinator]. */
        @SerialName("combinator") val combinator: String,
        @SerialName("children") val children: List<ConditionDto>,
    ) : ConditionDto()
}
