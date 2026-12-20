package dev.gaferneira.notificapp.core.notification.action.alarm

import dev.gaferneira.notificapp.domain.model.VibrationPattern

/** Outcome of starting alarm audio, including whether the custom sound needed a fallback. */
enum class AlarmSoundResult {
    PLAYED,
    FELL_BACK_TO_DEFAULT,
    FAILED,
}

/** Audio and vibration controls called on the main thread by [AlarmService]. */
interface AlarmPlayer {
    /**
     * Start playing an alarm sound. [soundUri] is a content URI string, or null to use the device's
     * default alarm sound. Default sounds are tried if the custom sound cannot be prepared.
     * Any sound already playing is stopped first, so at most one alarm is ever audible.
     * With [loop] (default) the sound keeps looping until [stop] is called; otherwise it plays
     * a single pass (used by the repeat reminder).
     *
     * Preparation is non-blocking. [onResult] runs on the main thread with
     * [AlarmSoundResult.FELL_BACK_TO_DEFAULT] if a default plays in place of a custom sound,
     * [AlarmSoundResult.PLAYED] for other successful playback, or [AlarmSoundResult.FAILED]
     * if no sound could be prepared. A pending result is skipped when superseded by [stop] or [play].
     */
    fun play(soundUri: String?, loop: Boolean = true, onResult: (AlarmSoundResult) -> Unit = {})

    /**
     * Start vibrating the device with a repeating alarm [pattern]. The vibration repeats until
     * [stop] is called. With [repeat] false the pattern runs a single cycle (repeat reminder).
     */
    fun vibrate(pattern: VibrationPattern, repeat: Boolean = true)

    /**
     * Waits for preparation, then suspends until the single sound pass started by [play] finishes,
     * or at most [alarmSoundPassLimitMs] of playback. A file can loop on its own despite
     * `loop = false` (the `ANDROID_LOOP` metadata tag is honored on the alarm stream), so after
     * the limit the sound is stopped to keep the repeat reminder's gap silent.
     */
    suspend fun awaitSoundCompletion()

    /**
     * Stop any looping sound and repeating vibration started by [play]/[vibrate] and release the
     * audio focus held while ringing. Safe to call when nothing is playing.
     */
    fun stop()
}

/** Returns the custom sound followed by the default alarm sounds, skipping missing and duplicate URIs. */
internal fun alarmSoundCandidates(
    customUri: String?,
    actualDefaultUri: String?,
    builtInDefaultUri: String?,
): List<String> = listOfNotNull(customUri, actualDefaultUri, builtInDefaultUri).distinct()

/** Extra wait after a sound's reported duration before its pass counts as over. */
internal const val SOUND_PASS_MARGIN_MS = 1_000L

/** Longest single sound pass of a repeat reminder; also used when the duration is unknown. */
internal const val MAX_ALARM_SOUND_PASS_MS = 60_000L

/** How long one sound pass may take: its duration plus a margin, capped at [MAX_ALARM_SOUND_PASS_MS]. */
internal fun alarmSoundPassLimitMs(durationMs: Int): Long = if (durationMs > 0) {
    (durationMs + SOUND_PASS_MARGIN_MS).coerceAtMost(MAX_ALARM_SOUND_PASS_MS)
} else {
    MAX_ALARM_SOUND_PASS_MS
}
