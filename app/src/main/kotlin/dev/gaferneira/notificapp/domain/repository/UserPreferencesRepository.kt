package dev.gaferneira.notificapp.domain.repository

import dev.gaferneira.notificapp.domain.model.preferences.AppLanguage
import dev.gaferneira.notificapp.domain.model.preferences.DataSummaryMetric
import dev.gaferneira.notificapp.domain.model.preferences.DataSummarySettings
import dev.gaferneira.notificapp.domain.model.preferences.InboxFilterSettings
import dev.gaferneira.notificapp.domain.model.preferences.MutedWarning
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.domain.model.preferences.RulesFilterSettings
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.domain.model.preferences.UserPreferences
import kotlinx.coroutines.flow.Flow

/**
 * Repository for managing user preferences.
 *
 * This interface defines the contract for accessing and modifying user preferences
 * following the Repository Pattern per ADR 005. All preferences are stored
 * locally (per-device) using DataStore.
 *
 * The repository provides Flow-based observation for reactive UI updates.
 */
interface UserPreferencesRepository {

    /**
     * Observe all user preferences as a Flow.
     */
    fun observeUserPreferences(): Flow<UserPreferences>

    /**
     * Get all user preferences (one-shot).
     */
    suspend fun getUserPreferences(): Result<UserPreferences>

    /**
     * Whether preferences were ever saved. False only on a pristine install (or after data was
     * wiped), which is how onboarding tells a new user from a returning one.
     */
    suspend fun hasStoredPreferences(): Result<Boolean>

    /**
     * Observe inbox filter settings as a Flow.
     */
    fun observeInboxFilters(): Flow<InboxFilterSettings>

    /**
     * Update inbox filter settings.
     */
    suspend fun setInboxFilters(filters: InboxFilterSettings): Result<Unit>

    /**
     * Observe rules filter settings as a Flow.
     */
    fun observeRulesFilters(): Flow<RulesFilterSettings>

    /**
     * Update rules filter settings.
     */
    suspend fun setRulesFilters(filters: RulesFilterSettings): Result<Unit>

    /**
     * Observe theme preference as a Flow.
     */
    fun observeTheme(): Flow<ThemePreference>

    /**
     * Update theme preference.
     */
    suspend fun setTheme(theme: ThemePreference): Result<Unit>

    /**
     * Observe notification retention period as a Flow.
     */
    fun observeRetentionPeriod(): Flow<RetentionPeriod>

    /**
     * Update notification retention period.
     */
    suspend fun setRetentionPeriod(period: RetentionPeriod): Result<Unit>

    /**
     * Observe the global monitoring pause flag as a Flow.
     */
    fun observeMonitoringPaused(): Flow<Boolean>

    /**
     * Update the global monitoring pause flag.
     */
    suspend fun setMonitoringPaused(paused: Boolean): Result<Unit>

    suspend fun setAlarmVolumeButtonsEnabled(enabled: Boolean): Result<Unit>

    /**
     * Observe the app language preference as a Flow.
     */
    fun observeLanguage(): Flow<AppLanguage>

    /**
     * Update the app language preference.
     */
    suspend fun setLanguage(language: AppLanguage): Result<Unit>

    /**
     * Observe the Data Browser summary customization (global metrics, per-rule fields) as a Flow.
     */
    fun observeDataSummarySettings(): Flow<DataSummarySettings>

    /**
     * Toggle one summary [metric] on or off (global). Switching off the last remaining metric is a
     * no-op, never a failure.
     */
    suspend fun toggleDataSummaryMetric(metric: DataSummaryMetric): Result<Unit>

    /**
     * Set the field names summarized for [ruleId] (per rule); replaces any previous selection.
     */
    suspend fun setDataSummaryFields(ruleId: String, fieldNames: Set<String>): Result<Unit>

    /**
     * Observe the muted Insights warnings (expired ones included; callers compare with the clock).
     */
    fun observeMutedWarnings(): Flow<List<MutedWarning>>

    /**
     * Mute [warning], replacing any earlier mute of the same type and rule. Mutes already expired at
     * [nowMillis] are dropped in the same write.
     */
    suspend fun muteWarning(warning: MutedWarning, nowMillis: Long): Result<Unit>

    /**
     * Remove the mute of ([type], [ruleId]); no-op when there is none.
     */
    suspend fun unmuteWarning(type: String, ruleId: String): Result<Unit>

    /**
     * Reset all preferences to default values.
     */
    suspend fun resetToDefaults(): Result<Unit>
}
