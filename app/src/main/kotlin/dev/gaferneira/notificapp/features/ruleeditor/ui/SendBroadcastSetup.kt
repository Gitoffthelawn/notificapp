package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.ExpandableHeader
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.component.StatusPill
import dev.gaferneira.notificapp.core.designsystem.component.StatusPillTone
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.domain.model.BroadcastConfigProblem
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiState

private enum class PresetCopy(
    @param:StringRes val title: Int,
    @param:StringRes val subtitle: Int,
    val icon: ImageVector,
    val stepLabels: List<Int>,
    val copyAtStep: Int?,
) {
    AUTOMATION(
        R.string.broadcast_automation,
        R.string.broadcast_automation_subtitle,
        Icons.Default.Bolt,
        listOf(R.string.broadcast_automation_step_1, R.string.broadcast_automation_step_2, R.string.broadcast_automation_step_3),
        2,
    ),
    HOME_ASSISTANT(
        R.string.broadcast_home_assistant,
        R.string.broadcast_home_assistant_subtitle,
        Icons.Default.Home,
        listOf(R.string.broadcast_ha_step_1, R.string.broadcast_ha_step_2, R.string.broadcast_ha_step_3),
        2,
    ),
    NTFY(
        R.string.broadcast_ntfy,
        R.string.broadcast_ntfy_subtitle,
        Icons.Default.Notifications,
        listOf(R.string.broadcast_ntfy_step_1, R.string.broadcast_ntfy_step_2, R.string.broadcast_ntfy_step_3),
        null,
    ),
    CUSTOM(
        R.string.broadcast_custom,
        R.string.broadcast_custom_subtitle,
        Icons.Default.Settings,
        listOf(R.string.broadcast_custom_step_1),
        null,
    ),
}

private fun BroadcastPreset.copyForUi(): PresetCopy = when (this) {
    BroadcastPreset.AUTOMATION -> PresetCopy.AUTOMATION
    BroadcastPreset.HOME_ASSISTANT -> PresetCopy.HOME_ASSISTANT
    BroadcastPreset.NTFY -> PresetCopy.NTFY
    BroadcastPreset.CUSTOM -> PresetCopy.CUSTOM
}

private fun UiState.isMissing(preset: BroadcastPreset): Boolean = when (preset) {
    BroadcastPreset.HOME_ASSISTANT -> homeAssistantInstalled == false
    BroadcastPreset.NTFY -> ntfyInstalled == false
    else -> false
}

@Composable
internal fun BroadcastPresetList(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        BroadcastHeading(title = stringResource(R.string.broadcast_send_to))
        GroupedListCard(items = BroadcastPreset.entries, modifier = Modifier.selectableGroup()) { preset ->
            PresetOption(
                preset = preset,
                selected = state.preset == preset,
                missing = state.isMissing(preset),
                onClick = { onEvent(UiEvent.SelectPreset(preset)) },
            )
        }
        if (state.isMissing(state.preset)) {
            val isNtfy = state.preset == BroadcastPreset.NTFY
            BroadcastInstallNotice(
                isNtfy = isNtfy,
                onInstall = { onEvent(UiEvent.InstallApp) },
            )
        }
    }
}

@Composable
private fun PresetOption(
    modifier: Modifier = Modifier,
    preset: BroadcastPreset,
    selected: Boolean,
    missing: Boolean,
    onClick: () -> Unit,
) {
    val copy = preset.copyForUi()
    SheetOptionRow(
        modifier = modifier.testTag(RuleEditorTestTags.broadcastPreset(preset)),
        icon = copy.icon,
        title = stringResource(copy.title),
        supportingText = stringResource(copy.subtitle),
        selected = selected,
        supportingContent = if (missing) ({ MissingPill() }) else null,
        onClick = onClick,
    )
}

@Composable
private fun BroadcastInstallNotice(modifier: Modifier = Modifier, isNtfy: Boolean, onInstall: () -> Unit) {
    val tokens = NotificappTheme.tokens
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(tokens.radius.card),
        color = tokens.colors.warningContainer,
        contentColor = tokens.colors.onWarningContainer,
    ) {
        BoxWithConstraints(Modifier.padding(horizontal = tokens.spacing.sm)) {
            val buttonWidth = maxWidth / 2
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(tokens.spacing.xs),
            ) {
                Text(
                    text = stringResource(if (isNtfy) R.string.broadcast_ntfy_missing else R.string.broadcast_ha_missing),
                    modifier = Modifier.weight(1f).padding(vertical = tokens.spacing.xs),
                    style = MaterialTheme.typography.bodySmall,
                )
                TextButton(onClick = onInstall, modifier = Modifier.widthIn(max = buttonWidth)) {
                    Text(
                        text = stringResource(if (isNtfy) R.string.broadcast_get_ntfy else R.string.broadcast_get_ha),
                        color = tokens.colors.onWarningContainer,
                    )
                }
            }
        }
    }
}

