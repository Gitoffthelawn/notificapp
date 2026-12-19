package dev.gaferneira.notificapp.domain.model

/**
 * Configuration key for the alarm sound URI (as a string). Absent/null means "use the device's
 * default alarm sound".
 */
const val ALARM_SOUND_URI_KEY = "alarm_sound_uri"

/**
 * Configuration key for whether the alarm should also vibrate the device.
 */
const val ALARM_VIBRATION_ENABLED_KEY = "alarm_vibration_enabled"

/**
 * Default vibration setting for the alarm action.
 */
const val DEFAULT_ALARM_VIBRATION_ENABLED = true

/**
 * Configuration key for whether the alarm shows the full-screen, call-style UI (vs. only the
 * ongoing notification).
 */
const val ALARM_FULLSCREEN_ENABLED_KEY = "alarm_fullscreen_enabled"

/**
 * Default full-screen setting for the alarm action.
 */
const val DEFAULT_ALARM_FULLSCREEN_ENABLED = false

/**
 * Configuration key for whether the alarm plays audio while ringing.
 */
const val ALARM_SOUND_ENABLED_KEY = "alarm_sound_enabled"

/**
 * Default sound-enabled setting for the alarm action.
 */
const val DEFAULT_ALARM_SOUND_ENABLED = true

/**
 * Configuration key for the selected named vibration pattern's [VibrationPattern.id].
 */
const val ALARM_VIBRATION_PATTERN_KEY = "alarm_vibration_pattern"

/**
 * Configuration key for whether the Snooze action is offered while the alarm rings.
 */
const val ALARM_SNOOZE_ENABLED_KEY = "alarm_snooze_enabled"

/**
 * Default snooze-enabled setting for the alarm action.
 */
const val DEFAULT_ALARM_SNOOZE_ENABLED = false

/**
 * Configuration key for the alarm-scoped snooze delay, in minutes. Distinct from
 * [SNOOZE_DURATION_MINUTES_KEY], which belongs to the separate `SNOOZE_NOTIFICATION` action type.
 */
const val ALARM_SNOOZE_DURATION_MINUTES_KEY = "alarm_snooze_duration_minutes"

/**
 * Default alarm snooze delay, in minutes.
 */
const val DEFAULT_ALARM_SNOOZE_DURATION_MINUTES = 5

/**
 * Alarm snooze delay is clamped to this range, mirroring the [FLASH_COUNT_KEY] defense-in-depth
 * coercion pattern.
 */
const val MIN_ALARM_SNOOZE_DURATION_MINUTES = 1
const val MAX_ALARM_SNOOZE_DURATION_MINUTES = 60

/**
 * Configuration key for the maximum number of times an alarm may be snoozed before Snooze stops
 * being offered.
 */
const val ALARM_SNOOZE_MAX_COUNT_KEY = "alarm_snooze_max_count"

/**
 * Default maximum snooze count. Also the value a rule with no `ALARM_SNOOZE_MAX_COUNT_KEY` in
 * config resolves to, so the snooze loop is always bounded.
 */
const val DEFAULT_ALARM_SNOOZE_MAX_COUNT = 3

/**
 * Alarm max snooze count is clamped to this range, mirroring the [FLASH_COUNT_KEY]
 * defense-in-depth coercion pattern.
 */
const val MIN_ALARM_SNOOZE_MAX_COUNT = 1
const val MAX_ALARM_SNOOZE_MAX_COUNT = 10

/**
 * Configuration key for the alarm full-screen UI background source (an [AlarmBackgroundType] name).
 */
const val ALARM_BACKGROUND_TYPE_KEY = "alarm_background_type"

/**
 * Configuration key for the selected background preset's [AlarmBackgroundPreset.id], used when
 * [ALARM_BACKGROUND_TYPE_KEY] is `PRESET`.
 */
const val ALARM_BACKGROUND_PRESET_KEY = "alarm_background_preset"

/**
 * Configuration key for the persisted custom background image URI (as a string), used when
 * [ALARM_BACKGROUND_TYPE_KEY] is `IMAGE`.
 */
const val ALARM_BACKGROUND_IMAGE_URI_KEY = "alarm_background_image_uri"

