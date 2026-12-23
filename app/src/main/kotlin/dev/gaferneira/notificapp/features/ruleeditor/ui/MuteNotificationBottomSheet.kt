package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.ExpandableHeader
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.MuteNotificationContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ThrottleWindowSelector
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.MuteNotificationViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

/** Adds the Mute action, with the fully silent alternative one tap away (rule-action-authoring spec). */
@Composable
internal fun MuteNotificationBottomSheet(
    modifier: Modifier = Modifier,
    initial: RuleAction?,
    targetApps: ImmutableList<AppInfo>,
    isIncludeMode: Boolean,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: MuteNotificationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(initial, targetApps, isIncludeMode) {
        viewModel.onEvent(UiEvent.Initialize(initial, targetApps, isIncludeMode))
    }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.Save -> onSave(effect.action)
            is UiEffect.OpenAppSettings -> context.openAppNotificationSettings(effect.packageName)
            UiEffect.OpenSystemSettings -> context.openSystemNotificationSettings()
        }
    }

    ActionConfigSheet(
        modifier = modifier,
        title = stringResource(R.string.action_type_mute_label),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        confirmModifier = Modifier.testTag(RuleEditorTestTags.MUTE_CONFIRM),
        onConfirm = { viewModel.onEvent(UiEvent.Confirm) },
        onDismiss = {
            viewModel.onEvent(UiEvent.Dismiss)
            onDismiss()
        },
    ) {
        MuteNotificationContent(state = state, onEvent = viewModel::onEvent)
    }
}

@Composable
internal fun MuteNotificationContent(
    modifier: Modifier = Modifier,
    state: UiState,
    initiallyExpanded: Boolean = false,
    onEvent: (UiEvent) -> Unit,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        BetaBadge()
        Text(
            text = stringResource(R.string.mute_rule_message),
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textPrimary,
        )
        WhichOnes(state = state, onEvent = onEvent)
        Row(horizontalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            Icon(
                imageVector = Icons.Default.Info,
                contentDescription = null,
                tint = tokens.colors.textMuted,
                modifier = Modifier.size(tokens.sizes.iconSmall),
            )
            MuteBodyText(stringResource(R.string.mute_rule_caveat))
        }
        HorizontalDivider()
        CompleteSilence(state = state, initiallyExpanded = initiallyExpanded, onEvent = onEvent)
    }
}

/** Every match, or only the repeats of a conversation, with the window shown for the latter. */
@Composable
private fun WhichOnes(
    state: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.selectableGroup()) {
        Text(
            text = stringResource(R.string.mute_which_title),
            style = MaterialTheme.typography.titleSmall,
            color = NotificappTheme.tokens.colors.textPrimary,
        )
        MuteModeOption(
            title = stringResource(R.string.mute_mode_every),
            selected = state.mode == MuteMode.EVERY_MATCH,
            onClick = { onEvent(UiEvent.SelectMode(MuteMode.EVERY_MATCH)) },
            modifier = Modifier.testTag(RuleEditorTestTags.MUTE_EVERY_MATCH),
        )
        MuteModeOption(
            title = stringResource(R.string.mute_mode_repeats),
            subtitle = stringResource(R.string.mute_mode_repeats_subtitle),
            selected = state.mode == MuteMode.ONLY_REPEATS,
            onClick = { onEvent(UiEvent.SelectMode(MuteMode.ONLY_REPEATS)) },
            modifier = Modifier.testTag(RuleEditorTestTags.MUTE_ONLY_REPEATS),
        )
        AnimatedVisibility(visible = state.mode == MuteMode.ONLY_REPEATS) {
            Column(
                modifier = Modifier.padding(top = NotificappTheme.tokens.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md),
            ) {
                ThrottleWindowSelector(
                    selectedMinutes = state.windowMinutes,
                    onWindowChange = { onEvent(UiEvent.ChangeWindow(it)) },
                    titleRes = R.string.mute_window_title,
                )
                AlertAfterReadRow(
                    checked = state.alertAfterRead,
                    onCheckedChange = { onEvent(UiEvent.ChangeAlertAfterRead(it)) },
                    modifier = Modifier.testTag(RuleEditorTestTags.MUTE_ALERT_AFTER_READ),
                )
            }
        }
    }
}

@Composable
private fun MuteModeOption(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, color = tokens.colors.textPrimary)
            subtitle?.let { MuteBodyText(it) }
        }
    }
}

@Composable
private fun AlertAfterReadRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.mute_alert_after_read),
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.colors.textPrimary,
            )
            MuteBodyText(stringResource(R.string.mute_alert_after_read_supporting))
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/**
 * The route through Android settings, folded behind a question so it does not compete with the
 * action itself. Worded for how many apps the rule names: exactly one, several, or none (all-apps
 * and exclude rules).
 */
