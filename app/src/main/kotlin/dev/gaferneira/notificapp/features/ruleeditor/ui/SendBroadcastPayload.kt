package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.BroadcastConfigProblem
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.ExtraDraft
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.TemplateTextEditor
import kotlinx.collections.immutable.ImmutableList

@Composable
internal fun BroadcastPayload(
    modifier: Modifier = Modifier,
    state: UiState,
    ruleFields: ImmutableList<RuleField>,
    onEvent: (UiEvent) -> Unit,
) {
    val resources = LocalResources.current
    val fieldNames = remember(ruleFields) { ruleFields.associate { it.id to it.name } }
    val rows = state.extras.filter { it != state.topicRow }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        BroadcastHeading(title = stringResource(R.string.broadcast_payload))
        if (state.preset == BroadcastPreset.NTFY) NtfyTopic(state = state, onEvent = onEvent)
        if (rows.isNotEmpty()) {
            GroupedListCard(items = rows) { row ->
                key(row.id) {
                    BroadcastValueRow(
                        row = row,
                        summary = broadcastValueSummary(row.value.text, fieldNames, resources::getString),
                        removable = row != state.messageRow,
                        onEvent = onEvent,
                    )
                }
            }
        }
        BroadcastPayloadErrors(state = state)
        if (state.preset != BroadcastPreset.NTFY || state.canAddValue) {
            TextButton(
                modifier = Modifier.testTag(RuleEditorTestTags.BROADCAST_ADD_VALUE),
                onClick = { onEvent(UiEvent.AddValue) },
                enabled = state.canAddValue,
            ) { Text(stringResource(R.string.broadcast_add_value)) }
        }
    }
}

@Composable
private fun BroadcastValueRow(
    modifier: Modifier = Modifier,
    row: ExtraDraft,
    summary: String,
    removable: Boolean,
    onEvent: (UiEvent) -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .clickable(role = Role.Button, onClick = { onEvent(UiEvent.EditValue(row.id)) })
            .padding(start = tokens.spacing.md, end = if (removable) tokens.spacing.xs else tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
    ) {
        Text(
            text = row.key,
            modifier = Modifier.weight(1f),
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = summary,
            modifier = Modifier.weight(2f),
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        if (removable) {
            IconButton(
                modifier = Modifier.testTag(RuleEditorTestTags.broadcastRemove(row.id)),
                onClick = { onEvent(UiEvent.RemoveValue(row.id)) },
            ) {
                val name = row.key.ifBlank { stringResource(R.string.broadcast_value).lowercase() }
                Icon(Icons.Default.DeleteOutline, contentDescription = stringResource(R.string.broadcast_remove_value, name))
            }
        }
    }
}

@Composable
internal fun BroadcastValueDialog(
    modifier: Modifier = Modifier,
    state: UiState,
    ruleFields: ImmutableList<RuleField>,
    onEvent: (UiEvent) -> Unit,
) {
    val editor = state.valueEditor ?: return
    val row = editor.row
    val problem = state.editorProblem
    val adding = state.extras.none { it.id == row.id }
    val onDismiss = { onEvent(UiEvent.CancelValue) }
    AlertDialog(
        modifier = modifier,
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (adding) R.string.broadcast_add_value else R.string.broadcast_edit_value)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md),
            ) {
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth().testTag(RuleEditorTestTags.broadcastKey(row.id)),
                    value = row.key,
                    onValueChange = { onEvent(UiEvent.ChangeKey(it)) },
                    label = { Text(stringResource(R.string.broadcast_key)) },
                    singleLine = true,
                    readOnly = editor.fixedKey,
                    isError = problem?.keyErrorString() != null,
                    supportingText = problem?.keyErrorString()?.let { { Text(stringResource(it)) } },
                )
                val messageMissing = problem == BroadcastConfigProblem.NTFY_MESSAGE_REQUIRED
                TemplateTextEditor(
                    modifier = Modifier.testTag(RuleEditorTestTags.broadcastValue(row.id)),
                    value = row.value,
                    onValueChange = { onEvent(UiEvent.ChangeValue(it)) },
                    ruleFields = ruleFields,
                    label = stringResource(R.string.broadcast_value),
                    isError = messageMissing,
                    supportingText = if (messageMissing) stringResource(R.string.broadcast_message_required) else null,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = problem == null, onClick = { onEvent(UiEvent.SaveValue) }) {
                Text(stringResource(R.string.broadcast_save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.rule_editor_action_cancel)) } },
    )
}

private fun BroadcastConfigProblem.keyErrorString(): Int? = when (this) {
    BroadcastConfigProblem.BLANK_EXTRA_KEY -> R.string.broadcast_blank_key
    BroadcastConfigProblem.DUPLICATE_EXTRA_KEY -> R.string.broadcast_duplicate_key
    else -> null
}

@Composable
private fun BroadcastPayloadErrors(modifier: Modifier = Modifier, state: UiState) {
    val errors = state.problems.mapNotNull { problem ->
        when (problem) {
            BroadcastConfigProblem.NTFY_MESSAGE_REQUIRED -> R.string.broadcast_message_required
            BroadcastConfigProblem.NTFY_PACKAGE_REQUIRED -> R.string.broadcast_ntfy_package_required
            else -> problem.keyErrorString()
        }
    }
    if (errors.isNotEmpty()) {
        Column(modifier = modifier) {
            errors.forEach { BroadcastError(message = stringResource(it)) }
        }
    }
}

@Composable
private fun NtfyTopic(modifier: Modifier = Modifier, state: UiState, onEvent: (UiEvent) -> Unit) {
    val topic = state.topicRow?.value?.text.orEmpty()
    BroadcastLineField(
        modifier = modifier.testTag(RuleEditorTestTags.BROADCAST_TOPIC),
        value = topic,
        label = stringResource(R.string.broadcast_topic),
        error = when {
            state.showTopicError -> stringResource(R.string.broadcast_topic_required)
            state.topicInvalid -> stringResource(R.string.broadcast_topic_invalid)
            else -> null
        },
        helper = stringResource(R.string.broadcast_topic_helper),
        onChange = { onEvent(UiEvent.ChangeTopic(it)) },
        trailing = {
            Row {
                IconButton(
                    modifier = Modifier.testTag(RuleEditorTestTags.BROADCAST_GENERATE_TOPIC),
                    onClick = { onEvent(UiEvent.GenerateTopic) },
                ) { Icon(Icons.Default.AutoAwesome, contentDescription = stringResource(R.string.broadcast_generate)) }
                IconButton(onClick = { onEvent(UiEvent.CopyTopic) }, enabled = topic.isNotBlank()) {
                    Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.broadcast_copy_topic))
                }
            }
        },
    )
}

@Composable
internal fun BroadcastLineField(
    modifier: Modifier = Modifier,
    value: String,
    label: String,
    onChange: (String) -> Unit,
    helper: String? = null,
    error: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(label) },
        singleLine = true,
        isError = error != null,
        supportingText = if (error == null && helper == null) {
            null
        } else {
            (
                {
                    Column {
                        if (error != null) BroadcastError(message = error)
                        if (helper != null) Text(helper, color = NotificappTheme.tokens.colors.textSecondary)
                    }
                }
                )
        },
        trailingIcon = trailing,
    )
}

@Composable
internal fun BroadcastError(modifier: Modifier = Modifier, message: String) {
    Text(message, modifier = modifier, color = NotificappTheme.tokens.colorScheme.error, style = MaterialTheme.typography.bodySmall)
}
