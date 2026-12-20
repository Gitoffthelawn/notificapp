package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.IntentCompat
import coil.compose.SubcomposeAsyncImage
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.CheckboxRow
import dev.gaferneira.notificapp.core.designsystem.component.QuickFilterChip
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.core.ui.utils.toBrush
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundPreset
import dev.gaferneira.notificapp.domain.model.AlarmBackgroundType
import dev.gaferneira.notificapp.domain.model.MAX_ALARM_SNOOZE_DURATION_MINUTES
import dev.gaferneira.notificapp.domain.model.MAX_ALARM_SNOOZE_MAX_COUNT
import dev.gaferneira.notificapp.domain.model.MIN_ALARM_SNOOZE_DURATION_MINUTES
import dev.gaferneira.notificapp.domain.model.MIN_ALARM_SNOOZE_MAX_COUNT
import dev.gaferneira.notificapp.domain.model.VibrationPattern
import dev.gaferneira.notificapp.domain.model.alarmSoundDisplayName
import dev.gaferneira.notificapp.features.ruleeditor.contract.AlarmContract
import dev.gaferneira.notificapp.features.ruleeditor.domain.AlarmOptions
import dev.gaferneira.notificapp.util.formatDurationSeconds

@Composable
internal fun VibrationRow(
    options: AlarmOptions,
    onEvent: (AlarmContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isPickerVisible by remember { mutableStateOf(false) }

    AlarmValueRow(
        title = stringResource(R.string.alarm_vibration_label),
        subtitle = if (options.vibrationEnabled) options.vibrationPattern.displayName() else stringResource(R.string.alarm_off_label),
        toggle = AlarmRowToggle(
            checked = options.vibrationEnabled,
            onCheckedChange = { onEvent(AlarmContract.UiEvent.OnVibrationToggle(it)) },
        ),
        onClick = { isPickerVisible = true },
        modifier = modifier,
    )

    if (isPickerVisible) {
        VibrationPatternPickerDialog(
            selected = options.vibrationPattern,
            onSelect = { pattern ->
                onEvent(AlarmContract.UiEvent.OnVibrationPatternChange(pattern))
                isPickerVisible = false
            },
            onDismiss = { isPickerVisible = false },
        )
    }
}

@Composable
internal fun SnoozeRow(
    options: AlarmOptions,
    onEvent: (AlarmContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        AlarmValueRow(
            title = stringResource(R.string.alarm_snooze_label),
            subtitle = if (options.snoozeEnabled) {
                stringResource(R.string.alarm_snooze_subtitle, options.snoozeDurationMinutes, options.snoozeMaxCount)
            } else {
                stringResource(R.string.alarm_off_label)
            },
            toggle = AlarmRowToggle(
                checked = options.snoozeEnabled,
                onCheckedChange = { onEvent(AlarmContract.UiEvent.OnSnoozeToggle(it)) },
            ),
        )

        if (options.snoozeEnabled) {
            SnoozeSteppers(options = options, onEvent = onEvent)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SilenceAfterRow(
    options: AlarmOptions,
    onEvent: (AlarmContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(text = stringResource(R.string.alarm_silence_after_label), style = MaterialTheme.typography.bodyMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = NotificappTheme.tokens.spacing.sm).selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm),
            verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm),
        ) {
            val presets = listOf(15, 30, 60, 120, 300, 600, 0)
            val values = if (options.silenceAfterSeconds in presets) presets else presets + options.silenceAfterSeconds
            values.forEach { seconds ->
                QuickFilterChip(
                    label = if (seconds == 0) stringResource(R.string.alarm_silence_never) else formatDurationSeconds(seconds).asString(),
                    selected = options.silenceAfterSeconds == seconds,
                    onClick = { onEvent(AlarmContract.UiEvent.OnSilenceAfterChange(seconds)) },
                    role = Role.RadioButton,
                )
            }
        }
    }
}

/** Presets offered for the repeat reminder; all within the domain's 10 s..1 h range. */
private val REPEAT_INTERVAL_PRESETS_SECONDS = listOf(30, 60, 300, 900, 1_800, 3_600)

/** Interval selected when the repeat reminder is switched on; one of [REPEAT_INTERVAL_PRESETS_SECONDS]. */
private const val DEFAULT_REPEAT_ON_SECONDS = 60

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RepeatRow(
    options: AlarmOptions,
    onEvent: (AlarmContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val enabled = options.repeatIntervalSeconds > 0
    Column(modifier = modifier) {
        AlarmValueRow(
            title = stringResource(R.string.alarm_repeat_label),
            subtitle = if (enabled) {
                stringResource(R.string.alarm_repeat_subtitle, formatDurationSeconds(options.repeatIntervalSeconds).asString())
            } else {
                stringResource(R.string.alarm_off_label)
            },
            toggle = AlarmRowToggle(
                checked = enabled,
                onCheckedChange = {
                    val seconds = if (it) DEFAULT_REPEAT_ON_SECONDS else 0
                    onEvent(AlarmContract.UiEvent.OnRepeatIntervalChange(seconds))
                },
            ),
        )

        if (enabled) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = NotificappTheme.tokens.spacing.sm).selectableGroup(),
                horizontalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm),
                verticalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.sm),
            ) {
                REPEAT_INTERVAL_PRESETS_SECONDS.forEach { preset ->
                    QuickFilterChip(
                        label = formatDurationSeconds(preset).asString(),
                        selected = options.repeatIntervalSeconds == preset,
                        onClick = { onEvent(AlarmContract.UiEvent.OnRepeatIntervalChange(preset)) },
                        role = Role.RadioButton,
                    )
                }
            }
        }
    }
}

