package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.HowItWorksSection
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ALL_BUILTINS
import dev.gaferneira.notificapp.domain.model.getCopyToClipboardTemplate
import dev.gaferneira.notificapp.features.ruleeditor.domain.ClipboardSource
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.TemplateTextEditor
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/**
 * Type-scoped sheet for the Copy to clipboard action. Owns its own state (mirroring
 * [FlashBottomSheet]'s self-contained shape - no dedicated ViewModel/Contract). The user picks a
 * [ClipboardSource] (one extraction field, one built-in, or custom text); a field/built-in is stored
 * as exactly one `{{token}}` template and [Custom][ClipboardSource.Custom] shows [TemplateTextEditor]
 * so the `{{token}}` syntax is identical to `SEND_WEBHOOK`'s TEMPLATE mode. A switch controls the
 * confirmation toast. On confirm it builds a `COPY_TO_CLIPBOARD` [RuleAction] and hands it back.
 *
 * @param initial The action being edited, or null when adding a new one
 * @param ruleFields The rule's currently-defined extraction fields, offered as sources and chips
 */
@Composable
fun CopyToClipboardBottomSheet(
    initial: RuleAction?,
    ruleFields: ImmutableList<RuleField>,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var source by rememberSaveable(stateSaver = ClipboardSourceSaver) {
        mutableStateOf(ClipboardSource.fromTemplate(initial?.getCopyToClipboardTemplate().orEmpty(), ruleFields))
    }
    var customValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = (source as? ClipboardSource.Custom)?.template.orEmpty()
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(text.length)))
    }
    val template = if (source is ClipboardSource.Custom) customValue.text else source.toTemplate()

    ActionConfigSheet(
        title = stringResource(R.string.action_type_copy_to_clipboard_label),
        description = stringResource(ActionType.COPY_TO_CLIPBOARD.ui().descriptionRes),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        onConfirm = if (template.isNotBlank()) {
            {
                onSave(
                    RuleAction.createCopyToClipboard(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        template = template,
                        isEnabled = initial?.isEnabled ?: true,
                    ),
                )
            }
        } else {
            null
        },
        onDismiss = onDismiss,
    ) {
        ClipboardSourceSelector(
            source = source,
            ruleFields = ruleFields,
            onSelect = { selected ->
                source = selected
            },
        )
        if (source is ClipboardSource.Custom) {
            TemplateTextEditor(
                value = customValue,
                onValueChange = { customValue = it },
                ruleFields = ruleFields,
                label = stringResource(R.string.copy_to_clipboard_text),
                placeholder = stringResource(R.string.copy_to_clipboard_hint),
            )
        }
        HowItWorksSection(
            paragraphs = listOfNotNull(
                stringResource(R.string.copy_to_clipboard_help_blank),
                stringResource(R.string.copy_to_clipboard_help_sensitive).takeIf { Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU },
            ),
        )
    }
}

/** Radio list: one option per rule field, one per built-in token, then "Custom text". */
@Composable
private fun ClipboardSourceSelector(
    source: ClipboardSource,
    ruleFields: ImmutableList<RuleField>,
    onSelect: (ClipboardSource) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.copy_to_clipboard_source_label),
            style = MaterialTheme.typography.labelLarge,
            color = tokens.colors.textSecondary,
        )
        ruleFields.forEach { field ->
            val option = ClipboardSource.Field(field.id)
            SourceOptionRow(label = field.name, selected = source == option, onClick = { onSelect(option) })
        }
        WEBHOOK_ALL_BUILTINS.forEach { name ->
            val option = ClipboardSource.Builtin(name)
            SourceOptionRow(label = name, selected = source == option, onClick = { onSelect(option) })
        }
        SourceOptionRow(
            label = stringResource(R.string.copy_to_clipboard_source_custom),
            selected = source is ClipboardSource.Custom,
            onClick = { onSelect(source as? ClipboardSource.Custom ?: ClipboardSource.Custom("")) },
        )
    }
}

@Composable
private fun SourceOptionRow(label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tokens.colors.textPrimary)
    }
}

/** Saves a [ClipboardSource] as a (kind, value) pair so it survives activity recreation. */
internal val ClipboardSourceSaver: Saver<ClipboardSource, Any> = listSaver(
    save = { source ->
        when (source) {
            is ClipboardSource.Field -> listOf("field", source.fieldId)
            is ClipboardSource.Builtin -> listOf("builtin", source.name)
            is ClipboardSource.Custom -> listOf("custom", source.template)
        }
    },
    restore = { saved ->
        when (saved[0]) {
            "field" -> ClipboardSource.Field(saved[1])
            "builtin" -> ClipboardSource.Builtin(saved[1])
            else -> ClipboardSource.Custom(saved[1])
        }
    },
)

private val previewFields = persistentListOf(
    RuleField(id = "1", name = "Code", method = ExtractionMethod.RegexPattern("\\d{6}")),
    RuleField(id = "2", name = "Sender", method = ExtractionMethod.LineExtraction(10)),
)

@Composable
private fun CopyToClipboardBottomSheetPreviewContent(source: ClipboardSource) {
    NotificappTheme {
        SheetScaffold(
            title = stringResource(R.string.action_type_copy_to_clipboard_label),
            subtitle = stringResource(ActionType.COPY_TO_CLIPBOARD.ui().descriptionRes),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
            modifier = Modifier.background(NotificappTheme.tokens.colorScheme.surfaceContainerLow),
        ) {
            ClipboardSourceSelector(source = source, ruleFields = previewFields, onSelect = {})
            if (source is ClipboardSource.Custom) {
                TemplateTextEditor(
                    value = TextFieldValue(source.template),
                    onValueChange = {},
                    ruleFields = previewFields,
                    label = stringResource(R.string.copy_to_clipboard_text),
                    placeholder = stringResource(R.string.copy_to_clipboard_hint),
                )
            }
        }
    }
}

@Preview(showBackground = true, name = "Copy to clipboard sheet")
@Preview(showBackground = true, name = "Copy to clipboard sheet - Font 2x", fontScale = 2f)
@Preview(showBackground = true, name = "Copy to clipboard sheet - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun CopyToClipboardBottomSheetPreview() = CopyToClipboardBottomSheetPreviewContent(ClipboardSource.Field("1"))

@Preview(showBackground = true, name = "Copy to clipboard sheet - Custom")
@Composable
private fun CopyToClipboardBottomSheetCustomPreview() = CopyToClipboardBottomSheetPreviewContent(ClipboardSource.Custom("Code: {{field.1}}"))
