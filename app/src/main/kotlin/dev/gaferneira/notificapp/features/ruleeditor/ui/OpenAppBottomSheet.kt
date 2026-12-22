package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.res.Configuration
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Warning
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import dev.gaferneira.notificapp.core.ui.app.AppIcon
import dev.gaferneira.notificapp.core.ui.mvi.CollectOneOffEffects
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.ActionConfigSheet
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.SingleAppSelectionPicker
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.confirmLabelFor
import dev.gaferneira.notificapp.features.ruleeditor.viewmodel.OpenAppViewModel

private val openAppTexts = OpenTargetTexts(
    automaticMessage = R.string.open_app_automatic_message,
    blockedTitle = R.string.open_app_blocked_title,
    askAutomatic = R.string.open_app_ask_automatic,
)

/** Chooses the app and the lock behavior, and explains the current permission state (rule-action-authoring spec). */
@Composable
internal fun OpenAppBottomSheet(
    modifier: Modifier = Modifier,
    initial: RuleAction?,
    onSave: (RuleAction) -> Unit,
    onDismiss: () -> Unit,
    viewModel: OpenAppViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val requestNotificationPermission = rememberNotificationPermissionRequest()

    LaunchedEffect(initial) { viewModel.onEvent(UiEvent.Initialize(initial)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onEvent(UiEvent.Refresh) }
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
        title = stringResource(R.string.action_type_open_app_label),
        confirmLabel = confirmLabelFor(isEdit = initial != null),
        confirmModifier = Modifier.testTag(RuleEditorTestTags.OPEN_APP_CONFIRM),
        onConfirm = if (state.canSave) ({ viewModel.onEvent(UiEvent.Confirm) }) else null,
        onDismiss = {
            viewModel.onEvent(UiEvent.Dismiss)
            onDismiss()
        },
    ) {
        OpenAppContent(
            state = state,
            onEvent = viewModel::onEvent,
            automaticPermissionApplies = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q,
        )
    }

    if (state.pickerOpen) {
        SingleAppSelectionPicker(
            selectedPackage = state.app?.packageName,
            availableApps = state.availableApps,
            isLoading = state.appsLoading,
            onPick = { app -> app?.let { viewModel.onEvent(UiEvent.PickApp(it)) } },
            onDismiss = { viewModel.onEvent(UiEvent.CloseAppPicker) },
            title = stringResource(R.string.open_app_picker_title),
            allowAny = false,
        )
    }
}

@Composable
internal fun OpenAppContent(
    modifier: Modifier = Modifier,
    state: UiState,
    onEvent: (UiEvent) -> Unit,
    automaticPermissionApplies: Boolean,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.md)) {
        BetaBadge()
        AppChooser(state = state, onClick = { onEvent(UiEvent.OpenAppPicker) })
        OpenAvailabilityCard(
            availability = state.availability,
            texts = openAppTexts,
            onEnableNotifications = { onEvent(UiEvent.EnableNotifications) },
        )
        if (automaticPermissionApplies) {
            OpenAutomaticallyRow(availability = state.availability, onOpenSettings = { onEvent(UiEvent.OpenAutomaticPermissionSettings) })
        }
        LockedBehaviorTitle()
        LockedBehaviorOptions(
            selected = state.lockedBehavior,
            availability = state.availability,
            texts = openAppTexts,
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
private fun AppChooser(modifier: Modifier = Modifier, state: UiState, onClick: () -> Unit) {
    val tokens = NotificappTheme.tokens
    val app = state.app
    val title = stringResource(R.string.open_app_chooser_title)
    val tagged = Modifier.testTag(RuleEditorTestTags.OPEN_APP_CHOOSER)
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.xs)) {
        if (app == null) {
            SheetOptionRow(
                modifier = tagged,
                icon = Icons.Default.Apps,
                title = title,
                supportingText = stringResource(R.string.open_app_chooser_empty),
                onClick = onClick,
            )
        } else {
            SheetOptionRow(
                modifier = tagged,
                leading = { AppIcon(packageName = app.packageName, appName = app.name, size = tokens.sizes.minTouchTarget) },
                title = title,
                supportingText = app.name,
                onClick = onClick,
            )
        }
        if (app != null && state.isAppMissing) {
            AdvisoryCard(
                modifier = Modifier.testTag(RuleEditorTestTags.OPEN_APP_MISSING),
                icon = Icons.Default.Warning,
                title = stringResource(R.string.open_app_missing_title, app.name),
                message = stringResource(R.string.open_app_missing_message),
                tone = AdvisoryTone.Warning,
            )
        }
    }
}

@Composable
private fun OpenAppPreviewContent(state: UiState) {
    NotificappTheme {
        SheetScaffold(
            title = stringResource(R.string.action_type_open_app_label),
            primaryAction = SheetAction(label = confirmLabelFor(isEdit = false), onClick = {}),
            secondaryAction = SheetAction(label = stringResource(R.string.rule_editor_action_cancel), onClick = {}),
        ) {
            OpenAppContent(state = state, onEvent = {}, automaticPermissionApplies = true)
        }
    }
}

private val previewApp = AppInfo("com.example.authenticator", "Authenticator")

private fun previewState(availability: OpenNotificationAvailability, app: AppInfo? = previewApp, isAppMissing: Boolean = false) = UiState(app = app, isAppMissing = isAppMissing, availability = availability)

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun OpenAppAutomaticPreview() = OpenAppPreviewContent(previewState(AUTOMATIC))

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun OpenAppNoAppPreview() = OpenAppPreviewContent(previewState(ALERT, app = null))

@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true)
@Preview(widthDp = 320, fontScale = 1.3f, showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, locale = "es")
@Composable
private fun OpenAppMissingPreview() = OpenAppPreviewContent(previewState(BLOCKED, isAppMissing = true))