@Composable
internal fun SoundRow(
    options: AlarmOptions,
    onEvent: (AlarmContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
    isCopyingSound: Boolean = false,
) {
    val context = LocalContext.current
    val soundPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val pickedUri = result.data?.let { data ->
            IntentCompat.getParcelableExtra(data, RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        }
        onEvent(AlarmContract.UiEvent.OnSoundChange(pickedUri?.toString()))
    }

    val defaultSoundLabel = stringResource(R.string.alarm_sound_default)
    val unavailableSoundLabel = stringResource(R.string.alarm_sound_unavailable)
    val soundTitle = remember(options.soundUri, defaultSoundLabel, unavailableSoundLabel) {
        alarmSoundTitle(context, options.soundUri, defaultSoundLabel, unavailableSoundLabel)
    }

    AlarmValueRow(
        title = stringResource(R.string.alarm_sound_label),
        subtitle = when {
            isCopyingSound -> stringResource(R.string.alarm_sound_copying)
            options.soundEnabled -> soundTitle
            else -> stringResource(R.string.alarm_off_label)
        },
        toggle = AlarmRowToggle(
            checked = options.soundEnabled,
            onCheckedChange = { onEvent(AlarmContract.UiEvent.OnSoundToggle(it)) },
        ),
        onClick = {
            if (!options.soundEnabled || isCopyingSound) return@AlarmValueRow
            val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
                putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                if (options.soundUri?.startsWith("file:", ignoreCase = true) != true) {
                    val currentUri = options.soundUri?.let(Uri::parse)
                        ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                    putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, currentUri)
                }
            }
            soundPickerLauncher.launch(intent)
        },
        modifier = modifier,
    )
}

/**
 * Resolves the title for a picked or default alarm sound. Uses [unavailableLabel] when a custom
 * URI cannot be opened, such as after a temporary read grant expires. Uses [defaultLabel] if no
 * ringtone title can be resolved.
 */
private fun alarmSoundTitle(context: Context, soundUri: String?, defaultLabel: String, unavailableLabel: String): String {
    val uri = soundUri?.let(Uri::parse)
        ?: RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
    if (soundUri != null && uri != null) {
        val readable = runCatching {
            context.contentResolver.openAssetFileDescriptor(uri, "r").use { it != null }
        }.getOrDefault(false)
        if (!readable) return unavailableLabel
    }
    return if (uri?.scheme.equals("file", ignoreCase = true)) {
        uri?.lastPathSegment?.let(::alarmSoundDisplayName) ?: unavailableLabel
    } else {
        uri?.let { runCatching { RingtoneManager.getRingtone(context, it)?.getTitle(context) }.getOrNull() } ?: defaultLabel
    }
}

