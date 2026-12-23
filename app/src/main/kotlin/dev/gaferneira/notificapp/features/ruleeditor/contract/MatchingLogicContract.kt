package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import java.time.DayOfWeek
import java.time.LocalTime

/**
 * MVI Contract for the MatchingLogicBottomSheet.
 *
 * Manages the state for creating and editing matching conditions (WHEN logic), across the editable
 * [RuleCondition] families.
 */
object MatchingLogicContract {

    /**
     * Which [RuleCondition] family the sheet is currently configuring.
     */
    enum class ConditionType {
        CONTENT,

        /** What the posting app says the notification is (message, call, promotion...). */
        NOTIFICATION_KIND,
        DAY_OF_WEEK,
        TIME_RANGE,

        /** A condition on a value the rule extracts (needs Extract data fields). */
        EXTRACTED_VALUE,

        /** A condition on a number or amount found in the notification text (needs nothing else). */
        DETECTED_VALUE,
    }

    /**
     * What the sheet shows for the detected value being edited on the sample notification: where
     * the detector finds candidates (to underline) and the value the condition would compare.
     * Spans are `start until end` indexes into the sample's title and content.
     */
    data class DetectedSample(
        val titleSpans: List<IntRange> = emptyList(),
        val contentSpans: List<IntRange> = emptyList(),
        /** The value read, e.g. `612.40 EUR`; null when nothing was detected. */
        val comparedText: String? = null,
    ) {
        /** How many candidates the "Which one" picker can address: texts are evaluated separately, so the larger side. */
        val candidateCount: Int get() = maxOf(titleSpans.size, contentSpans.size)
    }

    /** Outcome of running the condition being edited on the sample notification. */
    enum class MatchPreview {
        MATCHES,
        DOES_NOT_MATCH,
    }

    /**
     * UI State for the matching logic bottom sheet.
     */
    data class UiState(
        /** Current mode: adding new or editing existing */
        val mode: Mode = Mode.ADD,
        /** Which condition family is being configured */
        val conditionType: ConditionType = ConditionType.CONTENT,
        /** Matching condition (what to match against) - CONTENT family only */
        val matchingCondition: MatchingCondition = MatchingCondition.TITLE_OR_CONTENT,
        /** Matching operator (how to match) - CONTENT family only */
        val matchingOperator: MatchingOperator = MatchingOperator.CONTAINS_WORD,
        /** Values entered so far (any of them matches) - CONTENT family only */
        val matchingValues: List<String> = emptyList(),
        /** Text being typed, not yet added to [matchingValues] - CONTENT family only */
        val matchingValue: String = "",
        /** Case-insensitive matching (the "Match case" switch is the inverse) - CONTENT family only */
        val matchingIgnoreCase: Boolean = true,
        /** Inverts the match ("does not contain"...); picked together with the operator - CONTENT family only */
        val matchingNegate: Boolean = false,
        /** Selected kinds - NOTIFICATION_KIND family only */
        val selectedKinds: Set<NotificationKind> = emptySet(),
        /** Selected days - DAY_OF_WEEK family only */
        val selectedDays: Set<DayOfWeek> = emptySet(),
        /** Range start - TIME_RANGE family only */
        val startTime: LocalTime = LocalTime.of(9, 0),
        /** Range end - TIME_RANGE family only */
        val endTime: LocalTime = LocalTime.of(17, 0),
        /** Fields of the rule's Extract data action a condition can refer to - EXTRACTED_VALUE family only */
        val availableFields: List<RuleField> = emptyList(),
        /** Id of the field being compared - EXTRACTED_VALUE family only */
        val extractedFieldId: String? = null,
        /** How the field's value is compared - EXTRACTED_VALUE family only */
        val extractedComparator: ValueComparator? = null,
        /** Operand text: a number, an ISO date or text, per the comparator - EXTRACTED_VALUE family only */
        val extractedValue: String = "",
        /** Inverts the comparison - EXTRACTED_VALUE family only */
        val extractedNegate: Boolean = false,
        /** What to detect - DETECTED_VALUE family only */
        val detectedDetector: ValueDetector = ValueDetector.AMOUNT,
        /** Where to look: TITLE, TEXT_CONTENT or TITLE_OR_CONTENT - DETECTED_VALUE family only */
        val detectedSource: MatchingCondition = MatchingCondition.TITLE_OR_CONTENT,
        /** How the detected value is compared - DETECTED_VALUE family only */
        val detectedComparator: ValueComparator = ValueComparator.GREATER_THAN,
        /** Operand as typed in the device's notation (`12,5` and `12.5` both work) - DETECTED_VALUE family only */
        val detectedValue: String = "",
        /** Optional currency/unit the value must carry - DETECTED_VALUE family only */
        val detectedUnit: String = "",
        /** Which candidate: null = Auto, N >= 1 the Nth, -1 the last - DETECTED_VALUE family only */
        val detectedOccurrence: Int? = null,
        /** Inverts the comparison - DETECTED_VALUE family only */
        val detectedNegate: Boolean = false,
        /** Candidates and compared value on [sampleNotification]; null without a sample or outside DETECTED_VALUE */
        val detectedSample: DetectedSample? = null,
        /** The notification the rule is being built from, if any; enables [matchPreview] */
        val sampleNotification: Notification? = null,
        /** Whether the condition as currently filled in matches [sampleNotification]; null when there is no sample or the condition is incomplete or invalid */
        val matchPreview: MatchPreview? = null,
        /** Validation error message, if any */
        val validationError: UiText? = null,
    ) {
        /** The field [extractedFieldId] refers to, or null when none is picked or it no longer exists. */
        val extractedField: RuleField?
            get() = availableFields.firstOrNull { it.id == extractedFieldId }

        enum class Mode {
            ADD,
            EDIT,
        }
    }

