package dev.gaferneira.notificapp.features.alarm.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import timber.log.Timber
import javax.inject.Inject

/**
 * Preferences the full-screen alarm needs. Not MVI: the screen has no events of its own, its
 * Dismiss/Snooze drive [dev.gaferneira.notificapp.core.notification.action.alarm.AlarmService].
 */
@HiltViewModel
class AlarmScreenViewModel @Inject constructor(
    preferences: UserPreferencesRepository,
    @Dispatcher(DispatcherType.IO) ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    /** Whether volume keys dismiss the alarm; `null` until loaded, when keys go to the system. */
    val volumeButtonsEnabled: StateFlow<Boolean?> = preferences.observeUserPreferences()
        .map<_, Boolean?> { it.alarmVolumeButtonsEnabled }
        .distinctUntilChanged()
        .flowOn(ioDispatcher)
        .catch { e -> Timber.e(e, "Error observing alarm volume buttons") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
}
