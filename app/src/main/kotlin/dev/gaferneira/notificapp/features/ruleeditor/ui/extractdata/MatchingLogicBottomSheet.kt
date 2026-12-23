package dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.Notification
import dev.gaferneira.notificapp.domain.model.RuleCondition
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.displayName
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.MatchingLogicViewModel

/**
 * Bottom sheet for configuring matching logic (conditions), across the editable [RuleCondition]
 * families. A type picker dispatches to the relevant
 * config body (the sheet only dispatches, it doesn't own each family's UI).
 * Uses its own MVI ViewModel for state management.
 *
 * @param initialCondition Pre-populated condition data when editing, or null for new condition
 * @param availableFields The rule's Extract data fields, which "Extracted value" conditions can compare
 * @param sampleNotification The notification the rule is built from; when present the sheet shows whether the condition matches it
 * @param onConditionSaved Called when a condition is saved (new or updated)
 * @param onDismiss Called when the sheet should be dismissed
 * @param viewModel The ViewModel for this bottom sheet (injected by default)
 * @param modifier Modifier for the bottom sheet
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MatchingLogicBottomSheet(
    modifier: Modifier = Modifier,
    viewModel: MatchingLogicViewModel = hiltViewModel(),
    initialCondition: RuleCondition? = null,
    availableFields: List<RuleField> = emptyList(),
    sampleNotification: Notification? = null,
    onConditionSaved: (RuleCondition) -> Unit,
    onDismiss: () -> Unit,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    LaunchedEffect(initialCondition) {
        if (initialCondition != null) {
            viewModel.onEvent(
                MatchingLogicContract.UiEvent.InitForEdit(initialCondition),
            )
        }
    }

    LaunchedEffect(availableFields, sampleNotification) {
        viewModel.onEvent(MatchingLogicContract.UiEvent.OnAvailableFieldsChange(availableFields))
        viewModel.onEvent(MatchingLogicContract.UiEvent.OnSampleNotificationChange(sampleNotification))
    }

    // Collect effects and handle them internally, calling appropriate callbacks
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is MatchingLogicContract.UiEffect.ConditionCreated -> {
                onConditionSaved(effect.condition)
            }
            is MatchingLogicContract.UiEffect.ConditionUpdated -> {
                onConditionSaved(effect.condition)
            }
            is MatchingLogicContract.UiEffect.Dismiss -> {
                onDismiss()
            }
            is MatchingLogicContract.UiEffect.ShowError -> {
                // Error is already shown via validation in the bottom sheet
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { viewModel.onEvent(MatchingLogicContract.UiEvent.OnDismiss) },
        sheetState = sheetState,
        modifier = modifier,
    ) {
        MatchingLogicSheetContent(uiState = uiState, onEvent = viewModel::onEvent)
    }
}

/**
 * Stateless sheet body: the form scrolls while the Cancel / Add buttons stay pinned, so both remain
 * reachable with the keyboard open.
 */
