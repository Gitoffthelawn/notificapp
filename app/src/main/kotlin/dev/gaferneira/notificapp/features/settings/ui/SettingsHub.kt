package dev.gaferneira.notificapp.features.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Webhook
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.AttentionRow
import dev.gaferneira.notificapp.core.designsystem.component.GroupedListCard
import dev.gaferneira.notificapp.core.designsystem.component.NotificappCard
import dev.gaferneira.notificapp.core.designsystem.component.SectionHeader
import dev.gaferneira.notificapp.core.designsystem.component.StatusPillTone
import dev.gaferneira.notificapp.core.designsystem.component.StatusToggleRow
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.text.currentLocale
import dev.gaferneira.notificapp.domain.model.preferences.AppLanguage
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiEvent
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiState
import dev.gaferneira.notificapp.features.settings.ui.components.SettingsRow

/** Which picker sheet the hub is showing. */
private enum class HubSheet { Theme, Language, Alarms }

/**
 * The Settings hub body: monitoring status card (with attention rows only when something needs
 * fixing), then the General, Actions and More grouped cards. Sized to fit a phone without scrolling at the
 * default font scale; the caller makes it scrollable for larger fonts.
 */
@Composable
internal fun SettingsHub(
    uiState: UiState,
    versionName: String,
    onEvent: (UiEvent) -> Unit,
    onOpenNotificationAccess: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    var sheet by rememberSaveable { mutableStateOf<HubSheet?>(null) }
    Column(
        modifier = modifier.testTag(SettingsTestTags.HUB),
        verticalArrangement = Arrangement.spacedBy(tokens.spacing.sectionGap),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(tokens.spacing.sm)) {
            MonitoringStatusCard(uiState = uiState, onEvent = onEvent)
            if (!uiState.isNotificationListenerActive) {
                AttentionRow(
                    text = stringResource(R.string.settings_attention_access),
                    onClick = onOpenNotificationAccess,
                    modifier = Modifier.testTag(SettingsTestTags.ATTENTION_ACCESS),
                )
            }
            if (!uiState.isIgnoringBatteryOptimizations) {
                AttentionRow(
                    text = stringResource(R.string.settings_attention_battery),
                    onClick = { onEvent(UiEvent.OnOpenBatterySettingsClicked) },
                    modifier = Modifier.testTag(SettingsTestTags.ATTENTION_BATTERY),
                )
            }
        }
        GeneralCard(uiState = uiState, onEvent = onEvent, onShowSheet = { sheet = it })
        ActionsCard(uiState = uiState, onEvent = onEvent, onShowSheet = { sheet = it })
        MoreCard(uiState = uiState, versionName = versionName, onEvent = onEvent)
    }
    HubSheets(
        sheet = sheet,
        uiState = uiState,
        onEvent = onEvent,
        onDismiss = { sheet = null },
    )
}

@Composable
private fun MonitoringStatusCard(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    NotificappCard(modifier = modifier.testTag(SettingsTestTags.STATUS_CARD)) {
        // The card style already pads its content; the row below inherits that inset.
        MonitoringToggleRow(
            uiState = uiState,
            onCheckedChange = { onEvent(UiEvent.OnMonitoringPausedChanged(!it)) },
        )
    }
}

/**
 * One row that is both the status readout and the pause control: a toned status icon, the status
 * title with the monitored-apps subtitle, and a switch meaning "monitoring on". The whole row
 * toggles, so TalkBack announces it as a single switch.
 */
@Composable
private fun MonitoringToggleRow(
    uiState: UiState,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tone = when {
        !uiState.isNotificationListenerActive -> StatusPillTone.Error
        uiState.monitoringPaused -> StatusPillTone.Warning
        else -> StatusPillTone.Positive
    }
    val icon = when (tone) {
        StatusPillTone.Error -> Icons.Default.NotificationsOff
        StatusPillTone.Warning -> Icons.Default.PauseCircle
        else -> Icons.Default.CheckCircle
    }
    val title = stringResource(
        when (tone) {
            StatusPillTone.Error -> R.string.settings_status_no_access
            StatusPillTone.Warning -> R.string.settings_status_paused
            else -> R.string.settings_status_active
        },
    )
    val subtitle = if (uiState.hasMonitoredApps) {
        pluralStringResource(R.plurals.settings_apps_monitored, uiState.monitoredAppsCount, uiState.monitoredAppsCount)
    } else {
        stringResource(R.string.settings_apps_none)
    }
    StatusToggleRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        tone = tone,
        checked = !uiState.monitoringPaused,
        onCheckedChange = onCheckedChange,
        modifier = modifier.testTag(SettingsTestTags.PAUSE_SWITCH),
    )
}

@Composable
private fun GeneralCard(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onShowSheet: (HubSheet) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
        SectionHeader(title = stringResource(R.string.settings_section_general))
        GroupedListCard(
            items = GeneralRow.entries,
            modifier = Modifier.testTag(SettingsTestTags.GENERAL_CARD),
        ) { row ->
            when (row) {
                GeneralRow.Apps -> SettingsRow(
                    icon = Icons.Default.Apps,
                    title = stringResource(R.string.settings_monitored_apps_title),
                    value = if (uiState.hasMonitoredApps) {
                        pluralStringResource(R.plurals.settings_apps_count, uiState.monitoredAppsCount, uiState.monitoredAppsCount)
                    } else {
                        stringResource(R.string.settings_apps_value_none)
                    },
                    onClick = { onEvent(UiEvent.OnSelectAppsClicked) },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_MONITORED_APPS),
                )
                GeneralRow.Theme -> SettingsRow(
                    icon = Icons.Default.DarkMode,
                    title = stringResource(R.string.settings_theme_title),
                    value = uiState.themePreference.label(),
                    onClick = { onShowSheet(HubSheet.Theme) },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_THEME),
                )
                GeneralRow.Language -> SettingsRow(
                    icon = Icons.Default.Language,
                    title = stringResource(R.string.settings_language_title),
                    value = uiState.appLanguage.label(),
                    onClick = { onShowSheet(HubSheet.Language) },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_LANGUAGE),
                )
            }
        }
    }
}

