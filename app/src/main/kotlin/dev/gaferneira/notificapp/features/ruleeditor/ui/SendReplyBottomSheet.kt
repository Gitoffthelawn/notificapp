package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.getSendReplyTemplate
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.TemplateTextEditor
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import java.util.UUID

/**
 * Type-scoped sheet for the Send reply (BETA) action. Mirrors [ReadAloudBottomSheet]'s
 * self-contained shape - no dedicated ViewModel/Contract - reusing [TemplateTextEditor] for the
 * same `{{token}}` placeholder syntax. Surfaces a [BetaBadge] plus a one-line notice: this action
 * only works on apps that expose an Android direct-reply action, and silently does nothing
 * otherwise (surfaced as a SKIPPED outcome in the notification detail, never a crash).
 *
 * @param initial The action being edited, or null when adding a new one
 * @param ruleFields The rule's currently-defined extraction fields, for the insert-field chips
 */
@Composable
fun SendReplyBottomSheet(
    initial: RuleAction?,
    ruleFields: ImmutableList<RuleField>,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
) {
    var fieldValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        val text = initial?.getSendReplyTemplate().orEmpty()
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(text.length)))
    }

    ActionConfigSheet(
        title = stringResource(R.string.action_type_send_reply_label),
        description = stringResource(ActionType.SEND_REPLY.ui().descriptionRes),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        onConfirm = if (fieldValue.text.isNotBlank()) {
            {
                onSave(
                    RuleAction.createSendReply(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        template = fieldValue.text,
                        isEnabled = initial?.isEnabled ?: true,
                    ),
                )
            }
        } else {
            null
        },
        onDismiss = onDismiss,
    ) {
        SendReplySheetContent(
            fieldValue = fieldValue,
            onValueChange = { fieldValue = it },
            ruleFields = ruleFields,
        )
    }
}

/** Beta badge and best-effort notice, then the template editor: the body shared by the sheet and its previews. */
@Composable
private fun ColumnScope.SendReplySheetContent(
    fieldValue: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    ruleFields: ImmutableList<RuleField>,
) {
    Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        BetaBadge()
        Text(
            text = stringResource(R.string.send_reply_best_effort_note),
            style = MaterialTheme.typography.bodySmall,
            color = NotificappTheme.tokens.colors.textSecondary,
        )
    }
    TemplateTextEditor(
        value = fieldValue,
        onValueChange = onValueChange,
        ruleFields = ruleFields,
        label = stringResource(R.string.send_reply_text),
        placeholder = stringResource(R.string.send_reply_text_hint),
    )
}

@Composable
private fun SendReplyBottomSheetPreviewContent() {
    NotificappTheme {
        SheetScaffold(
            title = stringResource(R.string.action_type_send_reply_label),
            subtitle = stringResource(ActionType.SEND_REPLY.ui().descriptionRes),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
            modifier = Modifier.background(NotificappTheme.tokens.colorScheme.surfaceContainerLow),
        ) {
            SendReplySheetContent(
                fieldValue = TextFieldValue("Got it, thanks {{field.2}}"),
                onValueChange = {},
                ruleFields = persistentListOf(
                    RuleField(id = "1", name = "Amount", method = ExtractionMethod.RegexPattern("\\d+(\\.\\d+)?")),
                    RuleField(id = "2", name = "Sender", method = ExtractionMethod.LineExtraction(10)),
                ),
            )
        }
    }
}

@Preview(showBackground = true, name = "Send reply sheet")
@Preview(showBackground = true, name = "Send reply sheet - Font 2x", fontScale = 2f)
@Preview(showBackground = true, name = "Send reply sheet - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun SendReplyBottomSheetPreview() = SendReplyBottomSheetPreviewContent()