/** Human-readable label for a [VibrationPattern], kept local to the UI since domain stays flat. */
@Composable
private fun VibrationPattern.displayName(): String = when (this) {
    VibrationPattern.BASIC_CALL -> stringResource(R.string.alarm_vibration_pattern_basic_call)
    VibrationPattern.PULSE -> stringResource(R.string.alarm_vibration_pattern_pulse)
    VibrationPattern.LONG -> stringResource(R.string.alarm_vibration_pattern_long)
}

@Composable
private fun VibrationPatternPickerDialog(
    selected: VibrationPattern,
    onSelect: (VibrationPattern) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.alarm_vibration_pattern_dialog_title)) },
        text = {
            Column {
                VibrationPattern.entries.forEach { pattern ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = NotificappTheme.tokens.sizes.minTouchTarget)
                            .selectable(selected = pattern == selected, role = Role.RadioButton, onClick = { onSelect(pattern) })
                            .padding(vertical = NotificappTheme.tokens.spacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = pattern == selected, onClick = null)
                        Spacer(modifier = Modifier.width(NotificappTheme.tokens.spacing.sm))
                        Text(pattern.displayName())
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.alarm_dialog_close)) }
        },
    )
}

@Composable
private fun SnoozeSteppers(
    options: AlarmOptions,
    onEvent: (AlarmContract.UiEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = NotificappTheme.tokens.spacing.sm)) {
        NumberStepper(
            label = stringResource(R.string.alarm_snooze_delay_label),
            valueLabel = stringResource(R.string.alarm_snooze_delay_value, options.snoozeDurationMinutes),
            onDecrement = {
                onEvent(
                    AlarmContract.UiEvent.OnSnoozeDurationChange(
                        (options.snoozeDurationMinutes - 1).coerceIn(MIN_ALARM_SNOOZE_DURATION_MINUTES, MAX_ALARM_SNOOZE_DURATION_MINUTES),
                    ),
                )
            },
            onIncrement = {
                onEvent(
                    AlarmContract.UiEvent.OnSnoozeDurationChange(
                        (options.snoozeDurationMinutes + 1).coerceIn(MIN_ALARM_SNOOZE_DURATION_MINUTES, MAX_ALARM_SNOOZE_DURATION_MINUTES),
                    ),
                )
            },
        )
        Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.xs))
        NumberStepper(
            label = stringResource(R.string.alarm_snooze_max_count_label),
            valueLabel = "${options.snoozeMaxCount}",
            onDecrement = {
                onEvent(
                    AlarmContract.UiEvent.OnSnoozeMaxCountChange(
                        (options.snoozeMaxCount - 1).coerceIn(MIN_ALARM_SNOOZE_MAX_COUNT, MAX_ALARM_SNOOZE_MAX_COUNT),
                    ),
                )
            },
            onIncrement = {
                onEvent(
                    AlarmContract.UiEvent.OnSnoozeMaxCountChange(
                        (options.snoozeMaxCount + 1).coerceIn(MIN_ALARM_SNOOZE_MAX_COUNT, MAX_ALARM_SNOOZE_MAX_COUNT),
                    ),
                )
            },
        )
    }
}

@Composable
private fun NumberStepper(
    label: String,
    valueLabel: String,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium, color = NotificappTheme.tokens.colors.textPrimary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onDecrement) {
                Icon(imageVector = Icons.Default.Remove, contentDescription = stringResource(R.string.alarm_stepper_decrease_cd, label))
            }
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(NotificappTheme.tokens.sizes.minTouchTarget),
            )
            IconButton(onClick = onIncrement) {
                Icon(imageVector = Icons.Default.Add, contentDescription = stringResource(R.string.alarm_stepper_increase_cd, label))
            }
        }
    }
}