/**
 * Configuration key for whether the user-picked custom background image (used when
 * [ALARM_BACKGROUND_TYPE_KEY] is `IMAGE`) is dark, so the ringing alarm UI should render its
 * title/text in light/white instead of following the system theme. Unlike [AlarmBackgroundPreset],
 * a custom image's brightness cannot be hardcoded per-instance, so the user is asked to set this.
 */
const val ALARM_BACKGROUND_IMAGE_IS_DARK_KEY = "alarm_background_image_is_dark"

/**
 * Default "is the custom background image dark" setting — `true`, matching the existing renderer's
 * fixed 35%-alpha black scrim drawn under every custom image (see `SCRIM_ALPHA` in
 * `AlarmActivity.kt`), so the default text color assumption matches what's already drawn until the
 * user says otherwise.
 */
const val DEFAULT_ALARM_BACKGROUND_IMAGE_IS_DARK = true

/**
 * Configuration key for the rule-safety cooldown, in seconds: after this alarm fires, further
 * matches are suppressed (backed by [dev.gaferneira.notificapp.core.notification.action.NotificationThrottleTracker])
 * until the window elapses. `0` disables cooldown - the alarm fires on every match.
 */
const val ALARM_COOLDOWN_SECONDS_KEY = "alarm_cooldown_seconds"

/**
 * Default alarm cooldown in seconds - disabled, so the alarm fires on every match.
 */
const val DEFAULT_ALARM_COOLDOWN_SECONDS = 0

/**
 * Alarm cooldown is clamped to this range, mirroring the [FLASH_COUNT_KEY] defense-in-depth
 * coercion pattern. The upper bound is generous (24h) since a rule author may legitimately want
 * a long-lived "don't re-alarm today" cooldown.
 */
const val MIN_ALARM_COOLDOWN_SECONDS = 0
const val MAX_ALARM_COOLDOWN_SECONDS = 86_400

/**
 * Configuration key for the repeat-reminder interval, in seconds: the alarm re-fires (one sound
 * pass plus one vibration cycle) every N seconds until the user dismisses or snoozes it, or until
 * the source notification is removed (via `AlarmController.stopIfSource`; a preview with no source
 * repeats until dismissed). `0` disables repeating - the alarm loops continuously as before.
 */
const val ALARM_REPEAT_INTERVAL_SECONDS_KEY = "alarm_repeat_interval_seconds"

/**
 * Default repeat interval - disabled, so existing rules keep the continuous looping behavior.
 */
const val DEFAULT_ALARM_REPEAT_INTERVAL_SECONDS = 0

/**
 * A non-zero repeat interval is clamped to this range (`0` stays "off").
 */
const val MIN_ALARM_REPEAT_INTERVAL_SECONDS = 10
const val MAX_ALARM_REPEAT_INTERVAL_SECONDS = 3_600

/** Maximum duration of an unanswered ringing session. A missing key or zero means Never. */
const val ALARM_SILENCE_AFTER_SECONDS_KEY = "alarm_silence_after_seconds"
const val DEFAULT_ALARM_SILENCE_AFTER_SECONDS = 0
const val DEFAULT_NEW_ALARM_SILENCE_AFTER_SECONDS = 60
const val MIN_ALARM_SILENCE_AFTER_SECONDS = 15
const val MAX_ALARM_SILENCE_AFTER_SECONDS = 600

internal fun normalizeAlarmSilenceAfterSeconds(seconds: Int): Int = if (seconds <= 0) {
    DEFAULT_ALARM_SILENCE_AFTER_SECONDS
} else {
    seconds.coerceIn(MIN_ALARM_SILENCE_AFTER_SECONDS, MAX_ALARM_SILENCE_AFTER_SECONDS)
}

/**
 * Normalizes a repeat interval: `0` or negative means off, anything else is clamped to
 * [MIN_ALARM_REPEAT_INTERVAL_SECONDS]..[MAX_ALARM_REPEAT_INTERVAL_SECONDS].
 */
fun normalizeAlarmRepeatIntervalSeconds(seconds: Int): Int = if (seconds <= 0) {
    DEFAULT_ALARM_REPEAT_INTERVAL_SECONDS
} else {
    seconds.coerceIn(MIN_ALARM_REPEAT_INTERVAL_SECONDS, MAX_ALARM_REPEAT_INTERVAL_SECONDS)
}

