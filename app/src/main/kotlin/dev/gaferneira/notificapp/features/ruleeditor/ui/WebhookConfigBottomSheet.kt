package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.CheckboxRow
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.SegmentedTabs
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappStyles
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.ui
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.HttpMethod
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.domain.model.RuleField.ExtractionMethod
import dev.gaferneira.notificapp.domain.model.WEBHOOK_ALL_BUILTINS
import dev.gaferneira.notificapp.domain.model.Webhook
import dev.gaferneira.notificapp.domain.model.WebhookPayloadMode
import dev.gaferneira.notificapp.features.ruleeditor.contract.WebhookConfigContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.WebhookConfigContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.WebhookConfigContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.domain.WebhookConfigUiModel
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.TemplateFieldChipRow
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.WebhookConfigViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/**
 * Type-scoped sheet for the Send Webhook action: pick (or inline-create) a target webhook, choose
 * a payload-authoring mode (field checklist or custom JSON template), and preview the resulting
 * payload. State lives in [WebhookConfigViewModel]; the action is only committed to the rule when
 * the sheet's Add/Update button is tapped (per the rule-action-authoring spec's "config committed
 * only on confirm" requirement).
 *
 * @param initial The action being edited, or null when adding a new one
 * @param ruleFields The rule's currently-defined extraction fields, for the checklist/insert-field chips
 */
@Composable
fun WebhookConfigBottomSheet(
    initial: RuleAction?,
    ruleFields: ImmutableList<RuleField>,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: WebhookConfigViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { viewModel.onEvent(UiEvent.Initialize(initial, ruleFields)) }

    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.ConfirmSave -> onSave(effect.action)
        }
    }

    ActionConfigSheet(
        title = stringResource(R.string.action_type_webhook_label),
        description = stringResource(ActionType.SEND_WEBHOOK.ui().descriptionRes),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        onConfirm = if (uiState.canConfirm) {
            { viewModel.onEvent(UiEvent.OnConfirmClicked) }
        } else {
            null
        },
        onDismiss = {
            viewModel.onEvent(UiEvent.OnSheetDismissed)
            onDismiss()
        },
    ) {
        WebhookConfigSheetBody(uiState = uiState, onEvent = viewModel::onEvent)
    }
}

/**
 * The sheet's scrollable body, split out of [WebhookConfigBottomSheet] so it can be rendered with
 * a fixed [UiState] - without a [WebhookConfigViewModel] - for [WebhookConfigBottomSheetPreview].
 */
@Composable
private fun WebhookConfigSheetBody(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.lg)) {
        WebhookPickerSection(uiState = uiState, onEvent = onEvent)

        if (uiState.selectedWebhookMethod == HttpMethod.GET) {
            Text(
                text = stringResource(R.string.webhook_get_notice),
                style = MaterialTheme.typography.bodySmall,
                color = NotificappTheme.tokens.colors.textSecondary,
            )
        } else {
            PayloadModeToggle(mode = uiState.config.mode, onEvent = onEvent)

            when (uiState.config.mode) {
                WebhookPayloadMode.FIELDS -> FieldChecklistSection(uiState = uiState, onEvent = onEvent)
                WebhookPayloadMode.TEMPLATE -> TemplateEditorSection(uiState = uiState, onEvent = onEvent)
            }

            PreviewSection(uiState = uiState, onEvent = onEvent)
        }
    }
}

/** Existing-webhook radio list plus a "New webhook" row that navigates to `WebhookEditorScreen`. */
@Composable
private fun WebhookPickerSection(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        SectionLabel(text = stringResource(R.string.webhook_section_title))

        if (uiState.config.pendingWebhookRef != null) {
            WebhookPickerRow(
                label = stringResource(R.string.webhook_template_target),
                supportingText = stringResource(R.string.webhook_template_target_pending),
                selected = true,
                onClick = {},
            )
        }

        uiState.webhooks.forEach { webhook ->
            WebhookPickerRow(
                label = webhook.name,
                supportingText = webhook.url,
                selected = webhook.id == uiState.config.webhookId,
                onClick = { onEvent(UiEvent.OnWebhookSelected(webhook.id)) },
            )
        }

        OutlinedButton(
            onClick = { onEvent(UiEvent.OnCreateWebhookClicked) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Default.Add, contentDescription = null)
            Spacer(modifier = Modifier.width(tokens.spacing.sm))
            Text(stringResource(R.string.webhook_new))
        }
    }
}

