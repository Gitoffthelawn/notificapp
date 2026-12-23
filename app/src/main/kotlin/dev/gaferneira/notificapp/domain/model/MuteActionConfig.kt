package dev.gaferneira.notificapp.domain.model

/** Configuration key for the mute mode. Absent or unrecognized means [MuteMode.EVERY_MATCH]. */
const val MUTE_MODE_KEY = "mute_mode"

/** Configuration key for the [MuteMode.ONLY_REPEATS] window, in minutes. */
const val MUTE_WINDOW_MINUTES_KEY = "mute_window_minutes"

/** Default [MuteMode.ONLY_REPEATS] window, in minutes. */
const val DEFAULT_MUTE_WINDOW_MINUTES = 10

/** The window is clamped to this range, so a malformed import can't produce a zero or negative one. */
const val MIN_MUTE_WINDOW_MINUTES = 1
const val MAX_MUTE_WINDOW_MINUTES = 1440

/** Which matches a [ActionType.MUTE_NOTIFICATION] action silences. */
enum class MuteMode {
    /** Every matching notification. */
    EVERY_MATCH,

    /** The first one of a conversation alerts; more from it within the window are silenced. */
    ONLY_REPEATS,
}

fun RuleAction.getMuteMode(): MuteMode = config[MUTE_MODE_KEY]
    ?.let { raw -> MuteMode.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } }
    ?: MuteMode.EVERY_MATCH

/** The [MuteMode.ONLY_REPEATS] window in minutes, clamped whatever is stored. */
fun RuleAction.getMuteWindowMinutes(): Int = (config[MUTE_WINDOW_MINUTES_KEY]?.toIntOrNull() ?: DEFAULT_MUTE_WINDOW_MINUTES)
    .coerceIn(MIN_MUTE_WINDOW_MINUTES, MAX_MUTE_WINDOW_MINUTES)

/** The window of an "only repeats" mute, or null for any other action or mode. */
fun RuleAction.muteRepeatsWindowMinutesOrNull(): Int? = getMuteWindowMinutes()
    .takeIf { type == ActionType.MUTE_NOTIFICATION && getMuteMode() == MuteMode.ONLY_REPEATS }