    /**
     * UI Events from user interactions.
     */
    sealed class UiEvent {
        /** Initialize the sheet for editing an existing condition */
        data class InitForEdit(val condition: RuleCondition) : UiEvent()

        /** The sample notification became known, changed or went away */
        data class OnSampleNotificationChange(val notification: Notification?) : UiEvent()

        /** Switch which condition family is being configured */
        data class OnConditionTypeChange(val type: ConditionType) : UiEvent()

        /** Update matching condition */
        data class OnMatchingConditionChange(val condition: MatchingCondition) : UiEvent()

        /** Update matching operator; [negate] picks its "does not ..." twin */
        data class OnMatchingOperatorChange(val operator: MatchingOperator, val negate: Boolean = false) : UiEvent()

        /** Update the text being typed */
        data class OnMatchingValueChange(val value: String) : UiEvent()

        /** Add the text being typed to the values (Enter / add button) */
        data object OnAddMatchingValue : UiEvent()

        /** Remove the value at [index] */
        data class OnRemoveMatchingValue(val index: Int) : UiEvent()

        /** Update case sensitivity (true = ignore case) */
        data class OnIgnoreCaseChange(val ignoreCase: Boolean) : UiEvent()

        /** The rule's extracted fields changed (or became known) */
        data class OnAvailableFieldsChange(val fields: List<RuleField>) : UiEvent()

        /** Pick the extracted field to compare */
        data class OnExtractedFieldChange(val fieldId: String) : UiEvent()

        /** Pick how the extracted value is compared */
        data class OnExtractedComparatorChange(val comparator: ValueComparator) : UiEvent()

        /** Update the operand text (number, ISO date or text) */
        data class OnExtractedValueChange(val value: String) : UiEvent()

        /** Update whether the extracted-value comparison is inverted */
        data class OnExtractedNegateChange(val negate: Boolean) : UiEvent()

        /** Pick what to detect (amount or number) */
        data class OnDetectedDetectorChange(val detector: ValueDetector) : UiEvent()

        /** Pick where to look (title, content, both) */
        data class OnDetectedSourceChange(val source: MatchingCondition) : UiEvent()

        /** Pick how the detected value is compared */
        data class OnDetectedComparatorChange(val comparator: ValueComparator) : UiEvent()

        /** Update the operand text, in the device's notation */
        data class OnDetectedValueChange(val value: String) : UiEvent()

        /** Update the optional currency/unit filter */
        data class OnDetectedUnitChange(val unit: String) : UiEvent()

        /** Pick which candidate to compare: null = Auto, N >= 1 the Nth, -1 the last */
        data class OnDetectedOccurrenceChange(val occurrence: Int?) : UiEvent()

        /** Update whether the detected value comparison is inverted */
        data class OnDetectedNegateChange(val negate: Boolean) : UiEvent()

        /** Toggle a kind of notification on/off in the selected set */
        data class OnKindToggled(val kind: NotificationKind) : UiEvent()

        /** Toggle a day of week on/off in the selected set */
        data class OnDayToggled(val day: DayOfWeek) : UiEvent()

        /** Update the time range's start */
        data class OnStartTimeChange(val time: LocalTime) : UiEvent()

        /** Update the time range's end */
        data class OnEndTimeChange(val time: LocalTime) : UiEvent()

        /** Clear validation error */
        data object OnClearError : UiEvent()

        /** Confirm and create/update condition */
        data object OnConfirm : UiEvent()

        /** Dismiss without saving */
        data object OnDismiss : UiEvent()
    }

    /**
     * One-time effects to communicate with the parent.
     */
    sealed class UiEffect {
        /** New condition created */
        data class ConditionCreated(val condition: RuleCondition) : UiEffect()

        /** Existing condition updated */
        data class ConditionUpdated(val conditionId: String, val condition: RuleCondition) : UiEffect()

        /** Dismiss the sheet */
        data object Dismiss : UiEffect()

        /** Show error message */
        data class ShowError(val message: UiText) : UiEffect()
    }
}
