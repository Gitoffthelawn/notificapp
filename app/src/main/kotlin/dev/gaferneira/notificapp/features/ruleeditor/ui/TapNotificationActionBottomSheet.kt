package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.HowItWorksSection
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.core.ui.text.labelRes
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.Mode
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.literalKeyboardOptions
import dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata.MatchingDropdown
import dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata.OperatorChoice
import dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata.OperatorDropdown
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.TapNotificationActionViewModel
import kotlinx.collections.immutable.persistentListOf

@Composable
fun TapNotificationActionBottomSheet(
    modifier: Modifier = Modifier,
    initial: RuleAction?,
    targetPackages: List<String>,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: TapNotificationActionViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(initial, targetPackages) {
        viewModel.onEvent(UiEvent.Initialize(initial, targetPackages))
    }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.Save -> onSave(effect.action)
        }
    }

    ActionConfigSheet(
        modifier = modifier,
        title = stringResource(R.string.action_type_tap_notification_action_label),
        description = stringResource(R.string.action_type_tap_notification_action_description),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        onConfirm = if (state.targetOrNull() != null) {
            { viewModel.onEvent(UiEvent.Confirm) }
        } else {
            null
        },
        onDismiss = {
            viewModel.onEvent(UiEvent.Dismiss)
            onDismiss()
        },
    ) {
        TapNotificationActionContent(state = state, onEvent = viewModel::onEvent)
    }
}

@Composable
private fun TapNotificationActionContent(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md)) {
        BetaBadge()
        TapChoiceRow(
            choices = Mode.entries,
            selected = state.mode,
            label = { stringResource(it.labelRes()) },
            onSelect = { onEvent(UiEvent.SelectMode(it)) },
        )
        when (state.mode) {
            Mode.LABEL -> LabelTargetContent(state = state, onEvent = onEvent)
            Mode.TYPE -> TypeTargetContent(type = state.type, onEvent = onEvent)
            Mode.POSITION -> TapChoiceRow(
                choices = (TapActionTarget.Position.MIN..TapActionTarget.Position.MAX).toList(),
                selected = state.position,
                label = { stringResource(R.string.tap_action_position_value, it) },
                onSelect = { onEvent(UiEvent.SelectPosition(it)) },
            )
        }
        HowItWorksSection(
            paragraphs = listOf(
                stringResource(R.string.tap_action_help_buttons),
                stringResource(R.string.tap_action_help_locked),
                stringResource(R.string.action_help_check_history),
            ),
        )
    }
}

private fun Mode.labelRes(): Int = when (this) {
    Mode.LABEL -> R.string.tap_action_by_label
    Mode.TYPE -> R.string.tap_action_by_type
    Mode.POSITION -> R.string.tap_action_by_position
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> TapChoiceRow(
    modifier: Modifier = Modifier,
    choices: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        choices.forEach { choice ->
            QuickFilterChip(
                label = label(choice),
                selected = choice == selected,
                onClick = { onSelect(choice) },
                role = Role.RadioButton,
            )
        }
    }
}

@Composable
private fun LabelTargetContent(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        OperatorDropdown(
            selected = OperatorChoice(state.label.operator, negate = false),
            onSelect = { onEvent(UiEvent.SelectOperator(it.operator)) },
            allowNegation = false,
        )
        LabelValueField(value = state.labelInput, error = state.labelError?.asString(), onEvent = onEvent)
        LabelValueChips(values = state.label.values, onRemove = { onEvent(UiEvent.RemoveLabel(it)) })
        IgnoreCaseToggle(ignoreCase = state.label.ignoreCase, onChange = { onEvent(UiEvent.ChangeIgnoreCase(it)) })
        LabelSuggestionChips(
            labels = listOf(
                stringResource(R.string.tap_action_preset_mark_as_read),
                stringResource(R.string.tap_action_preset_mark_read),
                stringResource(R.string.tap_action_preset_read),
            ),
            onPick = { onEvent(UiEvent.AddPreset(it)) },
        )
        val seenLabels = state.seenLabels
        if (seenLabels != null) {
            Text(stringResource(R.string.tap_action_buttons_seen), style = MaterialTheme.typography.titleSmall)
            if (seenLabels.isEmpty()) {
                Text(
                    text = stringResource(R.string.tap_action_buttons_seen_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = NotificappTheme.tokens.colors.textSecondary,
                )
            } else {
                LabelSuggestionChips(labels = seenLabels, onPick = { onEvent(UiEvent.PickSeenLabel(it)) })
            }
        }
    }
}