/**
 * Preset swatch grid + a trailing image swatch, shown only while full-screen is enabled. The image
 * swatch shows a "+" until an image is picked, then previews it in place of the icon. Picking is
 * the caller's ([dev.gaferneira.notificapp.features.ruleeditor.ui.AlarmBottomSheet]) concern since
 * it owns the picked-but-unsaved URI state; this section only offers the pick action and renders
 * [backgroundImageUri] once known.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AlarmBackgroundSection(
    options: AlarmOptions,
    onBackgroundPresetSelected: (AlarmBackgroundPreset) -> Unit,
    onChooseImageClicked: () -> Unit,
    onImageIsDarkToggle: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val selectedPreset = if (options.backgroundType == AlarmBackgroundType.PRESET) {
        AlarmBackgroundPreset.fromId(options.backgroundPresetId)
    } else {
        null
    }

    Column(modifier = modifier.fillMaxWidth().padding(top = NotificappTheme.tokens.spacing.md)) {
        Text(
            text = stringResource(R.string.alarm_background_label),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = NotificappTheme.tokens.colors.textPrimary,
        )

        Spacer(modifier = Modifier.height(NotificappTheme.tokens.spacing.sm))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(NotificappTheme.tokens.spacing.md),
        ) {
            AlarmBackgroundPreset.entries.forEach { preset ->
                AlarmPresetSwatch(
                    preset = preset,
                    isSelected = preset == selectedPreset,
                    onClick = { onBackgroundPresetSelected(preset) },
                )
            }

            AlarmImagePickerSwatch(
                imageUri = options.backgroundImageUri,
                isSelected = options.backgroundType == AlarmBackgroundType.IMAGE,
                onClick = onChooseImageClicked,
            )
        }

        if (options.backgroundType == AlarmBackgroundType.IMAGE) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = NotificappTheme.tokens.spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CheckboxRow(
                    label = stringResource(R.string.alarm_background_image_dark_label),
                    checked = options.backgroundImageIsDark,
                    onCheckedChange = onImageIsDarkToggle,
                )
            }
        }
    }
}

/**
 * Trailing swatch in the background row: a "+" circle that becomes an image preview once
 * [imageUri] is picked. Tapping it always relaunches the picker, whether adding or changing.
 */
@Composable
private fun AlarmImagePickerSwatch(
    imageUri: String?,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val borderModifier = if (isSelected) {
        Modifier.background(NotificappTheme.tokens.colorScheme.primary, CircleShape).padding(NotificappTheme.tokens.spacing.xxs)
    } else {
        Modifier
    }
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(if (isSelected) tokens.sizes.appIcon + tokens.spacing.xs else tokens.sizes.appIcon)
            .then(borderModifier)
            .clip(CircleShape)
            .background(NotificappTheme.tokens.colors.tile)
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (imageUri != null) {
            SubcomposeAsyncImage(
                model = imageUri,
                contentDescription = stringResource(R.string.alarm_background_image_cd),
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = stringResource(R.string.alarm_background_choose_image_cd),
                tint = NotificappTheme.tokens.colors.textSecondary,
            )
        }
    }
}

@StringRes
private fun AlarmBackgroundPreset.labelRes(): Int = when (this) {
    AlarmBackgroundPreset.SUNRISE -> R.string.alarm_background_preset_sunrise
    AlarmBackgroundPreset.OCEAN -> R.string.alarm_background_preset_ocean
    AlarmBackgroundPreset.MIDNIGHT -> R.string.alarm_background_preset_midnight
    AlarmBackgroundPreset.FOREST -> R.string.alarm_background_preset_forest
    AlarmBackgroundPreset.LAVENDER -> R.string.alarm_background_preset_lavender
    AlarmBackgroundPreset.CORAL -> R.string.alarm_background_preset_coral
}

