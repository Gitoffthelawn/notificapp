@file:Suppress("MatchingDeclarationName") // Compose component file; the shared sections use the small texts holder

package dev.gaferneira.notificapp.features.ruleeditor.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.annotation.StringRes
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AdvisoryCard
import dev.gaferneira.notificapp.core.designsystem.component.AdvisoryTone
import dev.gaferneira.notificapp.core.designsystem.component.SheetOptionRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.ALERT
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.AUTOMATIC
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability.BLOCKED
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.AlarmToggleRow
import timber.log.Timber

/*
 * Parts shared by the sheets of the actions that open something (Open the notification, Open an app),
 * and the settings intents those and the Mute sheet use.
 */

/** The wording that differs between those sheets. */
internal data class OpenTargetTexts(
    @StringRes val automaticMessage: Int,
    @StringRes val blockedTitle: Int,
    @StringRes val askAutomatic: Int,
)

@Composable
internal fun OpenAvailabilityCard(
    modifier: Modifier = Modifier,
    availability: OpenNotificationAvailability,
    texts: OpenTargetTexts,
    onEnableNotifications: () -> Unit,
) {
    val cardModifier = modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_AVAILABILITY)
    when (availability) {
        AUTOMATIC -> AdvisoryCard(
            modifier = cardModifier,
            icon = Icons.Default.CheckCircle,
            title = stringResource(R.string.open_notification_automatic_title),
            message = stringResource(texts.automaticMessage),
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
            title = stringResource(texts.blockedTitle),
            message = stringResource(R.string.open_notification_blocked_message),
            tone = AdvisoryTone.Warning,
            actionLabel = stringResource(R.string.open_notification_enable_alerts),
            onAction = onEnableNotifications,
            actionModifier = Modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_ENABLE_NOTIFICATIONS),
        )
    }
}

/** The "Open without tapping" switch: it mirrors the system permission, so a tap opens its settings. */
@Composable
internal fun OpenAutomaticallyRow(
    modifier: Modifier = Modifier,
    availability: OpenNotificationAvailability,
    onOpenSettings: () -> Unit,
) {
    val tokens = NotificappTheme.tokens
    val automatic = availability == AUTOMATIC
    AlarmToggleRow(
        modifier = modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_AUTOMATIC_SWITCH),
        label = stringResource(R.string.open_notification_automatic_switch),
        supportingText = stringResource(
            if (automatic) R.string.open_notification_automatic_allowed else R.string.open_notification_automatic_permission,
        ),
        checked = automatic,
        onCheckedChange = { onOpenSettings() },
        contentModifier = Modifier.padding(horizontal = tokens.spacing.md, vertical = tokens.spacing.xs),
    )
}

@Composable
internal fun LockedBehaviorTitle(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.open_notification_locked_title),
        style = MaterialTheme.typography.titleSmall,
        modifier = modifier.semantics { heading() },
    )
}

@Composable
internal fun LockedBehaviorOptions(
    modifier: Modifier = Modifier,
    selected: LockedBehavior,
    availability: OpenNotificationAvailability,
    texts: OpenTargetTexts,
    onSelect: (LockedBehavior) -> Unit,
) {
    Column(modifier = modifier.selectableGroup()) {
        SheetOptionRow(
            modifier = Modifier.testTag(RuleEditorTestTags.OPEN_NOTIFICATION_ASK),
            icon = Icons.Default.LockOpen,
            title = stringResource(R.string.open_notification_locked_ask),
            supportingText = null,
            selected = selected == LockedBehavior.ASK,
            onClick = { onSelect(LockedBehavior.ASK) },
            supportingContent = {
                Text(
                    text = stringResource(
                        if (availability == AUTOMATIC) texts.askAutomatic else R.string.open_notification_ask_alert,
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
            selected = selected == LockedBehavior.SKIP,
            onClick = { onSelect(LockedBehavior.SKIP) },
        )
    }
}

internal fun Context.openOverlaySettings() = openSettings(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, packageSettingsUri()))

internal fun Context.openAppNotificationSettings(target: String = packageName) = openSettings(
    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, target),
    fallback = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageSettingsUri(target)),
)

/** The closest screen listing every app's notifications; before Android 13 that is the app list. */
internal fun Context.openSystemNotificationSettings() = openSettings(
    Intent(
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
        } else {
            Settings.ACTION_APPLICATION_SETTINGS
        },
    ),
    fallback = Intent(Settings.ACTION_SETTINGS),
)

private fun Context.packageSettingsUri(target: String = packageName): Uri = Uri.fromParts("package", target, null)

private fun Context.openSettings(
    intent: Intent,
    fallback: Intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, packageSettingsUri()),
) {
    try {
        startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        runCatching { startActivity(fallback) }
            .onFailure { Timber.w(it, "Could not open fallback settings") }
    }
}
