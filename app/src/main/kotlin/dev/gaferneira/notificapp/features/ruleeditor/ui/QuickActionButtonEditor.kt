package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.IconBadge
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mapping.defaultLabelRes
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.ButtonDraft
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.Move
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.Param
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.contract.editorParams
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.TemplateTextEditor
import dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata.MatchingDropdown
import kotlinx.collections.immutable.ImmutableList

/** A button's own label, or the default label of its kind. */
@Composable
internal fun QuickActionButton.displayLabel(): String = label?.takeIf { it.isNotBlank() } ?: stringResource(kind.defaultLabelRes())

/**
 * One button of the sheet as a card: collapsed it shows the kind icon, title and a one-line summary;
 * expanded it also shows the order controls and the edit fields.
 */
@Composable
internal fun QuickActionButtonEditor(
    modifier: Modifier = Modifier,
    draft: ButtonDraft,
    position: Int,
    state: UiState,
    ruleFields: ImmutableList<RuleField>,
    onEvent: (UiEvent) -> Unit,
) {
    val tokens = NotificappTheme.tokens
    val (id, button) = draft
    val expanded = state.expandedButtonId == id
    val visibleError = state.firstVisibleError(draft)?.asString()
    val needsSetup = visibleError == null && draft.firstError(state.fieldIds) != null
    NotificappCard(modifier = modifier) {
        ButtonHeader(
            button = button,
            summary = visibleError
                ?: if (needsSetup) stringResource(R.string.quick_actions_needs_setup) else button.summary(ruleFields),
            isError = visibleError != null,
            expanded = expanded,
            onToggle = { onEvent(UiEvent.ToggleButton(id)) },
        )
        if (expanded) {
            Column(
                modifier = Modifier.padding(top = tokens.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(tokens.spacing.md),
            ) {
                ButtonControls(
                    kind = button.kind,
                    kindDescription = stringResource(button.kind.descriptionRes()),
                    position = position,
                    buttonCount = state.buttons.size,
                    onSelectKind = { onEvent(UiEvent.SelectKind(id, it)) },
                    onMove = { onEvent(UiEvent.MoveButton(id, it)) },
                    onRemove = { onEvent(UiEvent.RemoveButton(id)) },
                )
                OutlinedTextField(
                    modifier = Modifier.fillMaxWidth(),
                    value = button.label.orEmpty(),
                    onValueChange = { onEvent(UiEvent.ChangeLabel(id, it)) },
                    label = { Text(stringResource(R.string.quick_actions_button_label)) },
                    placeholder = { Text(stringResource(button.kind.defaultLabelRes())) },
                    supportingText = { Text(stringResource(R.string.quick_actions_button_label_helper)) },
                    singleLine = true,
                )
                button.kind.editorParams().forEach { param ->
                    key(param) {
                        ButtonParamField(
                            kind = button.kind,
                            param = param,
                            value = draft.value(param),
                            error = state.visibleError(draft, param)?.asString(),
                            ruleFields = ruleFields,
                            onChange = { onEvent(UiEvent.ChangeParam(id, param, it)) },
                            onTouched = { onEvent(UiEvent.TouchParam(id, param)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ButtonHeader(
    modifier: Modifier = Modifier,
    button: QuickActionButton,
    summary: String?,
    isError: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .clickable(role = Role.Button, onClick = onToggle),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBadge(icon = button.kind.icon())
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = button.displayLabel(),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isError) tokens.colorScheme.error else tokens.colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Icon(
            imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
            contentDescription = stringResource(if (expanded) R.string.quick_actions_collapse else R.string.quick_actions_expand),
            tint = tokens.colors.textMuted,
        )
    }
}

@Composable
private fun ButtonControls(
    modifier: Modifier = Modifier,
    kind: QuickActionKind,
    kindDescription: String,
    position: Int,
    buttonCount: Int,
    onSelectKind: (QuickActionKind) -> Unit,
    onMove: (Move) -> Unit,
    onRemove: () -> Unit,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            QuickActionKindPicker(
                label = stringResource(R.string.quick_actions_change_kind),
                position = position,
                selected = kind,
                onSelect = onSelectKind,
            )
            Spacer(modifier = Modifier.weight(1f))
            IconButton(onClick = { onMove(Move.UP) }, enabled = position > 0) {
                Icon(Icons.Default.KeyboardArrowUp, contentDescription = stringResource(R.string.quick_actions_move_up))
            }
            IconButton(onClick = { onMove(Move.DOWN) }, enabled = position < buttonCount - 1) {
                Icon(Icons.Default.KeyboardArrowDown, contentDescription = stringResource(R.string.quick_actions_move_down))
            }
            IconButton(onClick = onRemove) {
                Icon(Icons.Default.Close, contentDescription = stringResource(R.string.quick_actions_remove_button))
            }
        }
        Text(text = kindDescription, style = MaterialTheme.typography.bodySmall, color = NotificappTheme.tokens.colors.textSecondary)
    }
}

/**
 * A text button that opens a dialog listing every [QuickActionKind] with its icon and a one-line
 * description. Used both to pick the kind of a new button and to change the kind of an existing one
 * ([selected] marks the current kind).
 */
@Composable
internal fun QuickActionKindPicker(
    modifier: Modifier = Modifier,
    buttonModifier: Modifier = Modifier,
    label: String,
    position: Int,
    enabled: Boolean = true,
    selected: QuickActionKind? = null,
    onSelect: (QuickActionKind) -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(
        modifier = modifier.then(buttonModifier),
        onClick = { open = true },
        enabled = enabled,
        contentPadding = PaddingValues(),
    ) {
        Text(label)
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(stringResource(R.string.quick_actions_choose_kind)) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    QuickActionKind.entries.forEach { kind ->
                        SheetOptionRow(
                            modifier = Modifier.testTag(RuleEditorTestTags.quickActionKind(position, kind.key)),
                            icon = kind.icon(),
                            title = stringResource(kind.defaultLabelRes()),
                            supportingText = stringResource(kind.descriptionRes()),
                            selected = selected?.let { it == kind },
                            onClick = {
                                open = false
                                onSelect(kind)
                            },
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.rule_editor_action_cancel)) } },
        )
    }
}

@Composable
private fun ButtonParamField(
    modifier: Modifier = Modifier,
    kind: QuickActionKind,
    param: Param,
    value: String,
    error: String?,
    ruleFields: ImmutableList<RuleField>,
    onChange: (String) -> Unit,
    onTouched: () -> Unit,
) {
    val label = stringResource(param.labelRes(kind))
    val helper = stringResource(param.helperRes())
    when (param) {
        Param.DATE, Param.TIME ->
            CalendarFieldDropdown(
                modifier = modifier,
                label = label,
                fieldId = value,
                fields = ruleFields,
                optional = param == Param.TIME,
                error = error,
                helper = helper,
                onSelect = onChange,
            )
        Param.DURATION ->
            OutlinedTextField(
                modifier = modifier.fillMaxWidth().onFocusLost(onTouched),
                value = value,
                onValueChange = onChange,
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                isError = error != null,
                supportingText = { Text(error ?: helper) },
            )
        else ->
            QuickActionsTemplateField(
                modifier = modifier,
                text = value,
                ruleFields = ruleFields,
                label = label,
                placeholder = param.placeholderRes(kind)?.let { stringResource(it) },
                supportingText = error ?: helper,
                isError = error != null,
                onTextChange = onChange,
                onTouched = onTouched,
            )
    }
}

@Composable
private fun CalendarFieldDropdown(
    modifier: Modifier = Modifier,
    label: String,
    fieldId: String,
    fields: ImmutableList<RuleField>,
    optional: Boolean,
    error: String?,
    helper: String,
    onSelect: (String) -> Unit,
) {
    MatchingDropdown(
        modifier = modifier.fillMaxWidth(),
        fieldModifier = Modifier.fillMaxWidth(),
        label = label,
        selected = fieldId,
        options =
        buildList {
            if (optional) add("")
            addAll(fields.map { it.id })
        },
        onSelect = onSelect,
        displayName = { id ->
            if (id.isEmpty() && optional) {
                stringResource(R.string.quick_actions_no_time_field)
            } else {
                fields.firstOrNull { it.id == id }?.name.orEmpty()
            }
        },
        error = error,
        supportingText = helper,
    )
}

// Keep cursor and IME composition local while the ViewModel owns the template text.
@Composable
internal fun QuickActionsTemplateField(
    modifier: Modifier = Modifier,
    text: String,
    ruleFields: ImmutableList<RuleField>,
    label: String,
    placeholder: String? = null,
    supportingText: String? = null,
    isError: Boolean = false,
    onTouched: () -> Unit = {},
    onTextChange: (String) -> Unit,
) {
    var editingValue by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(text, selection = TextRange(text.length)))
    }
    TemplateTextEditor(
        modifier = modifier.onFocusLost(onTouched),
        value = if (editingValue.text == text) editingValue else TextFieldValue(text, selection = TextRange(text.length)),
        onValueChange = {
            editingValue = it
            if (it.text != text) onTextChange(it.text)
        },
        ruleFields = ruleFields,
        label = label,
        placeholder = placeholder,
        supportingText = supportingText,
        isError = isError,
        useFieldMenu = true,
    )
}

/** Calls [onLost] when focus leaves this node or any child after it had been inside. */
private fun Modifier.onFocusLost(onLost: () -> Unit): Modifier = composed {
    var hadFocus by remember { mutableStateOf(false) }
    onFocusChanged { focus ->
        if (hadFocus && !focus.hasFocus) onLost()
        hadFocus = focus.hasFocus
    }
}

private fun Param.placeholderRes(kind: QuickActionKind): Int? = when (this) {
    Param.TEXT ->
        if (kind == QuickActionKind.COPY) R.string.quick_actions_copy_text_hint else R.string.quick_actions_share_text_hint
    Param.QUERY -> R.string.quick_actions_map_query_hint
    Param.URL -> R.string.quick_actions_url_hint
    else -> null
}

private fun Param.labelRes(kind: QuickActionKind): Int = when (this) {
    Param.TITLE -> R.string.quick_actions_calendar_title
    Param.DATE -> R.string.quick_actions_date_field
    Param.TIME -> R.string.quick_actions_time_field
    Param.DURATION -> R.string.quick_actions_duration_minutes
    Param.TEXT -> if (kind == QuickActionKind.COPY) R.string.quick_actions_copy_text else R.string.quick_actions_share_text
    Param.QUERY -> R.string.quick_actions_map_query
    Param.NUMBER -> R.string.quick_actions_phone_number
    Param.URL -> R.string.quick_actions_url
}

private fun Param.helperRes(): Int = when (this) {
    Param.TITLE -> R.string.quick_actions_calendar_title_helper
    Param.DATE -> R.string.quick_actions_date_field_helper
    Param.TIME -> R.string.quick_actions_time_field_helper
    Param.DURATION -> R.string.quick_actions_duration_helper
    Param.TEXT -> R.string.quick_actions_button_text_helper
    Param.QUERY -> R.string.quick_actions_map_query_helper
    Param.NUMBER -> R.string.quick_actions_phone_number_helper
    Param.URL -> R.string.quick_actions_url_helper
}

internal fun QuickActionKind.icon(): ImageVector = when (this) {
    QuickActionKind.CALENDAR -> Icons.Default.Event
    QuickActionKind.SHARE -> Icons.Default.Share
    QuickActionKind.COPY -> Icons.Default.ContentCopy
    QuickActionKind.MAPS -> Icons.Default.Place
    QuickActionKind.DIAL -> Icons.Default.Call
    QuickActionKind.OPEN_LINK -> Icons.AutoMirrored.Filled.OpenInNew
    QuickActionKind.DETAILS -> Icons.Default.Info
}

private fun QuickActionKind.descriptionRes(): Int = when (this) {
    QuickActionKind.CALENDAR -> R.string.quick_actions_kind_calendar_description
    QuickActionKind.SHARE -> R.string.quick_actions_kind_share_description
    QuickActionKind.COPY -> R.string.quick_actions_kind_copy_description
    QuickActionKind.MAPS -> R.string.quick_actions_kind_maps_description
    QuickActionKind.DIAL -> R.string.quick_actions_kind_dial_description
    QuickActionKind.OPEN_LINK -> R.string.quick_actions_kind_open_link_description
    QuickActionKind.DETAILS -> R.string.quick_actions_kind_details_description
}

/** "Kind name · main value", or only the kind name when the button has nothing to show. */
@Composable
private fun QuickActionButton.summary(ruleFields: ImmutableList<RuleField>): String {
    val kindName = stringResource(kind.defaultLabelRes())
    val value = kind.editorParams()
        .firstNotNullOfOrNull { param ->
            val raw = params[param.key].orEmpty()
            when (param) {
                Param.DATE -> ruleFields.firstOrNull { it.id == raw }?.name
                else -> raw.takeIf { param != Param.TIME && param != Param.DURATION }
            }?.takeIf { it.isNotBlank() }
        }
    return if (value == null) kindName else stringResource(R.string.quick_actions_button_summary, kindName, value)
}