@Composable
private fun AlarmPresetSwatch(
    preset: AlarmBackgroundPreset,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tokens = NotificappTheme.tokens
    val borderModifier = if (isSelected) {
        Modifier.background(NotificappTheme.tokens.colorScheme.primary, CircleShape).padding(NotificappTheme.tokens.spacing.xxs)
    } else {
        Modifier
    }
    val presetName = stringResource(preset.labelRes())
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(if (isSelected) tokens.sizes.appIcon + tokens.spacing.xs else tokens.sizes.appIcon)
            .then(borderModifier)
            .clip(CircleShape)
            .background(preset.toBrush())
            .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = presetName },
    )
}

/**
 * Warns when the full-screen alarm is enabled but the app cannot use full-screen intents (Android
 * 14+ restricts `USE_FULL_SCREEN_INTENT`). Without the grant, the OS downgrades the call-style
 * screen to a plain notification, so the toggle appears to do nothing. Routes to the system grant
 * screen. On Android 13 and below the permission is granted at install, so nothing is shown.
 */
@Composable
internal fun FullScreenIntentPermissionHint(modifier: Modifier = Modifier) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
    val context = LocalContext.current
    val notificationManager = context.getSystemService(NotificationManager::class.java)
    if (notificationManager?.canUseFullScreenIntent() == true) return

    Column(modifier = modifier.fillMaxWidth().padding(top = NotificappTheme.tokens.spacing.sm)) {
        Text(
            text = stringResource(R.string.alarm_fullscreen_permission_warning),
            style = MaterialTheme.typography.bodySmall,
            color = NotificappTheme.tokens.colorScheme.error,
        )
        TextButton(
            onClick = {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT)
                        .setData(Uri.fromParts("package", context.packageName, null)),
                )
            },
        ) {
            Text(stringResource(R.string.alarm_fullscreen_permission_grant))
        }
    }
}

/**
 * A labeled switch row used for the alarm's on/off options (full-screen).
 */
@Composable
internal fun AlarmToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = NotificappTheme.tokens.sizes.minTouchTarget)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = NotificappTheme.tokens.colors.textPrimary,
        )
        Switch(
            checked = checked,
            onCheckedChange = null,
        )
    }
}

/**
 * A row's toggle state, grouped so [AlarmValueRow] stays under detekt's `LongParameterList`
 * threshold (6).
 */
private data class AlarmRowToggle(val checked: Boolean, val onCheckedChange: (Boolean) -> Unit)

/**
 * Value-summarizing row for Sound/Vibration/Snooze: bold title + colored subtitle showing the
 * current value + trailing switch. The whole row is tappable to open its picker; the switch
 * toggles the feature on/off independently.
 */
@Composable
private fun AlarmValueRow(
    title: String,
    subtitle: String,
    toggle: AlarmRowToggle,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = NotificappTheme.tokens.sizes.minTouchTarget)
            .padding(vertical = NotificappTheme.tokens.spacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = NotificappTheme.tokens.colors.textPrimary,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = NotificappTheme.tokens.colorScheme.primary,
            )
        }
        Switch(
            checked = toggle.checked,
            onCheckedChange = toggle.onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title },
        )
    }
}

/**
 * Warns the user when notification permission is missing and offers a manual grant. The alarm's
 * Dismiss/Snooze controls live on the ongoing notification, so without this permission the alarm is
 * refused at trigger time (it would otherwise be unstoppable). The permission is *requested* when
 * the user commits the alarm action (the sheet's "Add" button), not when this warning renders.
 */
@Composable
internal fun AlarmNotificationPermissionGate(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var notificationsEnabled by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) {
        notificationsEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    if (notificationsEnabled) return

    Column(modifier = modifier.fillMaxWidth().padding(bottom = NotificappTheme.tokens.spacing.md)) {
        Text(
            text = stringResource(R.string.alarm_permission_warning),
            style = MaterialTheme.typography.bodySmall,
            color = NotificappTheme.tokens.colorScheme.error,
        )
        TextButton(
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                }
            },
        ) {
            Text(stringResource(R.string.alarm_permission_grant))
        }
    }
}
