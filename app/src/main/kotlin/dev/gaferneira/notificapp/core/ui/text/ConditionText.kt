package dev.gaferneira.notificapp.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.ConditionCombinator
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.ValueComparator
import java.time.format.TextStyle

/**
 * Localized, human-readable labels for rule conditions. Shared by the rule editor and the rule
 * details screen; resolved at the UI layer so the domain layer stays free of Android resources.
 */
@Composable
internal fun MatchingCondition.displayName(): String = stringResource(
    when (this) {
        MatchingCondition.TEXT_CONTENT -> R.string.condition_field_text
        MatchingCondition.TITLE -> R.string.condition_field_title
        MatchingCondition.APP_NAME -> R.string.condition_field_app_name
        MatchingCondition.PACKAGE_NAME -> R.string.condition_field_package_name
        MatchingCondition.TITLE_OR_CONTENT -> R.string.condition_field_title_or_content
    },
)

/** Operator label; with [negate] the inverted phrasing ("does not contain"). */
@Composable
internal fun MatchingOperator.displayName(negate: Boolean = false): String = stringResource(
    when (this) {
        MatchingOperator.CONTAINS -> if (negate) R.string.condition_operator_not_contains else R.string.condition_operator_contains
        MatchingOperator.STARTS_WITH -> if (negate) R.string.condition_operator_not_starts_with else R.string.condition_operator_starts_with
        MatchingOperator.ENDS_WITH -> if (negate) R.string.condition_operator_not_ends_with else R.string.condition_operator_ends_with
        MatchingOperator.EQUALS -> if (negate) R.string.condition_operator_not_equals else R.string.condition_operator_equals
        MatchingOperator.CONTAINS_WORD -> if (negate) R.string.condition_operator_not_contains_word else R.string.condition_operator_contains_word
        MatchingOperator.REGEX_MATCH -> if (negate) R.string.condition_operator_not_regex_match else R.string.condition_operator_regex_match
    },
)

@Composable
internal fun ConditionCombinator.displayName(): String = stringResource(
    when (this) {
        ConditionCombinator.ALL -> R.string.condition_combinator_all
        ConditionCombinator.ANY -> R.string.condition_combinator_any
    },
)

/** One-line summary of a condition, in the app's current locale (day names follow it too). */
@Composable
internal fun RuleCondition.displayText(fieldNames: Map<String, String> = emptyMap()): String = when (this) {
    is RuleCondition.ContentMatchCondition -> contentSummary()
    is RuleCondition.ExtractedValueCondition -> extractedSummary(fieldNames[fieldId])
    is RuleCondition.DetectedValueCondition -> summary()
    is RuleCondition.DayOfWeekCondition -> if (days.isEmpty()) {
        stringResource(R.string.condition_days_none)
    } else {
        val locale = LocalConfiguration.current.locales[0]
        days.sortedBy { it.value }.joinToString(", ") { it.getDisplayName(TextStyle.FULL_STANDALONE, locale) }
    }
    is RuleCondition.NotificationKindCondition -> if (kinds.isEmpty()) {
        stringResource(R.string.condition_kinds_none)
    } else {
        val names = kinds.sorted().map { it.displayName() }
        stringResource(R.string.condition_kind_summary, names.joinToString(", "))
    }
    is RuleCondition.TimeRangeCondition -> stringResource(
        R.string.condition_time_range,
        start.hour,
        start.minute,
        end.hour,
        end.minute,
    )
    is RuleCondition.Group -> pluralStringResource(
        R.plurals.condition_group_summary,
        children.size,
        children.size,
        combinator.displayName(),
    )
}

