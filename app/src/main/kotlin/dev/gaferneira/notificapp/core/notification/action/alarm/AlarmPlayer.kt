package dev.gaferneira.notificapp.core.notification.action.alarm

import dev.gaferneira.notificapp.domain.model.VibrationPattern

/**
 * Narrow interface over the Android audio/vibration APIs that [AlarmActionExecutor] needs,
 * kept separate so the executor can be unit tested without touching real system services.
 */
interface AlarmPlayer {
    /**
     * Start playing an alarm sound in a loop. [soundUri] is a content URI string, or null to use
     * the device's default alarm sound. Any sound already playing is stopped first, so at most one
     * alarm is ever audible. With [loop] (default) the sound keeps looping until [stop] is called;
     * otherwise it plays a single pass (used by the repeat reminder).
     */
    fun play(soundUri: String?, loop: Boolean = true)

    /**
     * Start vibrating the device with a repeating alarm [pattern]. The vibration repeats until
     * [stop] is called. With [repeat] false the pattern runs a single cycle (repeat reminder).
     */
    fun vibrate(pattern: VibrationPattern, repeat: Boolean = true)

    /**
     * Suspends until the single sound pass started by [play] finishes, or at most
     * [alarmSoundPassLimitMs] of it. A file can loop on its own despite `loop = false` (the
     * `ANDROID_LOOP` metadata tag is honored on the alarm stream), so after the limit the sound is
     * stopped: the repeat reminder's silent gap stays silent. Returns at once when nothing plays.
     */
    suspend fun awaitSoundCompletion()

    /**
     * Stop any looping sound and repeating vibration started by [play]/[vibrate] and release the
     * audio focus held while ringing. Safe to call when nothing is playing.
     */
    fun stop()
}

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
