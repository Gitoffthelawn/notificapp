package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.RuleField
import kotlinx.collections.immutable.ImmutableList

/**
 * Template editor shared by the action sheets whose config is a `{{token}}` template (Read aloud,
 * Copy to clipboard, Send reply): an "Insert field" chip row that inserts the chosen token at the
 * cursor of the multi-line text field below it.
 */
@Composable
fun TemplateTextEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    ruleFields: ImmutableList<RuleField>,
    label: String,
    placeholder: String? = null,
    modifier: Modifier = Modifier,
    supportingText: String? = null,
    isError: Boolean = false,
    useFieldMenu: Boolean = false,
    singleLine: Boolean = false,
) {
    val tokens = NotificappTheme.tokens
    val insertToken: (String) -> Unit = { token ->
        val insertion = "{{$token}}"
        val selection = value.selection
        onValueChange(
            TextFieldValue(
                text = value.text.replaceRange(selection.min, selection.max, insertion),
                selection = TextRange(selection.min + insertion.length),
            ),
        )
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        if (!useFieldMenu) {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
                Text(
                    text = stringResource(R.string.rule_editor_insert_field),
                    style = MaterialTheme.typography.labelLarge,
                    color = tokens.colors.textSecondary,
                )
                TemplateFieldChipRow(ruleFields = ruleFields, onTokenSelected = insertToken)
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            label = { Text(label) },
            placeholder = placeholder?.let { { Text(it) } },
            supportingText = supportingText?.let { { Text(it) } },
            isError = isError,
            modifier = Modifier.fillMaxWidth(),
            singleLine = singleLine,
            minLines = if (singleLine) 1 else 2,
        )
        if (useFieldMenu) TemplateFieldMenu(ruleFields = ruleFields, onTokenSelected = insertToken)
    }
}

@Composable
private fun TemplateFieldMenu(
    modifier: Modifier = Modifier,
    ruleFields: ImmutableList<RuleField>,
    onTokenSelected: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        TextButton(onClick = { expanded = true }, contentPadding = PaddingValues()) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                modifier = Modifier.padding(end = NotificappTheme.tokens.spacing.xs),
            )
            Text(stringResource(R.string.rule_editor_insert_field))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            templateFieldOptions(ruleFields).forEach { (token, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        expanded = false
                        onTokenSelected(token)
                    },
                )
            }
        }
    }
}
