package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.HowItWorksSection
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.QUICK_ACTIONS_MAX_BUTTONS
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.RuleField
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.QuickActionsViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableSet

@Composable
internal fun QuickActionsBottomSheet(
    modifier: Modifier = Modifier,
    initial: RuleAction?,
    ruleFields: ImmutableList<RuleField>,
    hasEnabledDismiss: Boolean,
    onAlsoDismiss: () -> Unit,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: QuickActionsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(initial, ruleFields) {
        viewModel.onEvent(UiEvent.Initialize(initial, ruleFields.map { it.id }.toImmutableSet()))
    }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.Save -> onSave(effect.action)
        }
    }

    ActionConfigSheet(
        modifier = modifier,
        title = stringResource(R.string.action_type_quick_actions_label),
        description = stringResource(R.string.action_type_quick_actions_description),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        confirmModifier = Modifier.testTag(RuleEditorTestTags.QUICK_ACTIONS_SAVE),
        onConfirm = if (state.canSave) ({ viewModel.onEvent(UiEvent.Confirm) }) else null,
        onDismiss = {
            viewModel.onEvent(UiEvent.Dismiss)
            onDismiss()
        },
    ) {
        QuickActionsContent(
            state = state,
            ruleFields = ruleFields,
            hasEnabledDismiss = hasEnabledDismiss,
            onAlsoDismiss = onAlsoDismiss,
            onEvent = viewModel::onEvent,
        )
    }
}

@Composable
internal fun QuickActionsContent(
    modifier: Modifier = Modifier,
    state: UiState,
    ruleFields: ImmutableList<RuleField>,
    hasEnabledDismiss: Boolean,
    onAlsoDismiss: () -> Unit,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sectionGap)) {
        NotificationPreview(state = state)
        Column {
            QuickActionsSectionTitle(text = stringResource(R.string.quick_actions_message))
            QuickActionsTemplateField(
                text = state.text,
                ruleFields = ruleFields,
                label = stringResource(R.string.quick_actions_body_text),
                onTextChange = { onEvent(UiEvent.ChangeBodyText(it)) },
            )
        }
        BodyTapSelector(selected = state.bodyTap, onSelect = { onEvent(UiEvent.SelectBodyTap(it)) })
        ButtonsSection(state = state, ruleFields = ruleFields, onEvent = onEvent)
        HorizontalDivider()
        DismissOriginalRow(checked = hasEnabledDismiss, onAlsoDismiss = onAlsoDismiss)
        HowItWorksSection(
            paragraphs = listOf(
                stringResource(R.string.quick_actions_help_removed),
                stringResource(R.string.quick_actions_help_buttons),
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NotificationPreview(
    modifier: Modifier = Modifier,
    state: UiState,
) {
    val tokens = NotificappTheme.tokens
    NotificappCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm),
        ) {
            Icon(Icons.Default.Notifications, contentDescription = null, tint = tokens.colorScheme.primary)
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.labelLarge)
        }
        Text(
            text = state.text.ifBlank { stringResource(R.string.quick_actions_preview_original) },
            modifier = Modifier.padding(top = tokens.spacing.sm),
            style = MaterialTheme.typography.bodyMedium,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
            state.buttons.take(QUICK_ACTIONS_MAX_BUTTONS).forEach { draft ->
                TextButton(
                    onClick = {},
                    enabled = false,
                    colors = ButtonDefaults.textButtonColors(disabledContentColor = tokens.colorScheme.primary),
                ) {
                    Text(draft.button.displayLabel(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun ButtonsSection(
    modifier: Modifier = Modifier,
    state: UiState,
    ruleFields: ImmutableList<RuleField>,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            QuickActionsSectionTitle(text = stringResource(R.string.quick_actions_buttons))
            Text(
                text = stringResource(R.string.quick_actions_button_count, state.buttons.size, QUICK_ACTIONS_MAX_BUTTONS),
                color = NotificappTheme.tokens.colors.textSecondary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
        state.buttons.forEachIndexed { index, draft ->
            key(draft.id) {
                QuickActionButtonEditor(
                    draft = draft,
                    position = index,
                    state = state,
                    ruleFields = ruleFields,
                    onEvent = onEvent,
                )
            }
        }
        if (state.buttons.isEmpty()) {
            Text(
                text = stringResource(R.string.quick_actions_error_no_buttons),
                color = NotificappTheme.tokens.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        QuickActionKindPicker(
            buttonModifier = Modifier.testTag(RuleEditorTestTags.QUICK_ACTIONS_ADD_BUTTON),
            label = stringResource(R.string.quick_actions_add_button),
            position = state.buttons.size,
            enabled = state.buttons.size < QUICK_ACTIONS_MAX_BUTTONS,
            onSelect = { onEvent(UiEvent.AddButton(it)) },
        )
    }
}

@Composable
private fun QuickActionsSectionTitle(
    modifier: Modifier = Modifier,
    text: String,
) {
    Text(text = text, modifier = modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
}

@Composable
private fun DismissOriginalRow(
    modifier: Modifier = Modifier,
    checked: Boolean,
    onAlsoDismiss: () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .testTag(RuleEditorTestTags.QUICK_ACTIONS_ALSO_DISMISS)
            .toggleable(value = checked, enabled = !checked, role = Role.Switch, onValueChange = { onAlsoDismiss() })
            .heightIn(min = tokens.sizes.minTouchTarget),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stringResource(R.string.quick_actions_dismiss_original),
                style = MaterialTheme.typography.titleSmall,
                color = tokens.colorScheme.onSurface,
            )
            val helper = if (checked) R.string.quick_actions_dismiss_locked else R.string.quick_actions_dismiss_off
            Text(
                stringResource(helper),
                modifier = Modifier.padding(top = tokens.spacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
        Switch(checked = checked, enabled = !checked, onCheckedChange = null)
    }
}

@Composable
private fun BodyTapSelector(
    modifier: Modifier = Modifier,
    selected: QuickActionsBodyTap,
    onSelect: (QuickActionsBodyTap) -> Unit,
) {
    Column(modifier = modifier) {
        QuickActionsSectionTitle(text = stringResource(R.string.quick_actions_when_tapped))
        Column(modifier = Modifier.selectableGroup()) {
            BodyTapOption(
                title = stringResource(R.string.quick_actions_body_tap_original),
                description = stringResource(R.string.quick_actions_body_tap_original_description),
                selected = selected == QuickActionsBodyTap.ORIGINAL,
                onSelect = { onSelect(QuickActionsBodyTap.ORIGINAL) },
            )
            BodyTapOption(
                title = stringResource(R.string.quick_actions_body_tap_details),
                description = stringResource(R.string.quick_actions_body_tap_details_description),
                selected = selected == QuickActionsBodyTap.DETAILS,
                onSelect = { onSelect(QuickActionsBodyTap.DETAILS) },
            )
        }
    }
}

@Composable
private fun BodyTapOption(
    modifier: Modifier = Modifier,
    title: String,
    description: String,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = tokens.sizes.minTouchTarget)
            .padding(vertical = tokens.spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Column {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = tokens.colorScheme.onSurface,
            )
            Text(
                description,
                modifier = Modifier.padding(top = tokens.spacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = tokens.colors.textSecondary,
            )
        }
    }
}