private enum class GeneralRow { Apps, Theme, Language }

/** Settings that only apply to specific rule actions. */
private enum class ActionsRow { Alarms, Webhooks }

private enum class MoreRow { DataStorage, About }

@Composable
private fun ActionsCard(
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onShowSheet: (HubSheet) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
        SectionHeader(title = stringResource(R.string.settings_section_actions))
        GroupedListCard(
            items = ActionsRow.entries,
            modifier = Modifier.testTag(SettingsTestTags.ACTIONS_CARD),
        ) { row ->
            when (row) {
                ActionsRow.Alarms -> SettingsRow(
                    icon = Icons.Default.Alarm,
                    title = stringResource(R.string.settings_alarms_title),
                    subtitle = stringResource(
                        if (uiState.alarmVolumeButtonsEnabled) {
                            R.string.settings_alarms_subtitle_volume_on
                        } else {
                            R.string.settings_alarms_subtitle_volume_off
                        },
                    ),
                    onClick = { onShowSheet(HubSheet.Alarms) },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_ALARMS),
                )
                ActionsRow.Webhooks -> SettingsRow(
                    icon = Icons.Default.Webhook,
                    title = stringResource(R.string.settings_webhooks_row_title),
                    onClick = { onEvent(UiEvent.OnWebhooksClicked) },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_WEBHOOKS),
                )
            }
        }
    }
}

@Composable
private fun MoreCard(
    uiState: UiState,
    versionName: String,
    onEvent: (UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(tokens.spacing.headerGap)) {
        SectionHeader(title = stringResource(R.string.settings_section_more))
        GroupedListCard(
            items = MoreRow.entries,
            modifier = Modifier.testTag(SettingsTestTags.MORE_CARD),
        ) { row ->
            when (row) {
                MoreRow.DataStorage -> SettingsRow(
                    icon = Icons.Default.Storage,
                    title = stringResource(R.string.settings_data_storage_title),
                    subtitle = dataStorageSubtitle(uiState),
                    onClick = { onEvent(UiEvent.OnDataStorageClicked) },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_DATA_STORAGE),
                )
                MoreRow.About -> SettingsRow(
                    icon = Icons.Default.Info,
                    title = stringResource(R.string.settings_about_title),
                    subtitle = stringResource(R.string.settings_about_version, versionName),
                    onClick = { onEvent(UiEvent.OnAboutClicked) },
                    trailing = if (uiState.hasCrashReport) {
                        { CrashIndicatorDot() }
                    } else {
                        null
                    },
                    modifier = Modifier.testTag(SettingsTestTags.ROW_ABOUT),
                )
            }
        }
    }
}

/** "2.4 MB · Keep forever"-style summary; just the retention while the storage snapshot loads. */
@Composable
private fun dataStorageSubtitle(uiState: UiState): String {
    val retention = uiState.retentionPeriod.label()
    val size = uiState.storageStats?.databaseSizeBytes?.toHumanReadableSize(currentLocale())
    return if (size == null) retention else stringResource(R.string.settings_data_storage_subtitle, size, retention)
}

/** Decorative coral dot telling the user a crash report waits in About. */
@Composable
private fun CrashIndicatorDot(modifier: Modifier = Modifier) {
    val tokens = NotificappTheme.tokens
    val description = stringResource(R.string.settings_about_crash_indicator_cd)
    Box(
        modifier = modifier
            .testTag(SettingsTestTags.ABOUT_CRASH_DOT)
            .size(tokens.sizes.indicatorDot)
            .background(tokens.colors.accent, CircleShape)
            .semantics { contentDescription = description },
    )
}

@Composable
private fun HubSheets(
    sheet: HubSheet?,
    uiState: UiState,
    onEvent: (UiEvent) -> Unit,
    onDismiss: () -> Unit,
) {
    when (sheet) {
        HubSheet.Theme -> SettingsChoiceSheet(
            title = stringResource(R.string.settings_theme_title),
            options = ThemePreference.entries,
            selected = uiState.themePreference,
            optionKey = { it.name },
            optionLabel = { it.label() },
            optionIcon = { it.icon() },
            onSelect = {
                onEvent(UiEvent.OnThemeChanged(it))
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        HubSheet.Language -> SettingsChoiceSheet(
            title = stringResource(R.string.settings_language_title),
            options = AppLanguage.entries,
            selected = uiState.appLanguage,
            optionKey = { it.name },
            optionLabel = { it.label() },
            optionIcon = { it.icon() },
            onSelect = {
                onEvent(UiEvent.AppLanguageChanged(it))
                onDismiss()
            },
            onDismiss = onDismiss,
        )
        HubSheet.Alarms -> AlarmSettingsSheet(
            volumeButtonsEnabled = uiState.alarmVolumeButtonsEnabled,
            onVolumeButtonsChanged = { onEvent(UiEvent.OnAlarmVolumeButtonsChanged(it)) },
            onDismiss = onDismiss,
        )
        null -> Unit
    }
}