/**
 * Get the configured alarm sound URI, or null to use the device's default alarm sound.
 */
fun RuleAction.getAlarmSoundUri(): String? = config[ALARM_SOUND_URI_KEY]

/**
 * Whether the alarm should also vibrate the device, or the default if not set.
 */
fun RuleAction.isAlarmVibrationEnabled(): Boolean = config[ALARM_VIBRATION_ENABLED_KEY]?.toBooleanStrictOrNull()
    ?: DEFAULT_ALARM_VIBRATION_ENABLED

/**
 * Whether the alarm shows the full-screen, call-style UI, or the default if not set.
 */
fun RuleAction.isAlarmFullScreenEnabled(): Boolean = config[ALARM_FULLSCREEN_ENABLED_KEY]?.toBooleanStrictOrNull()
    ?: DEFAULT_ALARM_FULLSCREEN_ENABLED

/**
 * Whether the alarm plays audio while ringing, or the default if not set.
 */
fun RuleAction.isAlarmSoundEnabled(): Boolean = config[ALARM_SOUND_ENABLED_KEY]?.toBooleanStrictOrNull()
    ?: DEFAULT_ALARM_SOUND_ENABLED

/**
 * Get the selected named vibration pattern, falling back to the default pattern when unset
 * or when the stored id doesn't match any known pattern (e.g. a malformed import).
 */
fun RuleAction.getAlarmVibrationPattern(): VibrationPattern = VibrationPattern.fromId(config[ALARM_VIBRATION_PATTERN_KEY])

/**
 * Whether the Snooze action is offered while the alarm rings, or the default if not set.
 */
fun RuleAction.isAlarmSnoozeEnabled(): Boolean = config[ALARM_SNOOZE_ENABLED_KEY]?.toBooleanStrictOrNull()
    ?: DEFAULT_ALARM_SNOOZE_ENABLED

/**
 * Get the alarm-scoped snooze delay in minutes, clamped to a sane range regardless of what's
 * stored in config (defense in depth against a malformed or imported rule).
 */
fun RuleAction.getAlarmSnoozeDurationMinutes(): Int = (
    config[ALARM_SNOOZE_DURATION_MINUTES_KEY]?.toIntOrNull() ?: DEFAULT_ALARM_SNOOZE_DURATION_MINUTES
    ).coerceIn(MIN_ALARM_SNOOZE_DURATION_MINUTES, MAX_ALARM_SNOOZE_DURATION_MINUTES)

/**
 * Get the maximum number of times this alarm may be snoozed, clamped to a sane range
 * regardless of what's stored in config. A rule with no key present resolves to [DEFAULT_ALARM_SNOOZE_MAX_COUNT].
 */
fun RuleAction.getAlarmSnoozeMaxCount(): Int = (config[ALARM_SNOOZE_MAX_COUNT_KEY]?.toIntOrNull() ?: DEFAULT_ALARM_SNOOZE_MAX_COUNT)
    .coerceIn(MIN_ALARM_SNOOZE_MAX_COUNT, MAX_ALARM_SNOOZE_MAX_COUNT)

/**
 * Get the alarm full-screen UI background source, falling back to [AlarmBackgroundType.NONE]
 * when unset or when the stored value doesn't match any known type.
 */
fun RuleAction.getAlarmBackgroundType(): AlarmBackgroundType = AlarmBackgroundType.fromName(config[ALARM_BACKGROUND_TYPE_KEY])

/**
 * Get the selected background preset's id (meaningful only when [getAlarmBackgroundType] is
 * `PRESET`); resolve it via [AlarmBackgroundPreset.fromId] before rendering.
 */
fun RuleAction.getAlarmBackgroundPresetId(): String? = config[ALARM_BACKGROUND_PRESET_KEY]

/**
 * Get the persisted custom background image URI (meaningful only when
 * [getAlarmBackgroundType] is `IMAGE`), or `null` if none was picked.
 */
fun RuleAction.getAlarmBackgroundImageUri(): String? = config[ALARM_BACKGROUND_IMAGE_URI_KEY]

/**
 * Whether the custom background image (meaningful only when [getAlarmBackgroundType] is
 * `IMAGE`) is dark, or the default if not set.
 */
