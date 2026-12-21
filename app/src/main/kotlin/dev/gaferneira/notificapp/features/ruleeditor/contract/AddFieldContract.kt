package dev.gaferneira.notificapp.features.ruleeditor.contract

import androidx.annotation.StringRes
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ExtractionSource
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import java.util.UUID

/**
 * MVI Contract for the Add Field screen.
 *
 * Screen for configuring a single extraction field with various methods.
 */
object AddFieldContract {

    /**
     * UI State for the add field screen.
     */
    data class UiState(
        /**
         * Id of the field being built. Fresh for a new field; set to the existing field's id when
         * editing, so saving keeps the same `rule_fields` row (and its extracted values).
         */
        val fieldId: String = UUID.randomUUID().toString(),
        /** Field name */
        val fieldName: String = "",
        /** Type of the field being built, chosen with the type picker (preselected when editing). */
        val fieldType: RuleField.FieldType = RuleField.FieldType.STRING,
        /**
         * Whether the user explicitly picked a type during this sheet session. While false,
         * choosing a smart extraction method suggests a matching type (amount -> CURRENCY, date -> DATE, number -> NUMBER, contains -> BOOLEAN).
         */
        val typeTouched: Boolean = false,
        /** Default unit text as typed (ISO code for CURRENCY, e.g. "km" for NUMBER); only meaningful for numeric types */
        val unit: String = "",
        /** Selected extraction method type */
        val selectedMethodType: MethodType = MethodType.TEXT_BETWEEN_ANCHORS,
        /** Which part of the notification the field extracts from (preselected when editing) */
        val source: ExtractionSource = ExtractionSource.CONTENT,
        /** Sample notification title; null when there is no sample notification */
        val sampleTitle: String? = null,
        /** Sample notification content; null when there is no sample notification */
        val sampleContent: String? = null,
        /** Sample text to test against: the sample notification's text for the chosen [source] */
        val sampleText: String = "",
        /** Tappable spans of [sampleText]: detected values (amounts, dates...) and plain words */
        val sampleTokens: List<SampleToken> = emptyList(),
        /** The token the user last tapped; null until a tap (and after the source changes) */
        val selectedToken: SampleToken? = null,
        /** Ways to extract [selectedToken], best first; each was verified against [sampleText] */
        val proposals: List<MethodProposal> = emptyList(),
        /** Preview extraction result */
        val previewResult: PreviewResult = PreviewResult.None,
        /** Whether currently loading/testing */
        val isTesting: Boolean = false,
        /** Error message */
        val error: UiText? = null,
        /** Validation errors by field */
        val validationErrors: Map<String, UiText> = emptyMap(),

        // Method-specific parameters
        /** Text between anchors: start anchor */
        val startAnchor: String = "",
        /** Text between anchors: end anchor */
        val endAnchor: String = "",

        /** Regex: pattern string */
        val regexPattern: String = "",
        /** Regex: capture group index */
        val captureGroup: Int = 1,

        /** Text after keyword: keyword */
        val afterKeyword: String = "",
        /** Text after keyword: max length */
        val afterKeywordMaxLength: Int? = null,

        /** Text before keyword: keyword */
        val beforeKeyword: String = "",

        /** Contains text: comma-separated terms as typed */
        val containsTerms: String = "",
        /** Whether text matching ignores case (the "Match case" switch is the inverse); used by contains text, anchors and keywords */
        val ignoreCase: Boolean = true,

        /**
         * How many candidates the smart method finds in [sampleText] (what "Which one" can address);
         * null when there is no sample text or the method has no occurrence choice
         */
        val occurrenceCandidateCount: Int? = null,

        /** Smart amount / date / number: which candidate to return (null = Auto, N >= 1 = Nth, -1 = last) */
        val occurrence: Int? = null,

        /** Line extraction: line number */
        val lineNumber: Int = 1,

        /** Split by delimiter: delimiter */
        val delimiter: String = ",",
        /** Split by delimiter: take index */
        val takeIndex: Int = 0,
    ) {
        /** Whether the "Which one" occurrence selector applies (smart amount, date, number and time) */
        val supportsOccurrence: Boolean
            get() = selectedMethodType == MethodType.SMART_AMOUNT ||
                selectedMethodType == MethodType.SMART_DATE ||
                selectedMethodType == MethodType.SMART_NUMBER ||
                selectedMethodType == MethodType.SMART_TIME

        /** Whether the optional Unit input applies to this field (NUMBER and CURRENCY only) */
        val supportsUnit: Boolean
            get() = fieldType == RuleField.FieldType.NUMBER || fieldType == RuleField.FieldType.CURRENCY

        /** Trimmed unit (uppercased for CURRENCY), null when blank or not applicable to the field type */
        private val normalizedUnit: String?
            get() = unit.trim().takeIf { supportsUnit && it.isNotEmpty() }
                ?.let { if (fieldType == RuleField.FieldType.CURRENCY) it.uppercase() else it }

        /** [containsTerms] split on commas, each trimmed, blanks dropped */
        val parsedTerms: List<String>
            get() = containsTerms.split(',').map { it.trim() }.filter { it.isNotEmpty() }

        /** Whether the form is valid */
        val isValid: Boolean
            get() = fieldName.isNotBlank() && validationErrors.isEmpty()

        /**
         * Whether all required fields for the current method are filled,
         * allowing preview extraction and highlighting.
         */
        val canPreview: Boolean
            get() = when (selectedMethodType) {
                MethodType.TEXT_BETWEEN_ANCHORS ->
                    startAnchor.isNotBlank() && endAnchor.isNotBlank()
                MethodType.REGEX ->
                    regexPattern.isNotBlank()
                MethodType.TEXT_AFTER_KEYWORD ->
                    afterKeyword.isNotBlank()
                MethodType.TEXT_BEFORE_KEYWORD ->
                    beforeKeyword.isNotBlank()
                MethodType.LINE_EXTRACTION -> true // Always has valid default
                MethodType.SPLIT_BY_DELIMITER -> true // Always has valid defaults
                MethodType.CONTAINS_TEXT ->
                    parsedTerms.isNotEmpty()
                MethodType.SMART_AMOUNT,
                MethodType.SMART_DATE,
                MethodType.SMART_NUMBER,
                MethodType.SMART_TIME,
                MethodType.SMART_CODE,
                -> true // No required input fields
            }

        /** Build ExtractionMethod from current parameters */
        val extractionMethod: ExtractionMethod
            get() = when (selectedMethodType) {
                MethodType.TEXT_BETWEEN_ANCHORS -> ExtractionMethod.TextBetweenAnchors(
                    startAnchor = startAnchor,
                    endAnchor = endAnchor,
                    ignoreCase = ignoreCase,
                )
                MethodType.REGEX -> ExtractionMethod.RegexPattern(
                    pattern = regexPattern,
                    captureGroup = captureGroup.coerceAtLeast(0),
                )
                MethodType.TEXT_AFTER_KEYWORD -> ExtractionMethod.TextAfterKeyword(
                    keyword = afterKeyword,
                    maxLength = afterKeywordMaxLength,
                    ignoreCase = ignoreCase,
                )
                MethodType.TEXT_BEFORE_KEYWORD -> ExtractionMethod.TextBeforeKeyword(
                    keyword = beforeKeyword,
                    ignoreCase = ignoreCase,
                )
                MethodType.LINE_EXTRACTION -> ExtractionMethod.LineExtraction(
                    lineNumber = lineNumber.coerceAtLeast(1),
                )
                MethodType.SPLIT_BY_DELIMITER -> ExtractionMethod.SplitByDelimiter(
                    delimiter = delimiter,
                    takeIndex = takeIndex.coerceAtLeast(0),
                )
                MethodType.CONTAINS_TEXT -> ExtractionMethod.ContainsText(
                    terms = parsedTerms,
                    ignoreCase = ignoreCase,
                )
                MethodType.SMART_AMOUNT -> ExtractionMethod.SmartAmountDetection(occurrence)
                MethodType.SMART_DATE -> ExtractionMethod.SmartDateDetection(occurrence)
                MethodType.SMART_NUMBER -> ExtractionMethod.SmartNumberDetection(occurrence)
                MethodType.SMART_TIME -> ExtractionMethod.SmartTimeDetection(occurrence)
                MethodType.SMART_CODE -> ExtractionMethod.SmartCodeDetection
            }

        /** Build RuleField from current state */
        val extractionField: RuleField
            get() = RuleField(
                id = fieldId,
                name = fieldName.trim(),
                fieldType = fieldType,
                method = extractionMethod,
                isRequired = false,
                defaultUnit = normalizedUnit,
                source = source,
            )
    }