@Composable
private fun WebhookPickerRow(
    modifier: Modifier = Modifier,
    label: String,
    supportingText: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = tokens.spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(text = label, style = MaterialTheme.typography.bodyLarge, color = tokens.colors.textPrimary)
            Text(
                text = supportingText,
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}

@Composable
private fun PayloadModeToggle(
    mode: WebhookPayloadMode,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedTabs(
        labels = listOf(stringResource(R.string.webhook_mode_fields), stringResource(R.string.webhook_mode_template)),
        selectedIndex = if (mode == WebhookPayloadMode.FIELDS) 0 else 1,
        onSelect = { onEvent(UiEvent.OnModeChanged(if (it == 0) WebhookPayloadMode.FIELDS else WebhookPayloadMode.TEMPLATE)) },
        modifier = modifier,
    )
}

/** FIELDS-mode checklist: built-in tokens plus the rule's extraction fields (or an empty-state hint). */
@Composable
private fun FieldChecklistSection(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        Column {
            SectionLabel(text = stringResource(R.string.webhook_notification_fields))
            WEBHOOK_ALL_BUILTINS.forEach { token ->
                CheckboxRow(
                    label = token,
                    checked = token in uiState.config.selectedBuiltins,
                    onCheckedChange = { checked -> onEvent(UiEvent.OnBuiltinToggled(token, checked)) },
                )
            }
        }

        Column {
            SectionLabel(text = stringResource(R.string.webhook_extracted_fields))
            if (uiState.ruleFields.isEmpty()) {
                Text(
                    text = stringResource(R.string.webhook_no_extracted_fields),
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.colors.textSecondary,
                    modifier = Modifier.padding(top = tokens.spacing.xs),
                )
            } else {
                uiState.ruleFields.forEach { field ->
                    CheckboxRow(
                        label = field.name,
                        checked = field.id in uiState.config.selectedFieldIds,
                        onCheckedChange = { checked -> onEvent(UiEvent.OnFieldToggled(field.id, checked)) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = NotificappTheme.tokens.colors.textSecondary,
        modifier = modifier,
    )
}

/**
 * TEMPLATE-mode JSON body editor with an "Insert field" chip row that inserts `{{token}}` at the
 * text field's current cursor position - the primary authoring path.
 */
@Composable
private fun TemplateEditorSection(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var fieldValue by remember(uiState.actionId, uiState.isEditing) {
        val text = uiState.config.template
        mutableStateOf(TextFieldValue(text = text, selection = TextRange(text.length)))
    }

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.xs)) {
            SectionLabel(text = stringResource(R.string.rule_editor_insert_field))
            TemplateFieldChipRow(
                ruleFields = uiState.ruleFields,
                onTokenSelected = { token ->
                    val insertion = "{{$token}}"
                    val selection = fieldValue.selection
                    val newText = fieldValue.text.replaceRange(selection.start, selection.end, insertion)
                    fieldValue = TextFieldValue(text = newText, selection = TextRange(selection.start + insertion.length))
                    onEvent(UiEvent.OnTemplateChanged(newText))
                },
            )
        }

        OutlinedTextField(
            value = fieldValue,
            onValueChange = {
                fieldValue = it
                onEvent(UiEvent.OnTemplateChanged(it.text))
            },
            label = { Text(stringResource(R.string.webhook_json_template)) },
            placeholder = { Text("""{ "merchant": "{{field.<id>}}" }""") }, // i18n-ignore: technical JSON sample
            modifier = Modifier.fillMaxWidth(),
            minLines = 4,
        )
    }
}

/** "Preview payload" button rendering the built JSON, surfacing unknown-token/invalid-JSON warnings. */
@Composable
private fun PreviewSection(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
        OutlinedButton(
            onClick = { onEvent(UiEvent.OnPreviewClicked) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(imageVector = Icons.Default.Check, contentDescription = null)
            Spacer(modifier = Modifier.width(tokens.spacing.sm))
            Text(stringResource(R.string.webhook_preview_payload))
        }

        val previewJson = uiState.previewJson
        if (previewJson != null) {
            NotificappCard(style = NotificappStyles.innerPanelStyle) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.webhook_payload_preview_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.colors.textPrimary,
                    )
                    IconButton(onClick = { onEvent(UiEvent.OnDismissPreview) }) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            modifier = Modifier.size(tokens.sizes.iconSmall),
                            contentDescription = stringResource(R.string.webhook_dismiss_preview_cd),
                        )
                    }
                }
                Text(text = previewJson, style = MaterialTheme.typography.bodySmall, color = tokens.colors.textPrimary)
                uiState.previewWarning?.let { warning ->
                    Text(
                        text = warning.asString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.colorScheme.error,
                        modifier = Modifier.padding(top = tokens.spacing.sm),
                    )
                }
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WebhookPickerSectionPreview() {
    NotificappTheme {
        WebhookPickerSection(
            uiState = UiState(
                webhooks = persistentListOf(
                    Webhook(name = "Home Assistant", url = "http://homeassistant.local:8123/api/webhook/abc"),
                ),
            ),
            onEvent = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FieldChecklistSectionEmptyPreview() {
    NotificappTheme {
        FieldChecklistSection(
            uiState = UiState(),
            onEvent = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun FieldChecklistSectionPreview() {
    NotificappTheme {
        FieldChecklistSection(
            uiState = UiState(
                ruleFields = persistentListOf(
                    RuleField(id = "1", name = "Merchant", method = ExtractionMethod.LineExtraction(10)),
                    RuleField(id = "2", name = "Amount", method = ExtractionMethod.RegexPattern("\\d+(\\.\\d+)?")),
                ),
            ),
            onEvent = {},
            modifier = Modifier.padding(NotificappTheme.tokens.spacing.lg),
        )
    }
}

private fun previewSheetUiState() = UiState(
    webhooks = persistentListOf(
        Webhook(name = "Home Assistant", url = "http://homeassistant.local:8123/api/webhook/abc"),
    ),
    config = WebhookConfigUiModel(
        webhookId = "1",
        selectedBuiltins = setOf(WEBHOOK_ALL_BUILTINS.first()),
    ),
    ruleFields = persistentListOf(
        RuleField(id = "1", name = "Merchant", method = ExtractionMethod.LineExtraction(10)),
    ),
)

@Composable
private fun WebhookConfigBottomSheetPreviewContent(uiState: UiState = previewSheetUiState()) {
    NotificappTheme {
        SheetScaffold(
            title = stringResource(R.string.action_type_webhook_label),
            subtitle = stringResource(ActionType.SEND_WEBHOOK.ui().descriptionRes),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = uiState.isEditing), onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
            modifier = Modifier.background(NotificappTheme.tokens.colorScheme.surfaceContainerLow),
        ) {
            WebhookConfigSheetBody(uiState = uiState, onEvent = {})
        }
    }
}

@Preview(showBackground = true, name = "Send webhook sheet")
@Composable
private fun WebhookConfigBottomSheetPreview() = WebhookConfigBottomSheetPreviewContent()

@Preview(showBackground = true, name = "Send webhook sheet - Dark", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun WebhookConfigBottomSheetPreviewDark() = WebhookConfigBottomSheetPreviewContent()

@Preview(showBackground = true, name = "Send webhook sheet - Pending template webhook")
@Preview(
    showBackground = true,
    name = "Send webhook sheet - Pending template webhook - Dark",
    uiMode = Configuration.UI_MODE_NIGHT_YES,
)
@Composable
private fun WebhookConfigBottomSheetPendingPreview() = WebhookConfigBottomSheetPreviewContent(
    uiState = previewSheetUiState().copy(
        isEditing = true,
        config = WebhookConfigUiModel(
            pendingWebhookRef = "webhook-1",
            mode = WebhookPayloadMode.TEMPLATE,
            template = """{"message":"{{content}}"}""",
        ),
    ),
)
