package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.features.ruleeditor.contract.RuleEditorContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.RuleEditorContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionTypePickerSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.AppSelectionPicker
import dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata.ExtractDataBottomSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.extractdata.MatchingLogicBottomSheet
import kotlinx.collections.immutable.toImmutableList

/*
 * Dialogs and sheets layered over the editor. They depend only on UiState/UiEvent, so both the
 * guided flow and the single page share them unchanged.
 */

@Composable
internal fun RuleEditorDialogs(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    if (uiState.showDeleteConfirmation) {
        AlertDialog(
            onDismissRequest = { onEvent(UiEvent.OnDeleteDismissed) },
            title = { Text(stringResource(R.string.rule_editor_delete_title)) },
            text = { Text(stringResource(R.string.rule_editor_delete_message)) },
            confirmButton = {
                TextButton(onClick = { onEvent(UiEvent.OnDeleteConfirmed) }) {
                    Text(stringResource(R.string.rule_editor_delete_confirm), color = NotificappTheme.tokens.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(UiEvent.OnDeleteDismissed) }) {
                    Text(stringResource(R.string.rule_editor_action_cancel))
                }
            },
        )
    }

    if (uiState.showUnsavedChangesDialog) {
        AlertDialog(
            onDismissRequest = { onEvent(UiEvent.OnDiscardDismissed) },
            title = { Text(stringResource(R.string.rule_editor_discard_title)) },
            text = { Text(stringResource(R.string.rule_editor_discard_message)) },
            confirmButton = {
                TextButton(onClick = { onEvent(UiEvent.OnDiscardConfirmed) }) {
                    Text(stringResource(R.string.rule_editor_discard_confirm), color = NotificappTheme.tokens.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { onEvent(UiEvent.OnDiscardDismissed) }) {
                    Text(stringResource(R.string.rule_editor_discard_keep))
                }
            },
        )
    }
}

@Composable
internal fun RuleEditorBottomSheets(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    ConditionAndAppSheets(uiState = uiState, onEvent = onEvent)

    if (uiState.isActionTypePickerVisible) {
        ActionTypePickerSheet(
            configuredTypes = uiState.rule.actions.map { it.type },
            onTypeSelected = { type -> onEvent(UiEvent.OnActionTypeSelected(type)) },
            onDismiss = { onEvent(UiEvent.OnDismissActionTypePicker) },
        )
    }

    if (uiState.isActionSheetVisible) {
        ActionSheetForType(type = uiState.editingAction?.type ?: uiState.pendingActionType, uiState = uiState, onEvent = onEvent)
    }

    if (uiState.pendingExtractDataRemovalId != null) {
        ExtractDataRemovalDialog(onEvent = onEvent)
    }

    uiState.backtestResults?.let { results ->
        BacktestResultsBottomSheet(
            results = results,
            testedCount = uiState.backtestTestedCount,
            fields = uiState.rule.fields,
            onDismiss = { onEvent(UiEvent.OnDismissBacktestResults) },
        )
    }
}

/** Routes to the type-scoped sheet for the action being added (`pendingActionType`) or edited (`editingAction`). */
@Suppress("CyclomaticComplexMethod") // flat exhaustive when over the action types
@Composable
private fun ActionSheetForType(
    type: ActionType?,
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    val editing = uiState.editingAction
    val onSave: (RuleAction) -> Unit = { action -> onEvent(UiEvent.OnActionSaved(action)) }
    val onSheetDismiss: () -> Unit = { onEvent(UiEvent.OnDismissSheet) }
    when (type) {
        ActionType.SNOOZE_NOTIFICATION ->
            SnoozeSheet(uiState = uiState, onEvent = onEvent)
        ActionType.CREATE_ALARM ->
            AlarmBottomSheet(initial = editing, onSave = onSave, onDismiss = onSheetDismiss)
        ActionType.FLASH_ALERT ->
            FlashBottomSheet(initial = editing, onSave = onSave, onDismiss = onSheetDismiss)
        ActionType.SAVE_DATA -> ExtractDataSheet(uiState = uiState, onEvent = onEvent)
        ActionType.SEND_WEBHOOK ->
            WebhookConfigBottomSheet(
                initial = editing,
                ruleFields = uiState.rule.fields,
                onSave = onSave,
                onDismiss = onSheetDismiss,
            )
        ActionType.READ_ALOUD ->
            ReadAloudBottomSheet(
                initial = editing,
                ruleFields = uiState.rule.fields,
                onSave = onSave,
                onDismiss = onSheetDismiss,
            )
        ActionType.COPY_TO_CLIPBOARD ->
            CopyToClipboardBottomSheet(
                initial = editing,
                ruleFields = uiState.rule.fields,
                onSave = onSave,
                onDismiss = onSheetDismiss,
            )
        ActionType.SEND_REPLY ->
            SendReplyBottomSheet(
                initial = editing,
                ruleFields = uiState.rule.fields,
                onSave = onSave,
                onDismiss = onSheetDismiss,
            )
        ActionType.TAP_NOTIFICATION_ACTION -> TapActionSheet(uiState = uiState, onSave = onSave, onDismiss = onSheetDismiss)
        ActionType.QUICK_ACTIONS -> QuickActionsSheet(uiState = uiState, onEvent = onEvent)
        ActionType.SEND_BROADCAST ->
            SendBroadcastBottomSheet(
                initial = editing,
                ruleFields = uiState.rule.fields,
                onSave = onSave,
                onDismiss = onSheetDismiss,
            )
        ActionType.OPEN_NOTIFICATION ->
            OpenNotificationBottomSheet(initial = editing, onSave = onSave, onDismiss = onSheetDismiss)
        ActionType.OPEN_APP ->
            OpenAppBottomSheet(initial = editing, onSave = onSave, onDismiss = onSheetDismiss)
        ActionType.MUTE_NOTIFICATION -> MuteSheet(uiState = uiState, onSave = onSave, onDismiss = onSheetDismiss)
        ActionType.KEEP_LATEST ->
            KeepLatestBottomSheet(initial = editing, onSave = onSave, onDismiss = onSheetDismiss)
        ActionType.DISMISS_NOTIFICATION, null -> Unit
    }
}

@Composable
private fun SnoozeSheet(uiState: UiState, onEvent: (UiEvent) -> Unit) {
    SnoozeBottomSheet(
        initial = uiState.editingAction,
        onSave = { onEvent(UiEvent.OnActionSaved(it)) },
        onDismiss = { onEvent(UiEvent.OnDismissSheet) },
        onSwitchToMute = { onEvent(UiEvent.OnSwitchToMuteRepeats(it)) },
    )
}

@Composable
private fun MuteSheet(uiState: UiState, onSave: (RuleAction) -> Unit, onDismiss: () -> Unit) {
    MuteNotificationBottomSheet(
        initial = uiState.editingAction,
        targetApps = uiState.rule.targetApps,
        isIncludeMode = uiState.rule.isIncludeMode,
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

@Composable
private fun TapActionSheet(uiState: UiState, onSave: (RuleAction) -> Unit, onDismiss: () -> Unit) {
    TapNotificationActionBottomSheet(
        initial = uiState.editingAction,
        targetPackages = if (uiState.rule.isIncludeMode) uiState.rule.targetApps.map { it.packageName } else emptyList(),
        onSave = onSave,
        onDismiss = onDismiss,
    )
}

@Composable
private fun ExtractDataSheet(uiState: UiState, onEvent: (UiEvent) -> Unit) {
    ExtractDataBottomSheet(
        initialFields = uiState.rule.fields,
        isEditingAction = uiState.editingAction?.type == ActionType.SAVE_DATA,
        notification = uiState.sampleNotification,
        targetPackages = uiState.rule.targetApps.map { it.packageName }.takeIf { it.isNotEmpty() },
        onCommitted = { fields -> onEvent(UiEvent.OnExtractDataCommitted(fields)) },
        onDismiss = { onEvent(UiEvent.OnDismissSheet) },
    )
}

@Composable
private fun QuickActionsSheet(uiState: UiState, onEvent: (UiEvent) -> Unit) {
    QuickActionsBottomSheet(
        initial = uiState.editingAction,
        ruleFields = uiState.rule.fields,
        hasEnabledDismiss = uiState.rule.actions.any { it.type == ActionType.DISMISS_NOTIFICATION && it.isEnabled },
        onAlsoDismiss = { onEvent(UiEvent.OnAlsoDismissNotification) },
        onSave = { onEvent(UiEvent.OnActionSaved(it)) },
        onDismiss = { onEvent(UiEvent.OnDismissSheet) },
    )
}

@Composable
private fun ConditionAndAppSheets(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    if (uiState.isMatchingLogicSheetVisible) {
        MatchingLogicBottomSheet(
            initialCondition = uiState.editingCondition,
            availableFields = uiState.rule.fields,
            sampleNotification = uiState.sampleNotification,
            onConditionSaved = { condition ->
                onEvent(UiEvent.OnConditionSaved(condition))
            },
            onDismiss = { onEvent(UiEvent.OnDismissSheet) },
        )
    }

    if (uiState.isAppSheetVisible) {
        AppSelectionPicker(
            selectedApps = uiState.rule.targetApps,
            availableApps = uiState.enabledApps,
            isLoading = uiState.isAppListLoading,
            onConfirm = { apps ->
                onEvent(UiEvent.OnAppsSelected(apps.toImmutableList()))
            },
            onDismiss = { onEvent(UiEvent.OnDismissSheet) },
        )
    }
}

@Composable
private fun ExtractDataRemovalDialog(
    onEvent: (UiEvent) -> Unit,
) {
    AlertDialog(
        onDismissRequest = { onEvent(UiEvent.OnDismissExtractDataRemoval) },
        title = { Text(stringResource(R.string.rule_editor_remove_extract_title)) },
        text = { Text(stringResource(R.string.rule_editor_remove_extract_message)) },
        confirmButton = {
            TextButton(onClick = { onEvent(UiEvent.OnConfirmExtractDataRemoval) }) {
                Text(stringResource(R.string.rule_editor_remove_extract_confirm), color = NotificappTheme.tokens.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(UiEvent.OnDismissExtractDataRemoval) }) {
                Text(stringResource(R.string.rule_editor_action_cancel))
            }
        },
    )
}