@Composable
private fun LabelValueField(
    modifier: Modifier = Modifier,
    value: String,
    error: String?,
    onEvent: (UiEvent) -> Unit,
) {
    val add = { onEvent(UiEvent.AddLabelInput) }
    OutlinedTextField(
        value = value,
        onValueChange = { onEvent(UiEvent.ChangeLabelInput(it)) },
        label = { Text(stringResource(R.string.tap_action_button_label)) },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        keyboardOptions = literalKeyboardOptions(ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = {
            IconButton(onClick = add, enabled = value.isNotBlank()) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.matching_logic_value_add))
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelValueChips(
    modifier: Modifier = Modifier,
    values: List<String>,
    onRemove: (Int) -> Unit,
) {
    if (values.isNotEmpty()) {
        FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
            values.forEachIndexed { index, value ->
                val removeLabel = stringResource(R.string.matching_logic_value_remove, value)
                QuickFilterChip(
                    label = value,
                    selected = false,
                    onClick = { onRemove(index) },
                    modifier = Modifier.semantics { contentDescription = removeLabel },
                    showDismissIcon = true,
                    role = Role.Button,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LabelSuggestionChips(
    modifier: Modifier = Modifier,
    labels: List<String>,
    onPick: (String) -> Unit,
) {
    FlowRow(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        labels.forEach { label ->
            QuickFilterChip(label = label, selected = false, onClick = { onPick(label) }, role = Role.Button)
        }
    }
}

@Composable
private fun IgnoreCaseToggle(
    modifier: Modifier = Modifier,
    ignoreCase: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = modifier.fillMaxWidth().toggleable(value = ignoreCase, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(stringResource(R.string.tap_action_ignore_case))
        Switch(checked = ignoreCase, onCheckedChange = null)
    }
}

@Composable
private fun TypeTargetContent(
    modifier: Modifier = Modifier,
    type: TapActionTarget.Type,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        MatchingDropdown(
            label = stringResource(R.string.tap_action_button_type),
            selected = type.type,
            options = ButtonSemanticType.entries,
            onSelect = { onEvent(UiEvent.SelectType(it)) },
            displayName = { stringResource(it.labelRes()) },
        )
        OutlinedTextField(
            value = type.fallback?.values?.firstOrNull().orEmpty(),
            onValueChange = { onEvent(UiEvent.ChangeFallback(it)) },
            label = { Text(stringResource(R.string.tap_action_fallback_label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            keyboardOptions = literalKeyboardOptions(ImeAction.Done),
        )
    }
}

@Composable
private fun TapNotificationActionPreviewContent(mode: Mode) {
    NotificappTheme {
        val state = UiState(
            mode = mode,
            seenLabels = persistentListOf(stringResource(R.string.tap_action_type_archive)),
        )
        SheetScaffold(
            title = stringResource(R.string.action_type_tap_notification_action_label),
            subtitle = stringResource(R.string.action_type_tap_notification_action_description),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), onClick = {}, enabled = state.targetOrNull() != null),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
            modifier = Modifier.background(NotificappTheme.tokens.colorScheme.surfaceContainerLow),
        ) {
            TapNotificationActionContent(state = state, onEvent = {})
        }
    }
}

@Preview(showBackground = true, name = "Tap by label")
@Preview(showBackground = true, name = "Tap by label - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TapByLabelPreview() = TapNotificationActionPreviewContent(Mode.LABEL)

@Preview(showBackground = true, name = "Tap by type")
@Preview(showBackground = true, name = "Tap by type - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TapByTypePreview() = TapNotificationActionPreviewContent(Mode.TYPE)

@Preview(showBackground = true, name = "Tap by position")
@Preview(showBackground = true, name = "Tap by position - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun TapByPositionPreview() = TapNotificationActionPreviewContent(Mode.POSITION)