@Composable
private fun MissingPill(modifier: Modifier = Modifier) {
    StatusPill(
        modifier = modifier.padding(top = NotificappTheme.tokens.spacing.xs),
        icon = Icons.Outlined.Warning,
        text = stringResource(R.string.broadcast_not_installed),
        tone = StatusPillTone.Warning,
    )
}

@Composable
internal fun ReplaceBroadcastPreset(
    modifier: Modifier = Modifier,
    preset: BroadcastPreset,
    onEvent: (UiEvent) -> Unit,
) {
    AlertDialog(
        modifier = modifier.testTag(RuleEditorTestTags.BROADCAST_REPLACE_DIALOG),
        onDismissRequest = { onEvent(UiEvent.ResolvePresetSwitch(false)) },
        title = { Text(stringResource(R.string.broadcast_replace_title)) },
        text = { Text(stringResource(R.string.broadcast_replace_message, stringResource(preset.copyForUi().title))) },
        confirmButton = {
            TextButton(onClick = { onEvent(UiEvent.ResolvePresetSwitch(true)) }) {
                Text(stringResource(R.string.broadcast_replace))
            }
        },
        dismissButton = {
            TextButton(onClick = { onEvent(UiEvent.ResolvePresetSwitch(false)) }) {
                Text(stringResource(R.string.broadcast_keep_editing))
            }
        },
    )
}

@Composable
internal fun BroadcastSetup(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    val title = stringResource(R.string.broadcast_setup)
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        ExpandableHeader(
            modifier = Modifier.testTag(RuleEditorTestTags.BROADCAST_SETUP),
            title = title,
            actionLabel = title,
            expanded = state.setupExpanded,
            onClick = { onEvent(UiEvent.ToggleSetup) },
        )
        if (state.setupExpanded) {
            val copy = state.preset.copyForUi()
            copy.stepLabels.forEachIndexed { index, label ->
                val step = index + 1
                val instruction = if (label == R.string.broadcast_ntfy_step_2) {
                    val topic = state.topicRow?.value?.text.orEmpty()
                    if (topic.isBlank()) stringResource(R.string.broadcast_ntfy_step_2_empty) else stringResource(label, topic)
                } else {
                    stringResource(label)
                }
                Text(stringResource(R.string.broadcast_step, step, instruction), style = MaterialTheme.typography.bodyMedium)
                if (step == copy.copyAtStep) ActionCopyRow(action = state.action, onCopy = { onEvent(UiEvent.CopyAction) })
            }
        }
        if (state.preset != BroadcastPreset.CUSTOM) {
            when {
                BroadcastConfigProblem.INVALID_ACTION in state.problems ->
                    BroadcastError(message = stringResource(R.string.broadcast_invalid_action))
                BroadcastConfigProblem.INVALID_PACKAGE in state.problems ->
                    BroadcastError(message = stringResource(R.string.broadcast_invalid_package))
            }
        }
    }
}

@Composable
private fun ActionCopyRow(modifier: Modifier = Modifier, action: String, onCopy: () -> Unit) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = action,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            fontFamily = FontFamily.Monospace,
        )
        IconButton(onClick = onCopy, enabled = action.isNotBlank(), modifier = Modifier.testTag(RuleEditorTestTags.BROADCAST_COPY)) {
            Icon(Icons.Default.ContentCopy, contentDescription = stringResource(R.string.broadcast_copy_action))
        }
    }
}

@Composable
internal fun BroadcastDestination(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm)) {
        BroadcastHeading(title = stringResource(R.string.broadcast_destination))
        BroadcastLineField(
            modifier = Modifier.testTag(RuleEditorTestTags.BROADCAST_ACTION),
            value = state.action,
            label = stringResource(R.string.broadcast_action),
            error = if (BroadcastConfigProblem.INVALID_ACTION in state.problems) stringResource(R.string.broadcast_invalid_action) else null,
            onChange = { onEvent(UiEvent.ChangeAction(it)) },
        )
        BroadcastTargetRow(state = state, onClick = { onEvent(UiEvent.OpenAppPicker) })
        if (BroadcastConfigProblem.INVALID_PACKAGE in state.problems) {
            BroadcastError(message = stringResource(R.string.broadcast_invalid_package))
        }
    }
}

@Composable
private fun BroadcastTargetRow(modifier: Modifier = Modifier, state: UiState, onClick: () -> Unit) {
    val title = stringResource(R.string.broadcast_only_deliver_to)
    val pkg = state.targetPackage
    val label = state.targetLabel ?: pkg ?: stringResource(R.string.broadcast_any_app)
    val tagged = modifier.testTag(RuleEditorTestTags.BROADCAST_TARGET)
    if (pkg == null) {
        SheetOptionRow(modifier = tagged, icon = Icons.Default.Apps, title = title, supportingText = label, onClick = onClick)
    } else {
        SheetOptionRow(
            modifier = tagged,
            leading = { AppIcon(packageName = pkg, appName = label, size = NotificappTheme.tokens.sizes.minTouchTarget) },
            title = title,
            supportingText = label,
            onClick = onClick,
        )
    }
}
