package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.extraction.ExtractionProposer
import dev.gaferneira.notificapp.core.extraction.FieldExtractor
import dev.gaferneira.notificapp.core.extraction.UserRegex
import dev.gaferneira.notificapp.core.extraction.extractionText
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.core.ui.text.toUiText
import dev.gaferneira.notificapp.domain.model.ExtractionSource
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.AddFieldContract.UiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for the Add Field screen.
 *
 * Manages extraction field configuration with various method types
 * and real-time preview of extraction results.
 */
@HiltViewModel
class AddFieldViewModel @Inject constructor(
    @Dispatcher(DispatcherType.Default) private val defaultDispatcher: CoroutineDispatcher,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    /** Last applied [UiEvent.Initialize]; a repeat (e.g. after rotation) must not reset edits. */
    private var lastInitialization: UiEvent.Initialize? = null

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event.field, event.notification)
            is UiEvent.OnFieldNameChange -> updateFieldName(event.name)
            is UiEvent.OnFieldTypeChange -> {
                setState { copy(fieldType = event.type, typeTouched = true) }
                previewExtraction()
            }
            is UiEvent.OnSourceChange -> updateSource(event.source)
            is UiEvent.OnUnitChange -> setState { copy(unit = event.unit) }
            is UiEvent.OnMethodTypeChange -> updateMethodType(event.type)
            is UiEvent.OnSampleTokenSelected -> selectToken(event.token)
            is UiEvent.OnProposalSelected -> uiState.value.proposals.getOrNull(event.index)?.let(::applyProposal)
            is UiEvent.OnStartAnchorChange -> updateStartAnchor(event.anchor)
            is UiEvent.OnEndAnchorChange -> updateEndAnchor(event.anchor)
            is UiEvent.OnRegexPatternChange -> updateRegexPattern(event.pattern)
            is UiEvent.OnCaptureGroupChange -> updateCaptureGroup(event.group)
            is UiEvent.OnAfterKeywordChange -> updateAfterKeyword(event.keyword)
            is UiEvent.OnAfterKeywordMaxLengthChange -> updateAfterKeywordMaxLength(event.maxLength)
            is UiEvent.OnBeforeKeywordChange -> updateBeforeKeyword(event.keyword)
            is UiEvent.OnContainsTermsChange -> {
                setState { copy(containsTerms = event.terms, validationErrors = validationErrors - "containsTerms") }
                previewExtraction()
            }
            is UiEvent.OnIgnoreCaseChange -> {
                setState { copy(ignoreCase = event.ignoreCase) }
                previewExtraction()
            }
            is UiEvent.OnOccurrenceChange -> {
                setState { copy(occurrence = event.occurrence) }
                previewExtraction()
            }
            is UiEvent.OnLineNumberChange -> updateLineNumber(event.line)
            is UiEvent.OnDelimiterChange -> updateDelimiter(event.delimiter)
            is UiEvent.OnTakeIndexChange -> updateTakeIndex(event.index)
            is UiEvent.OnPreviewClicked -> previewExtraction()
            is UiEvent.OnSaveClicked -> saveField()
            is UiEvent.OnCancelClicked -> {
                lastInitialization = null
                sendEffect(UiEffect.CancelAndReturn)
            }
            is UiEvent.OnSheetDismissed -> lastInitialization = null
            is UiEvent.OnDismissError -> dismissError()
        }
        refreshCandidateCount()
    }

    /** Re-counts the smart detector's candidates in the sample, so the "Which one" chips can be limited to what exists. */
    private fun refreshCandidateCount() {
        val state = uiState.value
        val count = if (state.supportsOccurrence && state.sampleText.isNotEmpty()) {
            FieldExtractor.candidateCount(state.sampleText, state.extractionMethod)
        } else {
            null
        }
        if (count != state.occurrenceCandidateCount) setState { copy(occurrenceCandidateCount = count) }
    }

    private fun initialize(field: RuleField?, notification: Notification?) {
        val key = UiEvent.Initialize(field, notification)
        if (lastInitialization == key) return
        lastInitialization = key
        val source = field?.source ?: ExtractionSource.CONTENT
        val sampleTitle = notification?.title
        val sampleContent = notification?.content
        // Same function the runtime uses, so the preview sees exactly what a real run sees.
        val sampleText = extractionText(sampleTitle, sampleContent, source)

        if (field != null) {
            // Populate from existing field
            val methodType = mapMethodToType(field.method)
            setState {
                copy(
                    fieldId = field.id,
                    fieldName = field.name,
                    fieldType = field.fieldType,
                    // "Touched" is per sheet session: editing alone must not pin the type, or a
                    // field stuck on Text could never follow a newly chosen smart method.
                    typeTouched = false,
                    source = source,
                    sampleTitle = sampleTitle,
                    sampleContent = sampleContent,
                    unit = field.defaultUnit.orEmpty(),
                    selectedMethodType = methodType,
                    sampleText = sampleText,
                    sampleTokens = sampleTokens(sampleText),
                    selectedToken = null,
                    proposals = emptyList(),
                    // Populate method-specific fields based on type
                    startAnchor = when (val m = field.method) {
                        is ExtractionMethod.TextBetweenAnchors -> m.startAnchor
                        else -> ""
                    },
                    endAnchor = when (val m = field.method) {
                        is ExtractionMethod.TextBetweenAnchors -> m.endAnchor
                        else -> ""
                    },
                    regexPattern = when (val m = field.method) {
                        is ExtractionMethod.RegexPattern -> m.pattern
                        else -> ""
                    },
                    captureGroup = when (val m = field.method) {
                        is ExtractionMethod.RegexPattern -> m.captureGroup
                        else -> 1
                    },
                    afterKeyword = when (val m = field.method) {
                        is ExtractionMethod.TextAfterKeyword -> m.keyword
                        else -> ""
                    },
                    afterKeywordMaxLength = when (val m = field.method) {
                        is ExtractionMethod.TextAfterKeyword -> m.maxLength
                        else -> null
                    },
                    beforeKeyword = when (val m = field.method) {
                        is ExtractionMethod.TextBeforeKeyword -> m.keyword
                        else -> ""
                    },
                    containsTerms = (field.method as? ExtractionMethod.ContainsText)?.terms?.joinToString(", ").orEmpty(),
                    ignoreCase = when (val m = field.method) {
                        is ExtractionMethod.ContainsText -> m.ignoreCase
                        is ExtractionMethod.TextBetweenAnchors -> m.ignoreCase
                        is ExtractionMethod.TextAfterKeyword -> m.ignoreCase
                        is ExtractionMethod.TextBeforeKeyword -> m.ignoreCase
                        else -> true
                    },
                    occurrence = when (val m = field.method) {
                        is ExtractionMethod.SmartAmountDetection -> m.occurrence
                        is ExtractionMethod.SmartDateDetection -> m.occurrence
                        is ExtractionMethod.SmartNumberDetection -> m.occurrence
                        is ExtractionMethod.SmartTimeDetection -> m.occurrence
                        else -> null
                    },
                    lineNumber = when (val m = field.method) {
                        is ExtractionMethod.LineExtraction -> m.lineNumber
                        else -> 1
                    },
                    delimiter = when (val m = field.method) {
                        is ExtractionMethod.SplitByDelimiter -> m.delimiter
                        else -> ","
                    },
                    takeIndex = when (val m = field.method) {
                        is ExtractionMethod.SplitByDelimiter -> m.takeIndex
                        else -> 0
                    },
                    // Clear any previous errors and preview
                    validationErrors = emptyMap(),
                    error = null,
                    previewResult = AddFieldContract.PreviewResult.None,
                )
            }
        } else {
            // Reset to default state for new field
            setState {
                copy(
                    fieldName = "",
                    fieldType = RuleField.FieldType.STRING,
                    typeTouched = false,
                    source = source,
                    sampleTitle = sampleTitle,
                    sampleContent = sampleContent,
                    unit = "",
                    selectedMethodType = AddFieldContract.MethodType.TEXT_BETWEEN_ANCHORS,
                    sampleText = sampleText,
                    sampleTokens = sampleTokens(sampleText),
                    selectedToken = null,
                    proposals = emptyList(),
                    startAnchor = "",
                    endAnchor = "",
                    regexPattern = "",
                    captureGroup = 1,
                    afterKeyword = "",
                    afterKeywordMaxLength = null,
                    beforeKeyword = "",
                    containsTerms = "",
                    ignoreCase = true,
                    occurrence = null,
                    lineNumber = 1,
                    delimiter = ",",
                    takeIndex = 0,
                    validationErrors = emptyMap(),
                    error = null,
                    previewResult = AddFieldContract.PreviewResult.None,
                )
            }
        }

        // Auto-preview if we have sample text and can preview
        if (sampleText.isNotEmpty()) {
            previewExtraction()
        }
    }

    private fun mapMethodToType(method: ExtractionMethod): AddFieldContract.MethodType = AddFieldContract.MethodType.of(method)

    private fun updateSource(source: ExtractionSource) {
        setState {
            val text = extractionText(sampleTitle, sampleContent, source)
            copy(
                source = source,
                sampleText = text,
                sampleTokens = sampleTokens(text),
                selectedToken = null,
                proposals = emptyList(),
            )
        }
        previewExtraction()
    }

    private fun updateFieldName(name: String) {
        setState {
            copy(
                fieldName = name,
                validationErrors = validationErrors - "fieldName",
            )
        }
    }

    private fun updateMethodType(type: AddFieldContract.MethodType) {
        setState {
            copy(
                selectedMethodType = type,
                selectedToken = null,
                proposals = emptyList(),
                // Until the user picks a type in this session, follow the method (amount -> CURRENCY, date -> DATE, number -> NUMBER, contains -> BOOLEAN)
                fieldType = if (typeTouched) fieldType else suggestedFieldType(type) ?: fieldType,
            )
        }
        // Auto-preview with new method
        previewExtraction()
    }

    private fun sampleTokens(text: String): List<AddFieldContract.SampleToken> = ExtractionProposer.tokens(text).map {
        AddFieldContract.SampleToken(
            start = it.range.first,
            end = it.range.last + 1,
            text = it.text,
            isDetected = it.kind != ExtractionProposer.TokenKind.WORD,
        )
    }

    /** Tap-to-select: lists verified ways to extract [token] and applies the best one. */
    private fun selectToken(token: AddFieldContract.SampleToken) {
        val proposals = ExtractionProposer.propose(uiState.value.sampleText, token.start until token.end)
            .map { AddFieldContract.MethodProposal(it.method, it.fieldType) }
        setState { copy(selectedToken = token, proposals = proposals) }
        proposals.firstOrNull()?.let(::applyProposal)
    }

    private fun applyProposal(proposal: AddFieldContract.MethodProposal) {
        setState {
            withMethod(proposal.method).copy(
                // The type follows the proposal until the user picks one in this session
                fieldType = if (typeTouched) fieldType else proposal.fieldType,
            )
        }
        previewExtraction()
    }

    /** Loads [method] into the method-specific parameters, resetting the others to their defaults. */
    private fun UiState.withMethod(method: ExtractionMethod): UiState {
        val base = copy(
            selectedMethodType = mapMethodToType(method),
            startAnchor = "",
            endAnchor = "",
            regexPattern = "",
            captureGroup = 1,
            afterKeyword = "",
            afterKeywordMaxLength = null,
            beforeKeyword = "",
            containsTerms = "",
            ignoreCase = true,
            occurrence = null,
            lineNumber = 1,
            delimiter = ",",
            takeIndex = 0,
        )
        return when (method) {
            is ExtractionMethod.TextBetweenAnchors -> base.copy(startAnchor = method.startAnchor, endAnchor = method.endAnchor, ignoreCase = method.ignoreCase)
            is ExtractionMethod.RegexPattern -> base.copy(regexPattern = method.pattern, captureGroup = method.captureGroup)
            is ExtractionMethod.TextAfterKeyword -> base.copy(afterKeyword = method.keyword, afterKeywordMaxLength = method.maxLength, ignoreCase = method.ignoreCase)
            is ExtractionMethod.TextBeforeKeyword -> base.copy(beforeKeyword = method.keyword, ignoreCase = method.ignoreCase)
            is ExtractionMethod.LineExtraction -> base.copy(lineNumber = method.lineNumber)
            is ExtractionMethod.SplitByDelimiter -> base.copy(delimiter = method.delimiter, takeIndex = method.takeIndex)
            is ExtractionMethod.ContainsText -> base.copy(containsTerms = method.terms.joinToString(", "), ignoreCase = method.ignoreCase)
            is ExtractionMethod.SmartAmountDetection -> base.copy(occurrence = method.occurrence)
            is ExtractionMethod.SmartDateDetection -> base.copy(occurrence = method.occurrence)
            is ExtractionMethod.SmartNumberDetection -> base.copy(occurrence = method.occurrence)
            is ExtractionMethod.SmartTimeDetection -> base.copy(occurrence = method.occurrence)
            is ExtractionMethod.SmartCodeDetection -> base
        }
    }

    private fun suggestedFieldType(type: AddFieldContract.MethodType): RuleField.FieldType? = when (type) {
        AddFieldContract.MethodType.SMART_AMOUNT -> RuleField.FieldType.CURRENCY
        AddFieldContract.MethodType.SMART_DATE -> RuleField.FieldType.DATE
        AddFieldContract.MethodType.SMART_NUMBER -> RuleField.FieldType.NUMBER
        AddFieldContract.MethodType.CONTAINS_TEXT -> RuleField.FieldType.BOOLEAN
        else -> null // time, code and manual methods leave the type as it is
    }

    private fun updateStartAnchor(anchor: String) {
        setState { copy(startAnchor = anchor) }
        previewExtraction()
    }

    private fun updateEndAnchor(anchor: String) {
        setState { copy(endAnchor = anchor) }
        previewExtraction()
    }

    private fun updateRegexPattern(pattern: String) {
        setState { copy(regexPattern = pattern) }
        previewExtraction()
    }

    private fun updateCaptureGroup(group: Int) {
        setState { copy(captureGroup = group.coerceAtLeast(0)) }
        previewExtraction()
    }

    private fun updateAfterKeyword(keyword: String) {
        setState { copy(afterKeyword = keyword) }
        previewExtraction()
    }

    private fun updateAfterKeywordMaxLength(maxLength: Int?) {
        setState { copy(afterKeywordMaxLength = maxLength) }
        previewExtraction()
    }

    private fun updateBeforeKeyword(keyword: String) {
        setState { copy(beforeKeyword = keyword) }
        previewExtraction()
    }

    private fun updateLineNumber(line: Int) {
        setState { copy(lineNumber = line.coerceAtLeast(1)) }
        previewExtraction()
    }

    private fun updateDelimiter(delimiter: String) {
        setState { copy(delimiter = delimiter) }
        previewExtraction()
    }

    private fun updateTakeIndex(index: Int) {
        setState { copy(takeIndex = index.coerceAtLeast(0)) }
        previewExtraction()
    }

    private fun previewExtraction() {
        val currentState = uiState.value
        if (currentState.sampleText.isEmpty() || !currentState.canPreview) {
            setState { copy(previewResult = AddFieldContract.PreviewResult.None) }
            return
        }

        viewModelScope.launch {
            setState { copy(isTesting = true) }

            try {
                val field = currentState.extractionField
                val result = withContext(defaultDispatcher) { FieldExtractor.extract(currentState.sampleText, field) }

                val previewResult = when (result) {
                    is dev.gaferneira.notificapp.core.extraction.ExtractionResult.Success ->
                        AddFieldContract.PreviewResult.Success(
                            value = result.value,
                            startIndex = result.startIndex,
                            endIndex = result.endIndex,
                        )
                    is dev.gaferneira.notificapp.core.extraction.ExtractionResult.Failure ->
                        AddFieldContract.PreviewResult.Failure(result.reason.toUiText())
                }

                setState {
                    copy(
                        previewResult = previewResult,
                        isTesting = false,
                    )
                }
            } catch (e: Exception) {
                Timber.e(e, "Preview extraction failed")
                setState {
                    copy(
                        previewResult = AddFieldContract.PreviewResult.Failure(
                            UiText.StringResource(R.string.add_field_preview_error, arrayOf(e.message.orEmpty())),
                        ),
                        isTesting = false,
                    )
                }
            }
        }
    }

    private fun saveField() {
        val currentState = uiState.value

        // Validate
        val errors = mutableMapOf<String, UiText>()
        if (currentState.fieldName.isBlank()) {
            errors["fieldName"] = UiText.StringResource(R.string.error_field_name_required)
        }

        // Validate method-specific required fields
        when (currentState.selectedMethodType) {
            AddFieldContract.MethodType.TEXT_BETWEEN_ANCHORS -> {
                if (currentState.startAnchor.isBlank()) {
                    errors["startAnchor"] = UiText.StringResource(R.string.error_start_anchor_required)
                }
                if (currentState.endAnchor.isBlank()) {
                    errors["endAnchor"] = UiText.StringResource(R.string.error_end_anchor_required)
                }
            }
            AddFieldContract.MethodType.REGEX -> {
                if (currentState.regexPattern.isBlank()) {
                    errors["regexPattern"] = UiText.StringResource(R.string.error_regex_pattern_required)
                } else {
                    when (UserRegex.validate(currentState.regexPattern)) {
                        UserRegex.ValidationResult.Valid -> Unit
                        UserRegex.ValidationResult.Unsupported -> errors["regexPattern"] = UiText.StringResource(R.string.regex_error_unsupported)
                        is UserRegex.ValidationResult.Invalid -> errors["regexPattern"] = UiText.StringResource(R.string.matching_logic_error_regex_invalid)
                    }
                }
            }
            AddFieldContract.MethodType.TEXT_AFTER_KEYWORD -> {
                if (currentState.afterKeyword.isBlank()) {
                    errors["afterKeyword"] = UiText.StringResource(R.string.error_keyword_required)
                }
            }
            AddFieldContract.MethodType.TEXT_BEFORE_KEYWORD -> {
                if (currentState.beforeKeyword.isBlank()) {
                    errors["beforeKeyword"] = UiText.StringResource(R.string.error_keyword_required)
                }
            }
            AddFieldContract.MethodType.CONTAINS_TEXT -> {
                if (currentState.parsedTerms.isEmpty()) {
                    errors["containsTerms"] = UiText.StringResource(R.string.error_terms_required)
                }
            }
            else -> { /* No additional validation needed */ }
        }

        if (errors.isNotEmpty()) {
            setState { copy(validationErrors = errors) }
            sendEffect(UiEffect.ShowError(UiText.StringResource(R.string.error_fix_validation)))
            return
        }

        // Send effect to return with the created field
        val field = currentState.extractionField
        lastInitialization = null
        sendEffect(UiEffect.ReturnWithField(field))

        // Check if extraction actually works - allow saving even if it fails (the user might be
        // testing with different sample data), just log a warning. Off the Main thread and after
        // the effect above, since the check is diagnostic only and must not block returning.
        viewModelScope.launch {
            val testResult = withContext(defaultDispatcher) { FieldExtractor.extract(currentState.sampleText, field) }
            if (testResult is dev.gaferneira.notificapp.core.extraction.ExtractionResult.Failure) {
                Timber.w("Field extraction test failed: ${testResult.message}")
            }
        }
    }

    private fun dismissError() {
        setState { copy(error = null) }
    }
}
