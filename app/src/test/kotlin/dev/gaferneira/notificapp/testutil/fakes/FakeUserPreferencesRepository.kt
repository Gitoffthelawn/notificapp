package dev.gaferneira.notificapp.testutil.fakes

import dev.gaferneira.notificapp.domain.model.preferences.AppLanguage
import dev.gaferneira.notificapp.domain.model.preferences.DataSummaryMetric
import dev.gaferneira.notificapp.domain.model.preferences.DataSummarySettings
import dev.gaferneira.notificapp.domain.model.preferences.InboxFilterSettings
import dev.gaferneira.notificapp.domain.model.preferences.MutedWarning
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.domain.model.preferences.RulesFilterSettings
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.domain.model.preferences.UserPreferences
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map

/**
 * Deterministic in-memory [UserPreferencesRepository] fake for VM tests, backed by a
 * [MutableStateFlow].
 */
class FakeUserPreferencesRepository(
    initial: UserPreferences = UserPreferences(),
    private var hasStored: Boolean = true,
) : UserPreferencesRepository {

    private val preferences = MutableStateFlow(initial)

    var retentionWrites = 0
        private set

    fun current(): UserPreferences = preferences.value

    fun inboxFilters(): InboxFilterSettings = preferences.value.inboxFilterSettings

    fun rulesFilters(): RulesFilterSettings = preferences.value.rulesFilterSettings

    override fun observeUserPreferences(): Flow<UserPreferences> = preferences.asStateFlow()

    override suspend fun getUserPreferences(): Result<UserPreferences> = Result.success(preferences.value)

    override suspend fun hasStoredPreferences(): Result<Boolean> = Result.success(hasStored)

    override fun observeInboxFilters(): Flow<InboxFilterSettings> = preferences.map { it.inboxFilterSettings }

    override suspend fun setInboxFilters(filters: InboxFilterSettings): Result<Unit> {
        preferences.value = preferences.value.copy(inboxFilterSettings = filters)
        return Result.success(Unit)
    }

    override fun observeRulesFilters(): Flow<RulesFilterSettings> = preferences.map { it.rulesFilterSettings }

    override suspend fun setRulesFilters(filters: RulesFilterSettings): Result<Unit> {
        preferences.value = preferences.value.copy(rulesFilterSettings = filters)
        return Result.success(Unit)
    }

    override fun observeTheme(): Flow<ThemePreference> = preferences.map { it.themePreference }

    override suspend fun setTheme(theme: ThemePreference): Result<Unit> {
        preferences.value = preferences.value.copy(themePreference = theme)
        return Result.success(Unit)
    }

    override fun observeRetentionPeriod(): Flow<RetentionPeriod> = preferences.map { it.retentionPeriod }

    override suspend fun setRetentionPeriod(period: RetentionPeriod): Result<Unit> {
        retentionWrites++
        hasStored = true
        preferences.value = preferences.value.copy(retentionPeriod = period)
        return Result.success(Unit)
    }

    override fun observeMonitoringPaused(): Flow<Boolean> = preferences.map { it.monitoringPaused }

    override suspend fun setMonitoringPaused(paused: Boolean): Result<Unit> {
        preferences.value = preferences.value.copy(monitoringPaused = paused)
        return Result.success(Unit)
    }

    override suspend fun setAlarmVolumeButtonsEnabled(enabled: Boolean): Result<Unit> {
        preferences.value = preferences.value.copy(alarmVolumeButtonsEnabled = enabled)
        return Result.success(Unit)
    }

    override fun observeLanguage(): Flow<AppLanguage> = preferences.map { it.appLanguage }

    override suspend fun setLanguage(language: AppLanguage): Result<Unit> {
        preferences.value = preferences.value.copy(appLanguage = language)
        return Result.success(Unit)
    }

    /** When set, every summary-settings write fails with it (and changes nothing). */
    var summaryWriteFailure: Throwable? = null

    override fun observeDataSummarySettings(): Flow<DataSummarySettings> = preferences.map { it.dataSummarySettings }

    override suspend fun toggleDataSummaryMetric(metric: DataSummaryMetric): Result<Unit> {
        summaryWriteFailure?.let { return Result.failure(it) }
        val settings = preferences.value.dataSummarySettings
        preferences.value = preferences.value.copy(dataSummarySettings = settings.withMetricToggled(metric))
        return Result.success(Unit)
    }

    override suspend fun setDataSummaryFields(ruleId: String, fieldNames: Set<String>): Result<Unit> {
        summaryWriteFailure?.let { return Result.failure(it) }
        val settings = preferences.value.dataSummarySettings
        preferences.value = preferences.value.copy(
            dataSummarySettings = settings.copy(fieldsByRule = settings.fieldsByRule + (ruleId to fieldNames)),
        )
        return Result.success(Unit)
    }

    override fun observeMutedWarnings(): Flow<List<MutedWarning>> = preferences.map { it.mutedWarnings }

    override suspend fun muteWarning(warning: MutedWarning, nowMillis: Long): Result<Unit> {
        summaryWriteFailure?.let { return Result.failure(it) }
        val kept = preferences.value.mutedWarnings.filter {
            it.isActiveAt(nowMillis) && !(it.type == warning.type && it.ruleId == warning.ruleId)
        }
        preferences.value = preferences.value.copy(mutedWarnings = kept + warning)
        return Result.success(Unit)
    }

    override suspend fun unmuteWarning(type: String, ruleId: String): Result<Unit> {
        summaryWriteFailure?.let { return Result.failure(it) }
        preferences.value = preferences.value.copy(
            mutedWarnings = preferences.value.mutedWarnings.filterNot { it.type == type && it.ruleId == ruleId },
        )
        return Result.success(Unit)
    }

    override suspend fun resetToDefaults(): Result<Unit> {
        preferences.value = UserPreferences()
        return Result.success(Unit)
    }
}