@Composable
internal fun NotificationKind.displayName(): String = stringResource(
    when (this) {
        NotificationKind.MESSAGE -> R.string.notification_kind_message
        NotificationKind.CALL -> R.string.notification_kind_call
        NotificationKind.MISSED_CALL -> R.string.notification_kind_missed_call
        NotificationKind.EMAIL -> R.string.notification_kind_email
        NotificationKind.REMINDER -> R.string.notification_kind_reminder
        NotificationKind.EVENT -> R.string.notification_kind_event
        NotificationKind.ALARM -> R.string.notification_kind_alarm
        NotificationKind.PROMOTION -> R.string.notification_kind_promotion
        NotificationKind.SOCIAL -> R.string.notification_kind_social
        NotificationKind.NOT_SPECIFIED -> R.string.notification_kind_not_specified
    },
)

/** Label of a comparator in the picker and in summaries of non-numeric comparisons. */
@Composable
internal fun ValueComparator.displayName(): String = stringResource(
    when (this) {
        ValueComparator.GREATER_THAN -> R.string.value_comparator_greater_than
        ValueComparator.GREATER_OR_EQUAL -> R.string.value_comparator_greater_or_equal
        ValueComparator.LESS_THAN -> R.string.value_comparator_less_than
        ValueComparator.LESS_OR_EQUAL -> R.string.value_comparator_less_or_equal
        ValueComparator.EQUALS -> R.string.value_comparator_equals
        ValueComparator.IS_TODAY -> R.string.value_comparator_is_today
        ValueComparator.BEFORE -> R.string.value_comparator_before
        ValueComparator.AFTER -> R.string.value_comparator_after
        ValueComparator.ON -> R.string.value_comparator_on
        ValueComparator.CONTAINS -> R.string.value_comparator_contains
        ValueComparator.IS_TRUE -> R.string.value_comparator_is_true
        ValueComparator.IS_FALSE -> R.string.value_comparator_is_false
        ValueComparator.IS_PRESENT -> R.string.value_comparator_is_present
    },
)

/** `Amount > 500`, `Delivery is today`; a negated one reads `Not: Amount > 500`. A removed field shows a placeholder name. */
@Composable
private fun RuleCondition.ExtractedValueCondition.extractedSummary(fieldName: String?): String {
    val name = fieldName ?: stringResource(R.string.condition_extracted_missing_field)
    val comparatorText = when (comparator) {
        ValueComparator.GREATER_THAN -> stringResource(R.string.condition_symbol_gt)
        ValueComparator.GREATER_OR_EQUAL -> stringResource(R.string.condition_symbol_gte)
        ValueComparator.LESS_THAN -> stringResource(R.string.condition_symbol_lt)
        ValueComparator.LESS_OR_EQUAL -> stringResource(R.string.condition_symbol_lte)
        else -> comparator.displayName()
    }
    val plain = if (comparator.needsValue) {
        stringResource(R.string.condition_extracted_summary, name, comparatorText, value)
    } else {
        stringResource(R.string.condition_extracted_summary_no_value, name, comparatorText)
    }
    return if (negate) stringResource(R.string.condition_extracted_negated, plain) else plain
}

/**
 * `Text contains 'a'`, `Text contains 'a' or 'b'`, and for a negated list `Text does not contain any
 * of 'a', 'b'` (reads as "none of").
 */
@Composable
private fun RuleCondition.ContentMatchCondition.contentSummary(): String {
    val field = condition.displayName()
    val operatorText = operator.displayName(negate)
    if (values.size <= 1) {
        return stringResource(
            if (ignoreCase) R.string.condition_content_match else R.string.condition_content_match_case,
            field,
            operatorText,
            values.firstOrNull().orEmpty(),
        )
    }
    return if (negate) {
        val joined = "'" + values.joinToString(stringResource(R.string.condition_values_list_separator)) + "'"
        stringResource(
            if (ignoreCase) R.string.condition_content_match_none_of else R.string.condition_content_match_none_of_case,
            field,
            operatorText,
            joined,
        )
    } else {
        val joined = "'" + values.joinToString(stringResource(R.string.condition_values_or)) + "'"
        stringResource(
            if (ignoreCase) R.string.condition_content_match_any else R.string.condition_content_match_any_case,
            field,
            operatorText,
            joined,
        )
    }
}
