package dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.text.displayName
import dev.gaferneira.notificapp.domain.model.MatchingOperator

/** An operator together with whether it is its "does not ..." twin. */
internal data class OperatorChoice(val operator: MatchingOperator, val negate: Boolean)

/** A titled block of the operator menu. */
internal enum class OperatorGroup(val titleRes: Int, val choices: List<OperatorChoice>) {
    TEXT(
        R.string.matching_logic_operator_group_text,
        listOf(
            MatchingOperator.CONTAINS_WORD,
            MatchingOperator.CONTAINS,
            MatchingOperator.STARTS_WITH,
            MatchingOperator.ENDS_WITH,
            MatchingOperator.EQUALS,
        ).map { OperatorChoice(it, negate = false) },
    ),
    EXCLUDE(
        R.string.matching_logic_operator_group_exclude,
        listOf(
            MatchingOperator.CONTAINS_WORD,
            MatchingOperator.CONTAINS,
            MatchingOperator.STARTS_WITH,
            MatchingOperator.ENDS_WITH,
            MatchingOperator.EQUALS,
        ).map { OperatorChoice(it, negate = true) },
    ),
    ADVANCED(
        R.string.matching_logic_operator_group_advanced,
        listOf(OperatorChoice(MatchingOperator.REGEX_MATCH, false), OperatorChoice(MatchingOperator.REGEX_MATCH, true)),
    ),
}

/**
 * Operator picker with section headers (Text, Exclude, Advanced). Negation is part of the choice:
 * "does not contain" is just another entry, so the sheet needs no separate invert switch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OperatorDropdown(
    selected: OperatorChoice,
    onSelect: (OperatorChoice) -> Unit,
    modifier: Modifier = Modifier,
    allowNegation: Boolean = true,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }, modifier = modifier) {
        OutlinedTextField(
            value = selected.operator.displayName(selected.negate),
            onValueChange = { /* Read-only */ },
            readOnly = true,
            label = { Text(stringResource(R.string.rule_editor_operator)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier.menuAnchor(type = ExposedDropdownMenuAnchorType.PrimaryEditable),
        )

        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val groups = OperatorGroup.entries.filter { allowNegation || it != OperatorGroup.EXCLUDE }
            groups.forEachIndexed { index, group ->
                if (index > 0) HorizontalDivider()
                Text(
                    text = stringResource(group.titleRes),
                    style = MaterialTheme.typography.labelMedium,
                    color = NotificappTheme.tokens.colorScheme.primary,
                    modifier = Modifier
                        .padding(horizontal = NotificappTheme.tokens.spacing.lg, vertical = NotificappTheme.tokens.spacing.sm)
                        .semantics { heading() },
                )
                group.choices.filter { allowNegation || !it.negate }.forEach { choice ->
                    DropdownMenuItem(
                        text = { Text(choice.operator.displayName(choice.negate)) },
                        onClick = {
                            onSelect(choice)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OperatorDropdownPreview() {
    NotificappTheme {
        OperatorDropdown(
            selected = OperatorChoice(MatchingOperator.CONTAINS, negate = true),
            onSelect = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OperatorDropdownDarkPreview() {
    NotificappTheme(darkTheme = true) {
        OperatorDropdown(
            selected = OperatorChoice(MatchingOperator.CONTAINS_WORD, negate = false),
            onSelect = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}
