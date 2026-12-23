package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.common.DecimalInput
import dev.gaferneira.notificapp.core.common.parseDecimalInput
import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.extraction.UserRegex
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.NotificationKind
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.ValueComparator
import dev.gaferneira.notificapp.domain.model.ValueDetector
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.util.UUID
import javax.inject.Inject

/**
 * ViewModel for the MatchingLogicBottomSheet.
 *
 * Manages the state for creating and editing matching conditions, across the editable
 * [RuleCondition] families. Self-contained with no dependencies on the parent RuleEditorViewModel.
 */
@HiltViewModel
class MatchingLogicViewModel @Inject constructor(
    private val ruleEngine: RuleEngine,
) : MviViewModel<MatchingLogicContract.UiState, MatchingLogicContract.UiEvent, MatchingLogicContract.UiEffect>(
    MatchingLogicContract.UiState(),
) {

    private val zone: ZoneId = ZoneId.systemDefault()

    /** Tracks the editing condition ID when in EDIT mode */
    private var editingConditionId: String? = null

    /** Last applied [MatchingLogicContract.UiEvent.InitForEdit]; a repeat (e.g. after rotation) must not reset edits. */
    private var lastInitialization: MatchingLogicContract.UiEvent.InitForEdit? = null

    override fun onEvent(event: MatchingLogicContract.UiEvent) {
        handle(event)
        refreshMatchPreview()
        refreshDetectedSample()
    }

    private fun handle(event: MatchingLogicContract.UiEvent) {
        when (event) {
            is MatchingLogicContract.UiEvent.OnSampleNotificationChange -> setState { copy(sampleNotification = event.notification) }
            is MatchingLogicContract.UiEvent.InitForEdit -> initForEdit(event)
            is MatchingLogicContract.UiEvent.OnConditionTypeChange -> updateConditionType(event.type)
            is MatchingLogicContract.UiEvent.OnMatchingConditionChange,
            is MatchingLogicContract.UiEvent.OnMatchingOperatorChange,
            is MatchingLogicContract.UiEvent.OnMatchingValueChange,
            is MatchingLogicContract.UiEvent.OnAddMatchingValue,
            is MatchingLogicContract.UiEvent.OnRemoveMatchingValue,
            is MatchingLogicContract.UiEvent.OnIgnoreCaseChange,
            -> onContentEvent(event)
            is MatchingLogicContract.UiEvent.OnDayToggled,
            is MatchingLogicContract.UiEvent.OnStartTimeChange,
            is MatchingLogicContract.UiEvent.OnEndTimeChange,
            -> onScheduleEvent(event)
            is MatchingLogicContract.UiEvent.OnKindToggled -> toggleKind(event.kind)
            is MatchingLogicContract.UiEvent.OnAvailableFieldsChange,
            is MatchingLogicContract.UiEvent.OnExtractedFieldChange,
            is MatchingLogicContract.UiEvent.OnExtractedComparatorChange,
            is MatchingLogicContract.UiEvent.OnExtractedValueChange,
            is MatchingLogicContract.UiEvent.OnExtractedNegateChange,
            -> onExtractedEvent(event)
            is MatchingLogicContract.UiEvent.OnDetectedDetectorChange,
            is MatchingLogicContract.UiEvent.OnDetectedSourceChange,
            is MatchingLogicContract.UiEvent.OnDetectedComparatorChange,
            is MatchingLogicContract.UiEvent.OnDetectedValueChange,
            is MatchingLogicContract.UiEvent.OnDetectedUnitChange,
            is MatchingLogicContract.UiEvent.OnDetectedOccurrenceChange,
            is MatchingLogicContract.UiEvent.OnDetectedNegateChange,
            -> onDetectedEvent(event)
            is MatchingLogicContract.UiEvent.OnClearError -> clearError()
            is MatchingLogicContract.UiEvent.OnConfirm -> confirm()
            is MatchingLogicContract.UiEvent.OnDismiss -> dismiss()
        }
    }

    /**
     * Re-runs the condition as filled in so far on the sample notification, so the sheet can say
     * whether it would match. Hidden (null) without a sample or while the condition is incomplete.
     */
    private fun refreshMatchPreview() {
        val state = uiState.value
        val preview = previewFor(state)
        if (preview != state.matchPreview) setState { copy(matchPreview = preview) }
    }

    /** Re-detects candidates and the compared value on the sample, so the sheet can underline and name them. */
    private fun refreshDetectedSample() {
        val state = uiState.value
        val sample = state.sampleNotification
        val detected = if (state.conditionType == MatchingLogicContract.ConditionType.DETECTED_VALUE && sample != null) {
            val inspection = ruleEngine.inspectDetectedValue(sample, buildDetectedCondition(state, PREVIEW_CONDITION_ID))
            MatchingLogicContract.DetectedSample(inspection.titleSpans, inspection.contentSpans, inspection.reading?.text)
        } else {
            null
        }
        if (detected != state.detectedSample) setState { copy(detectedSample = detected) }
    }

    private fun previewFor(state: MatchingLogicContract.UiState): MatchingLogicContract.MatchPreview? {
        val sample = state.sampleNotification
        if (sample == null || validationErrorFor(state) != null) return null
        val arrival = LocalDateTime.ofInstant(Instant.ofEpochMilli(sample.timestamp), zone)
        val matches = ruleEngine.matchesCondition(sample, buildCondition(state, PREVIEW_CONDITION_ID), state.availableFields, arrival, zone)
        return if (matches) MatchingLogicContract.MatchPreview.MATCHES else MatchingLogicContract.MatchPreview.DOES_NOT_MATCH
    }

    /** Events of the CONTENT family. */
    private fun onContentEvent(event: MatchingLogicContract.UiEvent) {
        when (event) {
            is MatchingLogicContract.UiEvent.OnMatchingConditionChange -> updateMatchingCondition(event.condition)
            is MatchingLogicContract.UiEvent.OnMatchingOperatorChange -> updateMatchingOperator(event.operator, event.negate)
            is MatchingLogicContract.UiEvent.OnMatchingValueChange -> updateMatchingValue(event.value)
            is MatchingLogicContract.UiEvent.OnAddMatchingValue -> addMatchingValue()
            is MatchingLogicContract.UiEvent.OnRemoveMatchingValue -> removeMatchingValue(event.index)
            is MatchingLogicContract.UiEvent.OnIgnoreCaseChange -> setState { copy(matchingIgnoreCase = event.ignoreCase) }
            else -> Unit
        }
    }

    /** Events of the EXTRACTED_VALUE family. */
    private fun onExtractedEvent(event: MatchingLogicContract.UiEvent) {
        when (event) {
            is MatchingLogicContract.UiEvent.OnAvailableFieldsChange -> setAvailableFields(event.fields)
            is MatchingLogicContract.UiEvent.OnExtractedFieldChange -> pickExtractedField(event.fieldId)
            is MatchingLogicContract.UiEvent.OnExtractedComparatorChange ->
                setState { copy(extractedComparator = event.comparator, extractedValue = "", validationError = null) }
            is MatchingLogicContract.UiEvent.OnExtractedValueChange -> setState { copy(extractedValue = event.value, validationError = null) }
            is MatchingLogicContract.UiEvent.OnExtractedNegateChange -> setState { copy(extractedNegate = event.negate) }
            else -> Unit
        }
    }

    /** Events of the DETECTED_VALUE family. */
    private fun onDetectedEvent(event: MatchingLogicContract.UiEvent) {
        when (event) {
            // The unit belongs to the detector (EUR vs %), so it does not carry over
            is MatchingLogicContract.UiEvent.OnDetectedDetectorChange ->
                setState { copy(detectedDetector = event.detector, detectedUnit = "", validationError = null) }
            is MatchingLogicContract.UiEvent.OnDetectedSourceChange -> setState { copy(detectedSource = event.source) }
            is MatchingLogicContract.UiEvent.OnDetectedComparatorChange ->
                setState { copy(detectedComparator = event.comparator, validationError = null) }
            is MatchingLogicContract.UiEvent.OnDetectedValueChange -> setState { copy(detectedValue = event.value, validationError = null) }
            is MatchingLogicContract.UiEvent.OnDetectedUnitChange -> setState { copy(detectedUnit = event.unit) }
            is MatchingLogicContract.UiEvent.OnDetectedOccurrenceChange -> setState { copy(detectedOccurrence = event.occurrence) }
            is MatchingLogicContract.UiEvent.OnDetectedNegateChange -> setState { copy(detectedNegate = event.negate) }
            else -> Unit
        }
    }

    /** Remembers the pickable fields; a new (not editing) condition starts on the first field. */
    private fun setAvailableFields(fields: List<RuleField>) {
        setState {
            val field = fields.firstOrNull { it.id == extractedFieldId } ?: fields.firstOrNull().takeIf { extractedFieldId == null }
            copy(
                availableFields = fields,
                extractedFieldId = field?.id ?: extractedFieldId,
                extractedComparator = extractedComparator ?: field?.let { ValueComparator.forFieldType(it.fieldType).first() },
            )
        }
    }

    /** Switching field keeps the comparator and operand only when they still fit the new field's type. */
    private fun pickExtractedField(fieldId: String) {
        setState {
            val field = availableFields.firstOrNull { it.id == fieldId } ?: return@setState this
            val previousType = extractedField?.fieldType
            val keepsComparator = extractedComparator?.appliesTo(field.fieldType) == true
            copy(
                extractedFieldId = fieldId,
                extractedComparator = if (keepsComparator) extractedComparator else ValueComparator.forFieldType(field.fieldType).first(),
                extractedValue = if (keepsComparator && previousType == field.fieldType) extractedValue else "",
                validationError = null,
            )
        }
    }

    /** Events of the DAY_OF_WEEK and TIME_RANGE families. */
    private fun onScheduleEvent(event: MatchingLogicContract.UiEvent) {
        when (event) {
            is MatchingLogicContract.UiEvent.OnDayToggled -> toggleDay(event.day)
            is MatchingLogicContract.UiEvent.OnStartTimeChange -> updateStartTime(event.time)
            is MatchingLogicContract.UiEvent.OnEndTimeChange -> updateEndTime(event.time)
            else -> Unit
        }
    }

    private fun initForEdit(event: MatchingLogicContract.UiEvent.InitForEdit) {
        if (lastInitialization == event) return
        lastInitialization = event
        val condition = event.condition
        editingConditionId = condition.id
        setState {
            when (condition) {
                is RuleCondition.ContentMatchCondition -> copy(
                    mode = MatchingLogicContract.UiState.Mode.EDIT,
                    conditionType = MatchingLogicContract.ConditionType.CONTENT,
                    matchingCondition = condition.condition,
                    matchingOperator = condition.operator,
                    matchingValues = condition.values,
                    matchingValue = "",
                    matchingIgnoreCase = condition.ignoreCase,
                    matchingNegate = condition.negate,
                    validationError = null,
                )
                is RuleCondition.DayOfWeekCondition -> copy(
                    mode = MatchingLogicContract.UiState.Mode.EDIT,
                    conditionType = MatchingLogicContract.ConditionType.DAY_OF_WEEK,
                    selectedDays = condition.days,
                    validationError = null,
                )
                is RuleCondition.NotificationKindCondition -> editingKinds(condition)
                is RuleCondition.TimeRangeCondition -> copy(
                    mode = MatchingLogicContract.UiState.Mode.EDIT,
                    conditionType = MatchingLogicContract.ConditionType.TIME_RANGE,
                    startTime = condition.start,
                    endTime = condition.end,
                    validationError = null,
                )
                is RuleCondition.ExtractedValueCondition -> copy(
                    mode = MatchingLogicContract.UiState.Mode.EDIT,
                    conditionType = MatchingLogicContract.ConditionType.EXTRACTED_VALUE,
                    extractedFieldId = condition.fieldId,
                    extractedComparator = condition.comparator,
                    extractedValue = condition.value,
                    extractedNegate = condition.negate,
                    validationError = null,
                )
                // Groups are read-only in this editor (see RuleEditorViewModel.openConditionForEditing,
                // which never opens this sheet for one) - unreachable in practice, kept only for
                // exhaustiveness over the RuleCondition sealed interface.
                is RuleCondition.Group -> this
                is RuleCondition.DetectedValueCondition -> copy(
                    mode = MatchingLogicContract.UiState.Mode.EDIT,
                    conditionType = MatchingLogicContract.ConditionType.DETECTED_VALUE,
                    detectedDetector = condition.detector,
                    detectedSource = condition.source,
                    detectedComparator = condition.comparator,
                    detectedValue = condition.value,
                    detectedUnit = condition.unit.orEmpty(),
                    detectedOccurrence = condition.occurrence,
                    detectedNegate = condition.negate,
                    validationError = null,
                )
            }
        }
    }

    private fun MatchingLogicContract.UiState.editingKinds(condition: RuleCondition.NotificationKindCondition) = copy(
        mode = MatchingLogicContract.UiState.Mode.EDIT,
        conditionType = MatchingLogicContract.ConditionType.NOTIFICATION_KIND,
        selectedKinds = condition.kinds,
        validationError = null,
    )

    private fun updateConditionType(type: MatchingLogicContract.ConditionType) {
        setState { copy(conditionType = type, validationError = null) }
    }

    private fun updateMatchingCondition(condition: MatchingCondition) {
        setState { copy(matchingCondition = condition) }
    }

    private fun updateMatchingOperator(operator: MatchingOperator, negate: Boolean) {
        setState { copy(matchingOperator = operator, matchingNegate = negate, validationError = regexErrorFor(operator, effectiveValues())) }
    }

    private fun updateMatchingValue(value: String) {
        setState {
            copy(
                matchingValue = value,
                validationError = regexError(matchingOperator, value),
            )
        }
    }

    /** Moves the typed text into the value list; a blank or invalid-regex text is not added. */
    private fun addMatchingValue() {
        val state = uiState.value
        val draft = state.matchingValue.trim()
        if (draft.isEmpty()) return
        val error = regexError(state.matchingOperator, draft)
        if (error != null) {
            setState { copy(validationError = error) }
            return
        }
        setState {
            copy(
                matchingValues = if (hasValue(draft)) matchingValues else matchingValues + draft,
                matchingValue = "",
                validationError = null,
            )
        }
    }

    private fun removeMatchingValue(index: Int) {
        setState {
            copy(
                matchingValues = matchingValues.filterIndexed { i, _ -> i != index },
                validationError = null,
            )
        }
    }

    /** Added values plus the typed text, which counts as one more value on confirm. */
    private fun MatchingLogicContract.UiState.effectiveValues(): List<String> {
        val draft = matchingValue.trim()
        return if (draft.isEmpty() || hasValue(draft)) matchingValues else matchingValues + draft
    }

    /** Whether [value] is already listed; case-insensitive while the condition ignores case. */
    private fun MatchingLogicContract.UiState.hasValue(value: String): Boolean = matchingValues.any { it.equals(value, ignoreCase = matchingIgnoreCase) }

    private fun regexErrorFor(operator: MatchingOperator, values: List<String>): UiText? = values.firstNotNullOfOrNull { regexError(operator, it) }

    /** An invalid or unsupported pattern is flagged as the user types; other operators take the value literally. */
    private fun regexError(operator: MatchingOperator, value: String): UiText? {
        if (operator != MatchingOperator.REGEX_MATCH || value.isBlank()) return null
        return when (UserRegex.validate(value)) {
            UserRegex.ValidationResult.Valid -> null
            UserRegex.ValidationResult.Unsupported -> UiText.StringResource(R.string.regex_error_unsupported)
            is UserRegex.ValidationResult.Invalid -> UiText.StringResource(R.string.matching_logic_error_regex_invalid)
        }
    }

    private fun toggleKind(kind: NotificationKind) {
        setState {
            copy(
                selectedKinds = if (kind in selectedKinds) selectedKinds - kind else selectedKinds + kind,
                validationError = null,
            )
        }
    }

    private fun toggleDay(day: DayOfWeek) {
        setState {
            copy(
                selectedDays = if (day in selectedDays) selectedDays - day else selectedDays + day,
                validationError = null,
            )
        }
    }

    private fun updateStartTime(time: LocalTime) {
        setState { copy(startTime = time, validationError = null) }
    }

    private fun updateEndTime(time: LocalTime) {
        setState { copy(endTime = time, validationError = null) }
    }

    private fun clearError() {
        setState { copy(validationError = null) }
    }

    private fun confirm() {
        val state = uiState.value
        val conditionId = editingConditionId

        val error = validationErrorFor(state)
        if (error != null) {
            reportValidationError(error)
            return
        }
        val condition = buildCondition(state, conditionId ?: UUID.randomUUID().toString())

        if (conditionId != null) {
            sendEffect(MatchingLogicContract.UiEffect.ConditionUpdated(conditionId, condition))
        } else {
            sendEffect(MatchingLogicContract.UiEffect.ConditionCreated(condition))
        }

        resetForNextOpen()
        sendEffect(MatchingLogicContract.UiEffect.Dismiss)
    }

    /** Clears the draft and the remembered init so the next open (add or edit) starts from scratch. */
    private fun resetForNextOpen() {
        editingConditionId = null
        lastInitialization = null
        setState { MatchingLogicContract.UiState() }
    }

    private fun validationErrorFor(state: MatchingLogicContract.UiState): UiText? = when (state.conditionType) {
        MatchingLogicContract.ConditionType.CONTENT ->
            if (state.effectiveValues().isEmpty()) {
                UiText.StringResource(R.string.matching_logic_error_value_required)
            } else {
                regexErrorFor(state.matchingOperator, state.effectiveValues())
            }
        MatchingLogicContract.ConditionType.NOTIFICATION_KIND ->
            if (state.selectedKinds.isEmpty()) UiText.StringResource(R.string.matching_logic_error_kinds_required) else null
        MatchingLogicContract.ConditionType.DAY_OF_WEEK ->
            if (state.selectedDays.isEmpty()) UiText.StringResource(R.string.matching_logic_error_days_required) else null
        MatchingLogicContract.ConditionType.TIME_RANGE -> null
        MatchingLogicContract.ConditionType.EXTRACTED_VALUE -> extractedValueError(state)
        MatchingLogicContract.ConditionType.DETECTED_VALUE -> detectedValueError(state)
    }

    /** Every comparison except "Has any" needs an operand that parses as a number in either decimal notation. */
    private fun detectedValueError(state: MatchingLogicContract.UiState): UiText? = when {
        !state.detectedComparator.needsValue -> null
        parseDecimalInput(state.detectedValue) is DecimalInput.Valid -> null
        else -> UiText.StringResource(R.string.matching_logic_error_number_required)
    }

    /** A field and comparator must be picked, and the operand must fit the comparator (number, ISO date, text). */
    private fun extractedValueError(state: MatchingLogicContract.UiState): UiText? {
        val comparator = state.extractedComparator
        val field = state.extractedField
        val value = state.extractedValue.trim()
        return when {
            field == null || comparator == null -> UiText.StringResource(R.string.matching_logic_error_field_required)
            !comparator.appliesTo(field.fieldType) -> UiText.StringResource(R.string.matching_logic_error_field_required)
            !comparator.needsValue -> null
            comparator.isNumeric(field.fieldType) && value.toDoubleOrNull() == null ->
                UiText.StringResource(R.string.matching_logic_error_number_required)
            comparator.isDate() && runCatching { LocalDate.parse(value) }.isFailure ->
                UiText.StringResource(R.string.matching_logic_error_date_required)
            value.isEmpty() -> UiText.StringResource(R.string.matching_logic_error_value_required)
            else -> null
        }
    }

    private fun ValueComparator.isDate(): Boolean = this == ValueComparator.BEFORE || this == ValueComparator.AFTER || this == ValueComparator.ON

    private fun ValueComparator.isNumeric(type: RuleField.FieldType): Boolean = when (this) {
        ValueComparator.GREATER_THAN, ValueComparator.GREATER_OR_EQUAL, ValueComparator.LESS_THAN, ValueComparator.LESS_OR_EQUAL -> true
        ValueComparator.EQUALS -> type == RuleField.FieldType.NUMBER || type == RuleField.FieldType.CURRENCY
        else -> false
    }

    private fun buildCondition(state: MatchingLogicContract.UiState, id: String): RuleCondition = when (state.conditionType) {
        MatchingLogicContract.ConditionType.CONTENT -> RuleCondition.ContentMatchCondition(
            id = id,
            condition = state.matchingCondition,
            operator = state.matchingOperator,
            values = state.effectiveValues(),
            ignoreCase = state.matchingIgnoreCase,
            negate = state.matchingNegate,
        )
        MatchingLogicContract.ConditionType.NOTIFICATION_KIND -> RuleCondition.NotificationKindCondition(id = id, kinds = state.selectedKinds)
        MatchingLogicContract.ConditionType.DAY_OF_WEEK -> RuleCondition.DayOfWeekCondition(id = id, days = state.selectedDays)
        MatchingLogicContract.ConditionType.TIME_RANGE -> RuleCondition.TimeRangeCondition(id = id, start = state.startTime, end = state.endTime)
        MatchingLogicContract.ConditionType.DETECTED_VALUE -> buildDetectedCondition(state, id)
        MatchingLogicContract.ConditionType.EXTRACTED_VALUE -> {
            val comparator = checkNotNull(state.extractedComparator)
            RuleCondition.ExtractedValueCondition(
                id = id,
                fieldId = checkNotNull(state.extractedFieldId),
                comparator = comparator,
                value = if (comparator.needsValue) state.extractedValue.trim() else "",
                negate = state.extractedNegate,
            )
        }
    }

    /** The operand is stored with a `.` decimal whatever the notation typed; an unparseable one stays empty (the preview then reads false). */
    private fun buildDetectedCondition(state: MatchingLogicContract.UiState, id: String): RuleCondition.DetectedValueCondition {
        val comparator = state.detectedComparator
        val operand = (parseDecimalInput(state.detectedValue) as? DecimalInput.Valid)?.let { normalizedOperand(state.detectedValue) }
        val unit = state.detectedUnit.trim().takeIf { it.isNotEmpty() }
        return RuleCondition.DetectedValueCondition(
            id = id,
            detector = state.detectedDetector,
            source = state.detectedSource,
            occurrence = state.detectedOccurrence,
            comparator = comparator,
            value = if (comparator.needsValue) operand.orEmpty() else "",
            unit = unit?.let { if (state.detectedDetector == ValueDetector.AMOUNT) it.uppercase() else it },
            negate = state.detectedNegate,
        )
    }

    /** `12,5` -> `12.5`, `,5` -> `0.5`, `+3` -> `3`: a plain `.`-decimal number. */
    private fun normalizedOperand(text: String): String = BigDecimal(text.trim().replace(',', '.')).toPlainString()

    private fun reportValidationError(message: UiText) {
        setState { copy(validationError = message) }
        sendEffect(MatchingLogicContract.UiEffect.ShowError(message))
    }

    private fun dismiss() {
        viewModelScope.launch {
            resetForNextOpen()
            sendEffect(MatchingLogicContract.UiEffect.Dismiss)
        }
    }

    private companion object {
        const val PREVIEW_CONDITION_ID = "preview"
    }
}
