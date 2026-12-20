package dev.gaferneira.notificapp.features.settings.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.di.SettingsDataActions
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.BatteryOptimizationStatusProvider
import dev.gaferneira.notificapp.domain.NotificationListenerStatusProvider
import dev.gaferneira.notificapp.domain.model.preferences.AppLanguage
import dev.gaferneira.notificapp.domain.model.preferences.RetentionPeriod
import dev.gaferneira.notificapp.domain.model.preferences.ThemePreference
import dev.gaferneira.notificapp.domain.repository.SelectedAppRepository
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiEffect
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiEvent
import dev.gaferneira.notificapp.features.settings.contract.SettingsContract.UiState
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * ViewModel for the Settings screen.
 *
 * Manages app settings including monitored apps count and preferences.
 * Continuously observes app changes so the count updates when returning from App Selection.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val listenerStatus: NotificationListenerStatusProvider,
    private val selectedAppRepository: SelectedAppRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val batteryOptimizationStatus: BatteryOptimizationStatusProvider,
    private val dataActions: SettingsDataActions,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    init {
        observeSettings()
        observeRetentionPeriod()
        observeAppLanguage()
        observeTheme()
        observeMonitoringPaused()
        observeAlarmVolumeButtons()
        checkBatteryOptimizationStatus()
        loadStorageStats()
        refreshCrashReport()
    }

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.OnSelectAppsClicked,
            is UiEvent.OnBackupClicked,
            is UiEvent.OnWebhooksClicked,
            is UiEvent.OnDataStorageClicked,
            is UiEvent.OnAboutClicked,
            is UiEvent.OnLicensesClicked,
            is UiEvent.OnOpenBatterySettingsClicked,
            -> sendEffect(event.toEffect())
            is UiEvent.OnMonitoringPausedChanged -> setMonitoringPaused(event.paused)
            is UiEvent.OnAlarmVolumeButtonsChanged -> setAlarmVolumeButtons(event.enabled)
            is UiEvent.OnThemeChanged -> setTheme(event.theme)
            is UiEvent.OnClearAllData -> clearAllData()
            is UiEvent.RetentionPeriodChanged -> setRetentionPeriod(event.period)
            is UiEvent.AppLanguageChanged -> setAppLanguage(event.language)
            is UiEvent.OnShareCrashReportClicked -> shareCrashReport()
            is UiEvent.OnDeleteCrashReportClicked -> deleteCrashReport()
            // Data is already observed, refresh just clears errors
            is UiEvent.OnRefresh, is UiEvent.OnDismissError -> setState { copy(error = null) }
            is UiEvent.OnResume -> {
                checkListenerStatus()
                checkBatteryOptimizationStatus()
                refreshCrashReport()
            }
        }
    }

    /** Maps the events that only navigate (or open a system screen) to their one-off effect. */
    private fun UiEvent.toEffect(): UiEffect = when (this) {
        is UiEvent.OnSelectAppsClicked -> UiEffect.NavigateToAppSelection
        is UiEvent.OnBackupClicked -> UiEffect.NavigateToBackup
        is UiEvent.OnWebhooksClicked -> UiEffect.NavigateToWebhookList
        is UiEvent.OnDataStorageClicked -> UiEffect.NavigateToDataStorage
        is UiEvent.OnAboutClicked -> UiEffect.NavigateToAbout
        is UiEvent.OnLicensesClicked -> UiEffect.NavigateToLicenses
        is UiEvent.OnOpenBatterySettingsClicked -> UiEffect.OpenBatteryOptimizationSettings
        else -> error("Not a navigation event: $this")
    }

    /**
     * Observe the retention period preference continuously, mirroring [observeSettings]'s
     * pattern for [selectedAppRepository].
     */
    private fun observeRetentionPeriod() {
        viewModelScope.launch {
            userPreferencesRepository.observeRetentionPeriod()
                .flowOn(ioDispatcher)
                .catch { e -> Timber.e(e, "Error observing retention period") }
                .collect { period ->
                    setState { copy(retentionPeriod = period) }
                }
        }
    }

    /**
     * Persist the new retention period on the IO dispatcher; state updates via
     * [observeRetentionPeriod]'s ongoing collection once the write succeeds.
     */
    private fun setRetentionPeriod(period: RetentionPeriod) {
        viewModelScope.launch(ioDispatcher) {
            userPreferencesRepository.setRetentionPeriod(period)
                .onSuccess { dataActions.enforceRetention() }
                .onFailure { e -> Timber.e(e, "Failed to set retention period") }
            // Retention shrank the data set; refresh the storage snapshot.
            loadStorageStats()
        }
    }

    private fun observeTheme() {
        viewModelScope.launch {
            userPreferencesRepository.observeTheme()
                .flowOn(ioDispatcher)
                .catch { e -> Timber.e(e, "Error observing theme") }
                .collect { theme -> setState { copy(themePreference = theme) } }
        }
    }

    private fun setTheme(theme: ThemePreference) {
        viewModelScope.launch(ioDispatcher) {
            userPreferencesRepository.setTheme(theme)
                .onFailure { e -> Timber.e(e, "Failed to set theme") }
        }
    }

    private fun observeMonitoringPaused() {
        viewModelScope.launch {
            userPreferencesRepository.observeMonitoringPaused()
                .flowOn(ioDispatcher)
                .catch { e -> Timber.e(e, "Error observing monitoring paused") }
                .collect { paused -> setState { copy(monitoringPaused = paused) } }
        }
    }

    private fun setMonitoringPaused(paused: Boolean) {
        viewModelScope.launch(ioDispatcher) {
            userPreferencesRepository.setMonitoringPaused(paused)
                .onFailure { e -> Timber.e(e, "Failed to set monitoring paused") }
        }
    }

    /** The preferences blob emits on every write, so keep only real changes of this flag. */
    private fun observeAlarmVolumeButtons() {
        viewModelScope.launch {
            userPreferencesRepository.observeUserPreferences()
                .map { it.alarmVolumeButtonsEnabled }
                .distinctUntilChanged()
                .flowOn(ioDispatcher)
                .catch { e -> Timber.e(e, "Error observing alarm volume buttons") }
                .collect { enabled -> setState { copy(alarmVolumeButtonsEnabled = enabled) } }
        }
    }

    private fun setAlarmVolumeButtons(enabled: Boolean) {
        viewModelScope.launch(ioDispatcher) {
            userPreferencesRepository.setAlarmVolumeButtonsEnabled(enabled)
                .onFailure { e -> Timber.e(e, "Failed to set alarm volume buttons") }
        }
    }

    private fun checkBatteryOptimizationStatus() {
        viewModelScope.launch(ioDispatcher) {
            setState { copy(isIgnoringBatteryOptimizations = batteryOptimizationStatus.isIgnoringBatteryOptimizations()) }
        }
    }

    private fun refreshCrashReport() {
        viewModelScope.launch(ioDispatcher) {
            val exists = dataActions.crashReportStore.read() != null
            setState { copy(hasCrashReport = exists) }
        }
    }

    private fun shareCrashReport() {
        viewModelScope.launch(ioDispatcher) {
            val report = dataActions.crashReportStore.read()
            if (report == null) {
                setState { copy(hasCrashReport = false) }
            } else {
                sendEffect(UiEffect.ShareCrashReport(report))
            }
        }
    }

    private fun deleteCrashReport() {
        viewModelScope.launch(ioDispatcher) {
            dataActions.crashReportStore.delete()
            setState { copy(hasCrashReport = false) }
        }
    }

    /** Clears collected data (not rules or monitored apps), then refreshes the storage snapshot. */
    private fun clearAllData() {
        viewModelScope.launch(ioDispatcher) {
            dataActions.clearCollectedData()
                .onSuccess {
                    sendEffect(UiEffect.DataCleared)
                    loadStorageStats()
                }
                .onFailure { e ->
                    Timber.e(e, "Failed to clear collected data")
                    sendEffect(UiEffect.ClearDataFailed)
                }
        }
    }

    /**
     * Observe the app language preference continuously, mirroring [observeRetentionPeriod]'s
     * pattern for [userPreferencesRepository].
     */
    private fun observeAppLanguage() {
        viewModelScope.launch {
            userPreferencesRepository.observeLanguage()
                .flowOn(ioDispatcher)
                .catch { e -> Timber.e(e, "Error observing app language") }
                .collect { language ->
                    setState { copy(appLanguage = language) }
                }
        }
    }

    /**
     * Persist the new app language on the IO dispatcher; state updates via
     * [observeAppLanguage]'s ongoing collection once the write succeeds.
     */
    private fun setAppLanguage(language: AppLanguage) {
        viewModelScope.launch(ioDispatcher) {
            userPreferencesRepository.setLanguage(language)
                .onFailure { e -> Timber.e(e, "Failed to set app language") }
        }
    }

    /**
     * Load the storage usage snapshot once on init - it's a point-in-time read, not observed
     * live (per plan, refresh isn't critical for v1).
     */
    private fun loadStorageStats() {
        viewModelScope.launch(ioDispatcher) {
            dataActions.storageStatsRepository.getStorageStats()
                .onSuccess { stats -> setState { copy(storageStats = stats) } }
                .onFailure { e -> Timber.e(e, "Failed to load storage stats") }
        }
    }

    /**
     * Re-checks the notification listener status on the IO dispatcher,
     * matching the pattern used in [observeSettings].
     */
    private fun checkListenerStatus() {
        viewModelScope.launch(ioDispatcher) {
            try {
                val isListenerActive = listenerStatus.isEnabled()
                setState { copy(isNotificationListenerActive = isListenerActive) }
            } catch (e: SecurityException) {
                Timber.e(e, "Failed to check notification listener status")
            }
        }
    }

    /**
     * Observe settings continuously so UI updates when data changes.
     */
    private fun observeSettings() {
        viewModelScope.launch {
            try {
                // Check notification listener status (one-time check)
                val isListenerActive = listenerStatus.isEnabled()
                setState {
                    copy(
                        isNotificationListenerActive = isListenerActive,
                        isLoading = false,
                    )
                }

                // Observe enabled apps continuously (updates when returning from App Selection)
                selectedAppRepository.observeEnabledApps()
                    .flowOn(ioDispatcher)
                    .catch { e ->
                        Timber.e(e, "Error loading monitored apps")
                        emit(emptyList())
                    }
                    .collect { apps ->
                        setState {
                            copy(
                                monitoredApps = apps,
                                isLoading = false,
                            )
                        }
                        Timber.d("Updated monitored apps count: ${apps.size}")
                    }
            } catch (e: Exception) {
                Timber.e(e, "Failed to observe settings")
                setState {
                    copy(
                        isLoading = false,
                        error = UiText.StringResource(R.string.settings_load_error_title),
                    )
                }
            }
        }
    }
}
