package dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.text.displayName
import dev.gaferneira.notificapp.domain.model.MatchingCondition
import dev.gaferneira.notificapp.features.ruleeditor.contract.MatchingLogicContract
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.displayName
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.literalKeyboardOptions
import dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata.fieldconfig.MatchCaseSwitch

/** Field order in the "Look in" picker: broadest first, the rarely-needed package name last. */
private val lookInOrder: List<MatchingCondition> = listOf(
    MatchingCondition.TITLE_OR_CONTENT,
    MatchingCondition.TITLE,
    MatchingCondition.TEXT_CONTENT,
    MatchingCondition.APP_NAME,
    MatchingCondition.PACKAGE_NAME,
)

/** Body of the "Text" condition family: where to look, the operator, the values and the case switch. */
@Composable
internal fun ConditionModeContent(
    uiState: MatchingLogicContract.UiState,
    onEvent: (MatchingLogicContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = NotificappTheme.tokens.spacing
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(spacing.lg)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(spacing.md),
        ) {
            MatchingDropdown(
                label = stringResource(R.string.matching_logic_look_in),
                selected = uiState.matchingCondition,
                options = lookInOrder,
                onSelect = { onEvent(MatchingLogicContract.UiEvent.OnMatchingConditionChange(it)) },
                displayName = { it.pickerLabel() },
                modifier = Modifier.weight(1f),
            )

            OperatorDropdown(
                selected = OperatorChoice(uiState.matchingOperator, uiState.matchingNegate),
                onSelect = { onEvent(MatchingLogicContract.UiEvent.OnMatchingOperatorChange(it.operator, it.negate)) },
                modifier = Modifier.weight(1f),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(spacing.sm)) {
            MatchingValuesInput(uiState = uiState, onEvent = onEvent)
            MatchCaseSwitch(
                ignoreCase = uiState.matchingIgnoreCase,
                onIgnoreCaseChange = { onEvent(MatchingLogicContract.UiEvent.OnIgnoreCaseChange(it)) },
            )
        }
    }
}

/** Input chips: type a value and press Enter / the add button; each added value is a removable chip. Any of them matches. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchingValuesInput(
    uiState: MatchingLogicContract.UiState,
    onEvent: (MatchingLogicContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        MatchingValueField(uiState = uiState, onEvent = onEvent)
        MatchPreviewLine(uiState = uiState)
        if (uiState.matchingValues.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
            ) {
                uiState.matchingValues.forEachIndexed { index, value ->
                    val removeLabel = stringResource(R.string.matching_logic_value_remove, value)
                    QuickFilterChip(
                        label = value,
                        selected = false,
                        onClick = { onEvent(MatchingLogicContract.UiEvent.OnRemoveMatchingValue(index)) },
                        modifier = Modifier.semantics { contentDescription = removeLabel },
                        showDismissIcon = true,
                        role = Role.Button,
                    )
                }
            }
        }
        // The "any of these" explanation only matters once there is more than one value
        if (uiState.matchingValues.size >= 2) {
            Text(
                text = stringResource(R.string.matching_logic_values_help),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

/** The text input of the value list; Enter or the add button moves its text into a chip. */
@Composable
private fun MatchingValueField(
    uiState: MatchingLogicContract.UiState,
    onEvent: (MatchingLogicContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = uiState.matchingValue,
        onValueChange = { onEvent(MatchingLogicContract.UiEvent.OnMatchingValueChange(it)) },
        label = { Text(stringResource(R.string.matching_logic_value_label)) },
        isError = uiState.validationError != null,
        supportingText = uiState.validationError?.let { error ->
            { Text(text = error.asString(), modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        },
        placeholder = { Text(stringResource(R.string.matching_logic_value_hint)) },
        trailingIcon = {
            IconButton(
                onClick = { onEvent(MatchingLogicContract.UiEvent.OnAddMatchingValue) },
                enabled = uiState.matchingValue.isNotBlank(),
            ) {
                Icon(Icons.Default.Add, contentDescription = stringResource(R.string.matching_logic_value_add))
            }
        },
        modifier = modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = literalKeyboardOptions(ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onEvent(MatchingLogicContract.UiEvent.OnAddMatchingValue) }),
    )
}

/** Read-only labelled dropdown used by the content and extracted-value families. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> MatchingDropdown(
    label: String,
    selected: T,
    options: List<T>,
    onSelect: (T) -> Unit,
    displayName: @Composable (T) -> String,
    modifier: Modifier = Modifier,
    error: String? = null,
    supportingText: String? = null,
    fieldModifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { newExpanded -> expanded = newExpanded },
        modifier = modifier,
    ) {
        OutlinedTextField(
            value = displayName(selected),
            onValueChange = { /* Read-only */ },
            readOnly = true,
            isError = error != null,
            supportingText = (error ?: supportingText)?.let { { Text(it) } },
            label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = fieldModifier.menuAnchor(type = ExposedDropdownMenuAnchorType.PrimaryEditable),
        )

        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(displayName(option)) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun MatchingCondition.pickerLabel(): String = if (this == MatchingCondition.PACKAGE_NAME) {
    stringResource(R.string.condition_field_package_name_advanced)
} else {
    displayName()
}
