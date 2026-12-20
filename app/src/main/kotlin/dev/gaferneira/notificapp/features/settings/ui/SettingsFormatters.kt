package dev.gaferneira.notificapp.features.settings.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.preferences.AppLanguage
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import java.util.Locale
import kotlin.math.ln
import kotlin.math.pow

@Composable
internal fun AppLanguage.label(): String = stringResource(
    when (this) {
        AppLanguage.SYSTEM -> R.string.settings_language_system
        AppLanguage.EN -> R.string.settings_language_english
        AppLanguage.ES -> R.string.settings_language_spanish
    },
)

@Composable
internal fun ThemePreference.label(): String = stringResource(
    when (this) {
        ThemePreference.SYSTEM -> R.string.settings_theme_system
        ThemePreference.LIGHT -> R.string.settings_theme_light
        ThemePreference.DARK -> R.string.settings_theme_dark
    },
)

@Composable
internal fun RetentionPeriod.label(): String = stringResource(
    when (this) {
        RetentionPeriod.DAYS_30 -> R.string.settings_retention_30_days
        RetentionPeriod.DAYS_90 -> R.string.settings_retention_90_days
        RetentionPeriod.DAYS_365 -> R.string.settings_retention_1_year
        RetentionPeriod.NEVER -> R.string.settings_retention_forever
    },
)

internal fun ThemePreference.icon(): ImageVector = when (this) {
    ThemePreference.SYSTEM -> Icons.Default.BrightnessAuto
    ThemePreference.LIGHT -> Icons.Default.LightMode
    ThemePreference.DARK -> Icons.Default.DarkMode
}

internal fun AppLanguage.icon(): ImageVector = Icons.Default.Language

internal fun RetentionPeriod.icon(): ImageVector = Icons.Default.Schedule

/** Formats a byte count as "2.4 MB" (or "2,4 MB" in Spanish) using the decimal separator of [locale]. */
internal fun Long.toHumanReadableSize(locale: Locale): String {
    if (this <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    val digitGroups = (ln(this.toDouble()) / ln(BYTES_UNIT)).toInt().coerceIn(0, units.size - 1)
    val size = this / BYTES_UNIT.pow(digitGroups)
    return if (digitGroups == 0) {
        "$this ${units[0]}"
    } else {
        String.format(locale, "%.1f %s", size, units[digitGroups])
    }
}

private const val BYTES_UNIT = 1024.0
