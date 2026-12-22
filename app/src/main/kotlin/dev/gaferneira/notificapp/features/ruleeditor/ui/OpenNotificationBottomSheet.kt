package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.BetaBadge
import dev.gaferneira.notificapp.core.designsystem.component.HowItWorksSection
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.ALERT
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.AUTOMATIC
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.BLOCKED
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenNotificationContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.OpenNotificationViewModel

private val openNotificationTexts = OpenTargetTexts(
    automaticMessage = R.string.open_notification_automatic_message,
    blockedTitle = R.string.open_notification_blocked_title,
    askAutomatic = R.string.open_notification_ask_automatic,
)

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
            UiEffect.OpenAutomaticSettings -> context.openOverlaySettings()
            UiEffect.RequestNotificationPermission -> {
                requestNotificationPermission()
                viewModel.onEvent(UiEvent.NotificationPermissionReturned)
            }
            UiEffect.OpenNotificationSettings -> context.openAppNotificationSettings()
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
        OpenAvailabilityCard(
            availability = state.availability,
            texts = openNotificationTexts,
            onEnableNotifications = { onEvent(UiEvent.EnableNotifications) },
        )
        if (automaticPermissionApplies) {
            OpenAutomaticallyRow(availability = state.availability, onOpenSettings = { onEvent(UiEvent.OpenAutomaticPermissionSettings) })
        }
        LockedBehaviorTitle()
        LockedBehaviorOptions(
            selected = state.lockedBehavior,
            availability = state.availability,
            texts = openNotificationTexts,
            onSelect = { onEvent(UiEvent.SelectLockedBehavior(it)) },
        )
        HowItWorksSection(
            paragraphs = listOfNotNull(
                if (state.availability != AUTOMATIC) stringResource(R.string.open_notification_help_tap) else null,
                stringResource(R.string.open_notification_help_requested),
            ),
        )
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