fun RuleAction.isAlarmBackgroundImageDark(): Boolean = config[ALARM_BACKGROUND_IMAGE_IS_DARK_KEY]?.toBooleanStrictOrNull()
    ?: DEFAULT_ALARM_BACKGROUND_IMAGE_IS_DARK

/**
 * Get the configured alarm cooldown in seconds, clamped to a sane range regardless of what's
 * stored in config (defense in depth against a malformed or imported rule). `0` means disabled.
 */
fun RuleAction.getAlarmCooldownSeconds(): Int = (config[ALARM_COOLDOWN_SECONDS_KEY]?.toIntOrNull() ?: DEFAULT_ALARM_COOLDOWN_SECONDS)
    .coerceIn(MIN_ALARM_COOLDOWN_SECONDS, MAX_ALARM_COOLDOWN_SECONDS)

/**
 * Get the repeat-reminder interval in seconds (`0` = off), clamped regardless of what's stored
 * in config (defense in depth against a malformed or imported rule).
 */
fun RuleAction.getAlarmRepeatIntervalSeconds(): Int = normalizeAlarmRepeatIntervalSeconds(
    config[ALARM_REPEAT_INTERVAL_SECONDS_KEY]?.toIntOrNull() ?: DEFAULT_ALARM_REPEAT_INTERVAL_SECONDS,
)

fun RuleAction.getAlarmSilenceAfterSeconds(): Int = normalizeAlarmSilenceAfterSeconds(
    config[ALARM_SILENCE_AFTER_SECONDS_KEY]?.toIntOrNull() ?: DEFAULT_ALARM_SILENCE_AFTER_SECONDS,
)

/**
 * Grouping value object for the extended `CREATE_ALARM` options ([RuleAction.createAlarm]),
 * including the `fullScreenEnabled` flag, that don't fit as flat parameters without
 * exceeding detekt's `LongParameterList` function threshold (6). [snooze] and [background] are
 * further grouped into their own value objects to keep this constructor comfortably under
 * detekt's separate, more permissive constructor threshold.
 */
data class AlarmOptionsConfig(
    val soundEnabled: Boolean = DEFAULT_ALARM_SOUND_ENABLED,
    val vibrationPattern: VibrationPattern = VibrationPattern.BASIC_CALL,
    val fullScreenEnabled: Boolean = DEFAULT_ALARM_FULLSCREEN_ENABLED,
    val snooze: AlarmSnoozeConfig = AlarmSnoozeConfig(),
    val background: AlarmBackgroundConfig = AlarmBackgroundConfig(),
    val cooldownSeconds: Int = DEFAULT_ALARM_COOLDOWN_SECONDS,
    val timing: AlarmPlaybackTiming = AlarmPlaybackTiming(),
)

/** Repeat cadence and the maximum duration of the entire ringing session. */
data class AlarmPlaybackTiming(
    val repeatIntervalSeconds: Int = DEFAULT_ALARM_REPEAT_INTERVAL_SECONDS,
    val silenceAfterSeconds: Int = DEFAULT_ALARM_SILENCE_AFTER_SECONDS,
)

/**
 * Snooze-specific portion of [AlarmOptionsConfig], grouped separately so [AlarmOptionsConfig]'s
 * own constructor parameter count stays comfortably under detekt's threshold.
 */
data class AlarmSnoozeConfig(
    val enabled: Boolean = DEFAULT_ALARM_SNOOZE_ENABLED,
    val durationMinutes: Int = DEFAULT_ALARM_SNOOZE_DURATION_MINUTES,
    val maxCount: Int = DEFAULT_ALARM_SNOOZE_MAX_COUNT,
)

/**
 * Background-specific portion of [AlarmOptionsConfig], grouped separately so
 * [AlarmOptionsConfig]'s own constructor parameter count stays comfortably under detekt's
 * threshold.
 */
data class AlarmBackgroundConfig(
    val type: AlarmBackgroundType = AlarmBackgroundType.NONE,
    val presetId: String? = null,
    val imageUri: String? = null,
    val imageIsDark: Boolean = DEFAULT_ALARM_BACKGROUND_IMAGE_IS_DARK,
)
