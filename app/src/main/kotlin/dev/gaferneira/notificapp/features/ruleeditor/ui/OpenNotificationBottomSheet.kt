package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AdvisoryCard
import dev.gaferneira.notificapp.core.designsystem.component.AdvisoryTone
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.HowItWorksSection
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.ALERT
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.AUTOMATIC
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.BLOCKED
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.AlarmToggleRow
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.OpenNotificationViewModel
import timber.log.Timber

/** Configures the lock behavior and explains the current permission state (rule-action-authoring spec). */
@Composable
fun OpenNotificationBottomSheet(
    modifier: Modifier = Modifier,
    initial: RuleAction?,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: OpenNotificationViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requestNotificationPermission = rememberNotificationPermissionRequest()

    LaunchedEffect(initial) { viewModel.onEvent(UiEvent.Initialize(initial)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onEvent(UiEvent.RefreshAvailability) }
    CollectOneOffEffects(viewModel.effect) { effect ->
        when (effect) {
            is UiEffect.Save -> onSave(effect.action)
            UiEffect.OpenAutomaticSettings -> context.openSettings(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, context.packageSettingsUri()),
            )
            UiEffect.RequestNotificationPermission -> {
                requestNotificationPermission()
                viewModel.onEvent(UiEvent.NotificationPermissionReturned)
            }
            UiEffect.OpenNotificationSettings -> context.openSettings(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
            )
        }
    }

    ActionConfigSheet(
        modifier = modifier,
        title = stringResource(R.string.action_type_open_notification_label),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        onConfirm = { viewModel.onEvent(UiEvent.Confirm) },
        onDismiss = {
            viewModel.onEvent(UiEvent.Dismiss)
            onDismiss()
        },
    ) {
        OpenNotificationContent(
            state = state,
            onEvent = viewModel::onEvent,
            automaticPermissionApplies = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
        )
    }
}

@Composable
internal fun OpenNotificationContent(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
    automaticPermissionApplies: Boolean,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        BetaBadge()
        AvailabilityCard(availability = state.availability, onEvent = onEvent)
        if (automaticPermissionApplies) {
            val automatic = state.availability == AUTOMATIC
            AlarmToggleRow(
                modifier = Modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_AUTOMATIC_SWITCH),
                label = stringResource(R.string.open_notification_automatic_switch),
                supportingText = stringResource(
                    if (automatic) R.string.open_notification_automatic_allowed else R.string.open_notification_automatic_permission,
                ),
                checked = automatic,
                onCheckedChange = { onEvent(UiEvent.OpenAutomaticPermissionSettings) },
                contentModifier = Modifier.padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.xs),
            )
        }
        Text(
            text = stringResource(R.string.open_notification_locked_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        LockedBehaviorOptions(state = state, onSelect = { onEvent(UiEvent.SelectLockedBehavior(it)) })
        HowItWorksSection(
            paragraphs = listOfNotNull(
                if (state.availability != AUTOMATIC) stringResource(R.string.open_notification_help_tap) else null,
                stringResource(R.string.open_notification_help_requested),
            ),
        )
    }
}

@Composable
private fun AvailabilityCard(
    modifier: Modifier = Modifier,
    availability: OpenNotificationAvailability,
    onEvent: (UiEvent) -> Unit,
) {
    val cardModifier = modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_AVAILABILITY)
    when (availability) {
        AUTOMATIC -> AdvisoryCard(
            modifier = cardModifier,
            icon = Icons.Default.CheckCircle,
            title = stringResource(R.string.open_notification_automatic_title),
            message = stringResource(R.string.open_notification_automatic_message),
            tone = AdvisoryTone.Info,
        )
        ALERT -> AdvisoryCard(
            modifier = cardModifier,
            icon = Icons.Default.TouchApp,
            title = stringResource(R.string.open_notification_alert_title),
            message = stringResource(R.string.open_notification_alert_message),
            tone = AdvisoryTone.Info,
        )
        BLOCKED -> AdvisoryCard(
            modifier = cardModifier,
            icon = Icons.Default.NotificationsOff,
            title = stringResource(R.string.open_notification_blocked_title),
            message = stringResource(R.string.open_notification_blocked_message),
            tone = AdvisoryTone.Warning,
            actionLabel = stringResource(R.string.open_notification_enable_alerts),
            onAction = { onEvent(UiEvent.EnableNotifications) },
            actionModifier = Modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_ENABLE_NOTIFICATIONS),
        )
    }
}

@Composable
private fun LockedBehaviorOptions(
    modifier: Modifier = Modifier,
    state: UiState,
    onSelect: (LockedBehavior) -> Unit,
) {
    Column(modifier = modifier.selectableGroup()) {
        SheetOptionRow(
            modifier = Modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_ASK),
            icon = Icons.Default.LockOpen,
            title = stringResource(R.string.open_notification_locked_ask),
            supportingText = null,
            selected = state.lockedBehavior == LockedBehavior.ASK,
            onClick = { onSelect(LockedBehavior.ASK) },
            supportingContent = {
                Text(
                    text = stringResource(
                        if (state.availability == AUTOMATIC) R.string.open_notification_ask_automatic else R.string.open_notification_ask_alert,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = NotificappTheme.tokens.colors.textSecondary,
                )
            },
        )
        SheetOptionRow(
            modifier = Modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_SKIP),
            icon = Icons.Default.Block,
            title = stringResource(R.string.open_notification_locked_skip),
            supportingText = stringResource(R.string.open_notification_skip_message),
            selected = state.lockedBehavior == LockedBehavior.SKIP,
            onClick = { onSelect(LockedBehavior.SKIP) },
        )
    }
}

private fun Context.packageSettingsUri(): Uri = Uri.fromParts("package", packageName, null)

private fun Context.openSettings(intent: Intent) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageSettingsUri())) }
            .onFailure { Timber.w(it, "Could not open app details settings") }
    }
}

@Composable
private fun OpenNotificationPreviewContent(
    availability: OpenNotificationAvailability,
    automaticPermissionApplies: Boolean = true,
) {
    NotificappTheme {
        SheetScaffold(
            title = stringResource(R.string.action_type_open_notification_label),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
        ) {
            OpenNotificationContent(
                state = UiState(availability = availability),
                onEvent = {},
                automaticPermissionApplies = automaticPermissionApplies,
            )
        }
    }
}

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun OpenNotificationAutomaticPreview() = OpenNotificationPreviewContent(AUTOMATIC)

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun OpenNotificationAlertPreview() = OpenNotificationPreviewContent(ALERT)

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun OpenNotificationBlockedPreview() = OpenNotificationPreviewContent(BLOCKED)

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Composable
private fun OpenNotificationLegacyPreview() = OpenNotificationPreviewContent(AUTOMATIC, automaticPermissionApplies = false)
