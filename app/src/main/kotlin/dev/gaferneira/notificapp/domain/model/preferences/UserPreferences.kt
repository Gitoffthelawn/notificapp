package dev.gaferneira.notificapp.domain.model.preferences

import kotlinx.serialization.Serializable

/**
 * Aggregated container for all user preferences.
 *
 * This class holds all user preference settings for persistence and
 * provides a complete snapshot of the user's configuration.
 *
 * @property inboxFilterSettings Filter settings for the inbox screen
 * @property rulesFilterSettings Filter settings for the rules screen
 * @property themePreference Theme preference (system, light, dark)
 * @property retentionPeriod How long captured notifications are kept before auto-deletion.
 * Defaults to [RetentionPeriod.NEVER] so existing installs don't silently start deleting data
 * until the user explicitly opts into a retention window.
 * @property monitoringPaused Global kill switch for notification capture. When `true`, freshly
 * posted notifications are neither captured nor processed. Defaults to `false` (monitoring active).
 * @property appLanguage Preferred app language (system, English, Spanish).
 * @property dataSummarySettings Customization of the Data Browser summary card (metrics, per-rule fields)
 * @property mutedWarnings Insights "Needs attention" warnings the user muted (per warning type and rule)
 * @property version Version for migration handling
 */
@Serializable
data class UserPreferences(
    val inboxFilterSettings: InboxFilterSettings = InboxFilterSettings(),
    val rulesFilterSettings: RulesFilterSettings = RulesFilterSettings(),
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val retentionPeriod: RetentionPeriod = RetentionPeriod.NEVER,
    val monitoringPaused: Boolean = false,
    val alarmVolumeButtonsEnabled: Boolean = true,
    val appLanguage: AppLanguage = AppLanguage.SYSTEM,
    val dataSummarySettings: DataSummarySettings = DataSummarySettings(),
    val mutedWarnings: List<MutedWarning> = emptyList(),
    val version: Int = CURRENT_VERSION,
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

/**
 * A muted Insights warning. [type] is a `WarningType` name (kept as text so an unknown value from a
 * newer version never fails decoding of the whole preferences blob); [mutedUntil] is epoch millis, null = muted forever.
 */
@Serializable
data class MutedWarning(
    val type: String,
    val ruleId: String,
    val mutedUntil: Long? = null,
) {
    /** True while the mute applies at [nowMillis]; an expired mute lets the warning reappear. */
    fun isActiveAt(nowMillis: Long): Boolean = mutedUntil == null || mutedUntil > nowMillis
}
