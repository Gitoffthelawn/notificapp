package dev.gaferneira.notificapp.util

import androidx.annotation.StringRes
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText

/**
 * Formats minutes into a human-readable duration.
 * Shows hours when applicable (e.g., "1 h 30 min", "45 min", "2 h").
 *
 * @param minutes Duration in minutes
 * @return Localizable text; resolve it in the UI with `asString()`
 */
internal fun formatDurationMinutes(minutes: Int): UiText = if (minutes >= 60) {
    val hours = minutes / 60
    val mins = minutes % 60
    if (mins == 0) {
        duration(R.string.duration_hours, hours)
    } else {
        duration(R.string.duration_hours_minutes, hours, mins)
    }
} else {
    duration(R.string.duration_minutes, minutes)
}

/**
 * Formats seconds into a human-readable duration, for cooldown windows measured in
 * seconds rather than minutes (e.g., "30 s", "1 min", "1 min 30 s", "1 h").
 *
 * @param seconds Duration in seconds
 * @return Localizable text; resolve it in the UI with `asString()`
 */
internal fun formatDurationSeconds(seconds: Int): UiText = when {
    seconds < SECONDS_PER_MINUTE -> duration(R.string.duration_seconds, seconds)
    seconds < SECONDS_PER_HOUR -> {
        val mins = seconds / SECONDS_PER_MINUTE
        val secs = seconds % SECONDS_PER_MINUTE
        if (secs == 0) {
            duration(R.string.duration_minutes, mins)
        } else {
            duration(R.string.duration_minutes_seconds, mins, secs)
        }
    }
    else -> {
        val hours = seconds / SECONDS_PER_HOUR
        val mins = (seconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
        if (mins == 0) {
            duration(R.string.duration_hours, hours)
        } else {
            duration(R.string.duration_hours_minutes, hours, mins)
        }
    }
}

private fun duration(@StringRes id: Int, vararg args: Any): UiText = UiText.StringResource(id, arrayOf(*args))

private const val SECONDS_PER_MINUTE = 60
private const val SECONDS_PER_HOUR = 3600
