package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.notification.action.opennotification.AppLaunchTargets
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationAvailability
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.core.notification.action.opennotification.availability
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getLockedBehavior
import dev.gaferneira.notificapp.domain.model.getOpenAppName
import dev.gaferneira.notificapp.domain.model.getOpenAppPackage
import dev.gaferneira.notificapp.domain.repository.InstalledAppsRepository
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.OpenAppContract.UiState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/** Edits the app to open and the lock behavior, and reads what this phone can do (rule-action-authoring spec). */
@HiltViewModel
class OpenAppViewModel @Inject constructor(
    private val capability: OpenNotificationCapability,
    private val launchTargets: AppLaunchTargets,
    private val installedApps: InstalledAppsRepository,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    private var lastInitialization: UiEvent.Initialize? = null
    private var appsJob: Job? = null

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event)
            UiEvent.OpenAppPicker -> setState { copy(pickerOpen = true) }
            UiEvent.CloseAppPicker -> setState { copy(pickerOpen = false) }
            is UiEvent.PickApp -> pickApp(event.app)
            is UiEvent.SelectLockedBehavior -> setState { copy(lockedBehavior = event.behavior) }
            UiEvent.Refresh -> refresh()
            UiEvent.OpenAutomaticPermissionSettings -> sendEffect(UiEffect.OpenAutomaticSettings)
            UiEvent.EnableNotifications -> sendEffect(UiEffect.RequestNotificationPermission)
            UiEvent.NotificationPermissionReturned -> afterNotificationPermission()
            UiEvent.Confirm -> confirm()
            UiEvent.Dismiss -> close()
        }
    }

    private fun initialize(event: UiEvent.Initialize) {
        if (lastInitialization == event) return
        lastInitialization = event
        val app = event.initial?.getOpenAppPackage()?.let { AppInfo(it, event.initial.getOpenAppName() ?: it) }
        setState { UiState(app = app, lockedBehavior = event.initial?.getLockedBehavior() ?: LockedBehavior.ASK) }
        refresh()
    }

    /** Re-reads what may have changed while the user was away: permissions and installed apps. */
    private fun refresh() {
        if (lastInitialization == null) return
        val availability = capability.availability()
        val isAppMissing = uiState.value.app?.let { !launchTargets.canLaunch(it.packageName) } ?: false
        setState { copy(availability = availability, isAppMissing = isAppMissing) }
        loadApps()
    }

    private fun loadApps() {
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            // The sheet stays usable with what it already shows if the lookup fails.
            val apps = runCatching { installedApps.getInstalledApps().toImmutableList() }
                .onFailure { if (it is CancellationException) throw it }
                .onFailure { Timber.w(it, "Could not load installed apps for the Open an app sheet") }
                .getOrNull()
            setState { copy(availableApps = apps ?: availableApps, appsLoading = false) }
        }
    }

    private fun pickApp(app: AppInfo) {
        val isAppMissing = !launchTargets.canLaunch(app.packageName)
        setState { copy(app = app, isAppMissing = isAppMissing, pickerOpen = false) }
    }

    private fun afterNotificationPermission() {
        refresh()
        if (uiState.value.availability == OpenNotificationAvailability.BLOCKED) {
            sendEffect(UiEffect.OpenNotificationSettings)
        }
    }

    private fun confirm() {
        val initialization = lastInitialization ?: return
        val app = uiState.value.app ?: return
        val initial = initialization.initial
        sendEffect(
            UiEffect.Save(
                RuleAction.createOpenApp(
                    id = initial?.id ?: UUID.randomUUID().toString(),
                    app = app,
                    lockedBehavior = uiState.value.lockedBehavior,
                    isEnabled = initial?.isEnabled ?: true,
                ),
            ),
        )
        close()
    }

    private fun close() {
        lastInitialization = null
        appsJob?.cancel()
    }
}