    /**
     * Available extraction method types.
     */
    enum class MethodType(@StringRes val displayNameRes: Int, @StringRes val descriptionRes: Int) {
        TEXT_BETWEEN_ANCHORS(R.string.method_text_between_anchors, R.string.method_text_between_anchors_desc),
        REGEX(R.string.method_regex, R.string.method_regex_desc),
        TEXT_AFTER_KEYWORD(R.string.method_text_after_keyword, R.string.method_text_after_keyword_desc),
        TEXT_BEFORE_KEYWORD(R.string.method_text_before_keyword, R.string.method_text_before_keyword_desc),
        LINE_EXTRACTION(R.string.method_line_extraction, R.string.method_line_extraction_desc),
        SPLIT_BY_DELIMITER(R.string.method_split_by_delimiter, R.string.method_split_by_delimiter_desc),
        CONTAINS_TEXT(R.string.method_contains_text, R.string.method_contains_text_desc),
        SMART_AMOUNT(R.string.method_smart_amount, R.string.method_smart_amount_desc),
        SMART_DATE(R.string.method_smart_date, R.string.method_smart_date_desc),
        SMART_NUMBER(R.string.method_smart_number, R.string.method_smart_number_desc),
        SMART_TIME(R.string.method_smart_time, R.string.method_smart_time_desc),
        SMART_CODE(R.string.method_smart_code, R.string.method_smart_code_desc),
        ;