@Composable
private fun CompleteSilence(
    state: UiState,
    initiallyExpanded: Boolean,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val singleApp = state.apps.singleOrNull()
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    Column(modifier = modifier) {
        ExpandableHeader(
            title = stringResource(R.string.mute_silence_question),
            expanded = expanded,
            actionLabel = stringResource(if (expanded) R.string.mute_silence_collapse_cd else R.string.mute_silence_expand_cd),
            onClick = { expanded = !expanded },
            modifier = Modifier.testTag(RuleEditorTestTags.MUTE_SILENCE_QUESTION),
        )
        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
                MuteBodyText(
                    when {
                        singleApp != null -> stringResource(R.string.mute_silence_one_app, singleApp.name)
                        state.apps.isEmpty() -> stringResource(R.string.mute_silence_any_app)
                        else -> stringResource(R.string.mute_silence_several_apps)
                    },
                )
                when {
                    singleApp != null -> OutlinedButton(
                        onClick = { onEvent(UiEvent.OpenAppSettings(singleApp.packageName)) },
                        modifier = Modifier.fillMaxWidth().testTag(RuleEditorTestTags.MUTE_APP_SETTINGS),
                    ) {
                        Text(stringResource(R.string.mute_open_one_app_settings, singleApp.name))
                    }
                    state.apps.isEmpty() -> OutlinedButton(
                        onClick = { onEvent(UiEvent.OpenSystemSettings) },
                        modifier = Modifier.fillMaxWidth().testTag(RuleEditorTestTags.MUTE_SYSTEM_SETTINGS),
                    ) {
                        Text(stringResource(R.string.mute_open_system_settings))
                    }
                    else -> AppSettingsRows(state = state, onEvent = onEvent)
                }
                MuteBodyText(stringResource(R.string.mute_silence_no_action_needed))
            }
        }
    }
}

@Composable
private fun AppSettingsRows(
    state: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        state.visibleApps.forEach { app ->
            AppSettingsRow(app = app, onClick = { onEvent(UiEvent.OpenAppSettings(app.packageName)) })
        }
        if (state.canExpand) {
            TextButton(onClick = { onEvent(UiEvent.ToggleApps) }) {
                Text(
                    if (state.appsExpanded) {
                        stringResource(R.string.mute_show_fewer_apps)
                    } else {
                        stringResource(R.string.mute_show_all_apps, state.apps.size)
                    },
                )
            }
        }
    }
}

@Composable
private fun AppSettingsRow(
    app: AppInfo,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = tokens.sizes.minTouchTarget)
            .clickable(
                onClickLabel = stringResource(R.string.mute_open_one_app_settings, app.name),
                role = Role.Button,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(tokens.spacing.md),
    ) {
        AppIcon(packageName = app.packageName, appName = app.name, size = tokens.sizes.icon)
        Text(
            text = app.name,
            style = MaterialTheme.typography.bodyMedium,
            color = tokens.colors.textPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = tokens.colors.textMuted,
        )
    }
}

@Composable
private fun MuteBodyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = NotificappTheme.tokens.colors.textSecondary,
        modifier = modifier,
    )
}

@Composable
private fun MuteNotificationPreviewContent(state: UiState, expanded: Boolean = true) {
    NotificappTheme {
        SheetScaffold(
            title = stringResource(R.string.action_type_mute_label),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
        ) {
            MuteNotificationContent(state = state, initiallyExpanded = expanded, onEvent = {})
        }
    }
}

private fun previewApps(count: Int) = UiState(apps = List(count) { AppInfo("com.example.app$it", "App ${it + 1}") }.toImmutableList())

@Preview(widthDp = 320, heightDp = 600, showBackground = true)
@Preview(widthDp = 320, heightDp = 600, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun MuteNotificationCollapsedPreview() = MuteNotificationPreviewContent(previewApps(1), expanded = false)

@Preview(widthDp = 320, heightDp = 900, showBackground = true)
@Preview(widthDp = 320, heightDp = 900, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun MuteNotificationRepeatsPreview() = MuteNotificationPreviewContent(previewApps(1).copy(mode = MuteMode.ONLY_REPEATS), expanded = false)

@Preview(widthDp = 320, heightDp = 900, showBackground = true)
@Preview(widthDp = 320, heightDp = 900, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun MuteNotificationOneAppPreview() = MuteNotificationPreviewContent(previewApps(1))

@Preview(widthDp = 320, heightDp = 900, showBackground = true)
@Composable
private fun MuteNotificationSeveralAppsPreview() = MuteNotificationPreviewContent(previewApps(2))

@Preview(widthDp = 320, heightDp = 900, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, heightDp = 900, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun MuteNotificationFoldedAppsPreview() = MuteNotificationPreviewContent(previewApps(7))

@Preview(widthDp = 320, heightDp = 900, showBackground = true)
@Preview(widthDp = 320, heightDp = 900, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun MuteNotificationAllAppsPreview() = MuteNotificationPreviewContent(UiState(apps = persistentListOf()))