@Composable
internal fun MatchingLogicSheetContent(
    uiState: MatchingLogicContract.UiState,
    onEvent: (MatchingLogicContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val isEdit = uiState.mode == MatchingLogicContract.UiState.Mode.EDIT
    SheetScaffold(
        title = stringResource(if (isEdit) R.string.matching_logic_title_edit else R.string.matching_logic_title_add),
        subtitle = stringResource(R.string.matching_logic_description),
        modifier = modifier,
        primaryAction = SheetAction(
            label = stringResource(if (isEdit) R.string.rule_editor_action_update else R.string.rule_editor_action_add),
            onClick = { onEvent(MatchingLogicContract.UiEvent.OnConfirm) },
        ),
        secondaryAction = SheetAction(
            label = stringResource(R.string.rule_editor_action_cancel),
            onClick = { onEvent(MatchingLogicContract.UiEvent.OnDismiss) },
        ),
    ) {
        ConditionTypePicker(
            selected = uiState.conditionType,
            extractedValueEnabled = uiState.availableFields.isNotEmpty(),
            onSelect = { onEvent(MatchingLogicContract.UiEvent.OnConditionTypeChange(it)) },
        )

        // Validation error (content and detected value conditions show theirs inline on the input)
        uiState.validationError?.takeIf { uiState.conditionType.showsErrorAtTop() }?.let { error ->
            Text(
                text = error.asString(),
                style = MaterialTheme.typography.bodyMedium,
                color = NotificappTheme.tokens.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }

        ConditionFamilyContent(uiState = uiState, onEvent = onEvent)

        if (uiState.conditionType != MatchingLogicContract.ConditionType.CONTENT &&
            uiState.conditionType != MatchingLogicContract.ConditionType.DETECTED_VALUE
        ) {
            // Content conditions show it right under the value input instead; detected values under their sample
            MatchPreviewLine(uiState = uiState)
        }
    }
}

private fun MatchingLogicContract.ConditionType.showsErrorAtTop(): Boolean = this != MatchingLogicContract.ConditionType.CONTENT && this != MatchingLogicContract.ConditionType.DETECTED_VALUE

/** Condition body for the selected family (the sheet only dispatches). */
@Composable
private fun ConditionFamilyContent(
    uiState: MatchingLogicContract.UiState,
    onEvent: (MatchingLogicContract.UiEvent) -> Unit,
) {
    when (uiState.conditionType) {
        MatchingLogicContract.ConditionType.CONTENT -> ConditionModeContent(uiState = uiState, onEvent = onEvent)
        MatchingLogicContract.ConditionType.NOTIFICATION_KIND -> NotificationKindModeContent(
            selectedKinds = uiState.selectedKinds,
            sample = uiState.sampleNotification,
            onKindToggled = { onEvent(MatchingLogicContract.UiEvent.OnKindToggled(it)) },
        )
        MatchingLogicContract.ConditionType.DAY_OF_WEEK -> DayOfWeekModeContent(
            selectedDays = uiState.selectedDays,
            onDayToggled = { onEvent(MatchingLogicContract.UiEvent.OnDayToggled(it)) },
        )
        MatchingLogicContract.ConditionType.EXTRACTED_VALUE -> ExtractedValueModeContent(uiState = uiState, onEvent = onEvent)
        MatchingLogicContract.ConditionType.DETECTED_VALUE -> DetectedValueModeContent(uiState = uiState, onEvent = onEvent)
        MatchingLogicContract.ConditionType.TIME_RANGE -> TimeRangeModeContent(
            start = uiState.startTime,
            end = uiState.endTime,
            onStartChange = { onEvent(MatchingLogicContract.UiEvent.OnStartTimeChange(it)) },
            onEndChange = { onEvent(MatchingLogicContract.UiEvent.OnEndTimeChange(it)) },
        )
    }
}

/** Condition family chips; "Extracted value" explains why it is disabled when the rule extracts nothing yet. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConditionTypePicker(
    selected: MatchingLogicContract.ConditionType,
    extractedValueEnabled: Boolean,
    onSelect: (MatchingLogicContract.ConditionType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        FlowRow(
            modifier = Modifier.selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        ) {
            MatchingLogicContract.ConditionType.entries.forEach { type ->
                QuickFilterChip(
                    label = type.displayName(),
                    selected = selected == type,
                    onClick = { onSelect(type) },
                    role = Role.RadioButton,
                    // Comparing an extracted value needs the rule to extract something first
                    enabled = type != MatchingLogicContract.ConditionType.EXTRACTED_VALUE || extractedValueEnabled || selected == type,
                )
            }
        }
        if (!extractedValueEnabled && selected != MatchingLogicContract.ConditionType.EXTRACTED_VALUE) {
            Text(
                text = stringResource(R.string.matching_logic_extracted_disabled_hint),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textMuted,
            )
        }
    }
}

@Composable
private fun MatchingLogicSheetPreviewContent() {
    NotificappTheme {
        MatchingLogicSheetContent(
            uiState = MatchingLogicContract.UiState(
                mode = MatchingLogicContract.UiState.Mode.ADD,
                matchingCondition = MatchingCondition.TEXT_CONTENT,
                matchingOperator = MatchingOperator.CONTAINS,
                matchingValues = listOf("delivery", "shipped"),
            ),
            onEvent = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun MatchingLogicBottomSheetPreview() = MatchingLogicSheetPreviewContent()

@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun MatchingLogicBottomSheetDarkPreview() = MatchingLogicSheetPreviewContent()