        companion object {
            /** The type that edits [method]. */
            fun of(method: ExtractionMethod): MethodType = when (method) {
                is ExtractionMethod.TextBetweenAnchors -> TEXT_BETWEEN_ANCHORS
                is ExtractionMethod.RegexPattern -> REGEX
                is ExtractionMethod.TextAfterKeyword -> TEXT_AFTER_KEYWORD
                is ExtractionMethod.TextBeforeKeyword -> TEXT_BEFORE_KEYWORD
                is ExtractionMethod.LineExtraction -> LINE_EXTRACTION
                is ExtractionMethod.SplitByDelimiter -> SPLIT_BY_DELIMITER
                is ExtractionMethod.ContainsText -> CONTAINS_TEXT
                is ExtractionMethod.SmartAmountDetection -> SMART_AMOUNT
                is ExtractionMethod.SmartDateDetection -> SMART_DATE
                is ExtractionMethod.SmartNumberDetection -> SMART_NUMBER
                is ExtractionMethod.SmartTimeDetection -> SMART_TIME
                is ExtractionMethod.SmartCodeDetection -> SMART_CODE
            }

            /** Methods that detect the value on their own, in dropdown order. */
            val AUTOMATIC = listOf(SMART_AMOUNT, SMART_DATE, SMART_TIME, SMART_NUMBER, SMART_CODE, CONTAINS_TEXT)

            /** Methods the user configures by hand, in dropdown order. */
            val MANUAL = listOf(
                TEXT_BETWEEN_ANCHORS,
                TEXT_AFTER_KEYWORD,
                TEXT_BEFORE_KEYWORD,
                LINE_EXTRACTION,
                SPLIT_BY_DELIMITER,
                REGEX,
            )
        }
    }

    /** A tappable span of the sample; [start] is inclusive and [end] exclusive. */
    data class SampleToken(val start: Int, val end: Int, val text: String, val isDetected: Boolean)

    /** One way to extract the tapped value: a complete [method] plus the field type that suits it. */
    data class MethodProposal(val method: ExtractionMethod, val fieldType: RuleField.FieldType)

    /**
     * Preview extraction result.
     */
    sealed class PreviewResult {
        data object None : PreviewResult()
        data class Success(
            val value: String,
            val startIndex: Int = -1,
            val endIndex: Int = -1,
        ) : PreviewResult() {
            val hasPosition: Boolean get() = startIndex >= 0 && endIndex > startIndex
        }
        data class Failure(val reason: UiText) : PreviewResult()
    }

    /**
     * UI Events from user interactions.
     */
    sealed class UiEvent {
        /** Initialize with sample text */
        data class Initialize(val field: RuleField?, val notification: Notification?) : UiEvent()

        /** Update field name */
        data class OnFieldNameChange(val name: String) : UiEvent()

        /** Select the field's type */
        data class OnFieldTypeChange(val type: RuleField.FieldType) : UiEvent()

        /** Select which part of the notification the field extracts from */
        data class OnSourceChange(val source: ExtractionSource) : UiEvent()

        /** Update the optional default unit (NUMBER/CURRENCY fields) */
        data class OnUnitChange(val unit: String) : UiEvent()

        /** The user tapped a value in the sample: apply the best proposal for it */
        data class OnSampleTokenSelected(val token: SampleToken) : UiEvent()

        /** Switch to another proposal for the tapped value (index into [UiState.proposals]) */
        data class OnProposalSelected(val index: Int) : UiEvent()

        /** Select extraction method type */
        data class OnMethodTypeChange(val type: MethodType) : UiEvent()

        // Text between anchors events
        data class OnStartAnchorChange(val anchor: String) : UiEvent()
        data class OnEndAnchorChange(val anchor: String) : UiEvent()

        // Regex events
        data class OnRegexPatternChange(val pattern: String) : UiEvent()
        data class OnCaptureGroupChange(val group: Int) : UiEvent()

        // Text after keyword events
        data class OnAfterKeywordChange(val keyword: String) : UiEvent()
        data class OnAfterKeywordMaxLengthChange(val maxLength: Int?) : UiEvent()

        // Text before keyword events
        data class OnBeforeKeywordChange(val keyword: String) : UiEvent()

        // Contains text events
        data class OnContainsTermsChange(val terms: String) : UiEvent()
        data class OnIgnoreCaseChange(val ignoreCase: Boolean) : UiEvent()

        // Smart detection events
        data class OnOccurrenceChange(val occurrence: Int?) : UiEvent()

        // Line extraction events
        data class OnLineNumberChange(val line: Int) : UiEvent()

        // Split by delimiter events
        data class OnDelimiterChange(val delimiter: String) : UiEvent()
        data class OnTakeIndexChange(val index: Int) : UiEvent()

        /** Preview extraction with current settings */
        data object OnPreviewClicked : UiEvent()

        /** Save the field and return */
        data object OnSaveClicked : UiEvent()

        /** Cancel and return */
        data object OnCancelClicked : UiEvent()

        /** The sheet was dismissed without saving (swipe, back or cancel); the next [Initialize] starts from scratch. */
        data object OnSheetDismissed : UiEvent()

        /** Dismiss error */
        data object OnDismissError : UiEvent()
    }

    /**
     * One-time effects for navigation and actions.
     */
    sealed class UiEffect {
        /** Return with the created field */
        data class ReturnWithField(val field: RuleField) : UiEffect()

        /** Cancel and return without field */
        data object CancelAndReturn : UiEffect()

        /** Show error message */
        data class ShowError(val message: UiText) : UiEffect()
    }
}
