package dev.gaferneira.notificapp

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.backup.ExternalBackupFileInbox
import dev.gaferneira.notificapp.core.rulesharing.ExternalRuleFileInbox
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.messaging.AppMessenger
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.security.OutboundAuthorization
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.domain.repository.SelectedAppRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * ViewModel for MainActivity, owning the top-level app-flow state (onboarding vs. app selection
 * vs. main app). It is the single owner of the onboarding -> app selection transition: when access
 * is granted the state flips and the Activity swaps the start route; no screen navigates itself.
 *
 * The repository is private - composables never touch it directly (per CLAUDE.md's "NEVER access
 * repositories directly from Composables"); they observe [appFlowState] and call
 * [recheckFlowState] instead.
 */
@Suppress("LongParameterList") // App-level ViewModel: each argument is a distinct injected collaborator
@HiltViewModel
class MainViewModel @Inject constructor(
    private val repository: SelectedAppRepository,
    private val navigationHandler: NavigationHandler,
    private val appMessenger: AppMessenger,
    private val externalRuleFileInbox: ExternalRuleFileInbox,
    private val externalBackupFileInbox: ExternalBackupFileInbox,
    ruleRepository: RuleRepository,
    private val outboundAuthorization: OutboundAuthorization,
) : ViewModel() {

    /**
     * True while the user has no rules: the bottom bar then points an arrow at its create button on
     * every tab. Starts false so the arrow never flashes before the rules are read, and stays false
     * if they can't be read.
     */
    val showCreateHint: StateFlow<Boolean> = ruleRepository.observeAllRules()
        .map { it.isEmpty() }
        .catch { emit(false) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), initialValue = false)

    private val _appFlowState = MutableStateFlow<AppFlowState?>(null) // null = still checking
    val appFlowState: StateFlow<AppFlowState?> = _appFlowState.asStateFlow()

    /**
     * Re-derive [appFlowState]. [isListenerEnabled] is the notification-listener permission
     * state, resolved by the caller (a `Context`-dependent check) so this ViewModel stays
     * context-free.
     */
    fun recheckFlowState(isListenerEnabled: Boolean) {
        viewModelScope.launch {
            _appFlowState.value = determineAppFlowState(isListenerEnabled)
        }
    }

    fun onInitialAppSelectionComplete() {
        _appFlowState.compareAndSet(AppFlowState.APP_SELECTION, AppFlowState.MAIN_APP)
    }

    /** Opens the notification once the initial flow is known, provided setup is complete. */
    fun onNotificationDetailsRequested(notificationId: String) {
        if (notificationId.isBlank()) return

        viewModelScope.launch {
            if (appFlowState.filterNotNull().first() == AppFlowState.MAIN_APP) {
                navigationHandler.navigate(Routes.notificationDetails(notificationId))
            }
        }
    }

    fun onForwardingRulesRequested(ruleId: String?) {
        viewModelScope.launch {
            if (appFlowState.filterNotNull().first() == AppFlowState.MAIN_APP) {
                // Keep the user's previous screen on the stack, including any unsaved rule draft.
                if (ruleId.isNullOrBlank()) {
                    navigationHandler.navigate(Routes.rules())
                } else {
                    outboundAuthorization.clear(ruleId)
                    navigationHandler.navigate(Routes.ruleDetails(ruleId))
                }
            }
        }
    }

    /**
     * A rules file was opened from outside the app (VIEW/SEND intent). Once the app flow resolves: a
     * user who finished setup lands on Rules with the file going through the regular import flow; anyone
     * still onboarding gets a message instead (the uri is dropped, not held, because its read grant only
     * lives as long as the receiving task and the user can simply open the file again).
     */
    fun onExternalRuleFile(uri: String) {
        viewModelScope.launch {
            val flowState = appFlowState.filterNotNull().first()
            if (flowState == AppFlowState.MAIN_APP) {
                navigationHandler.clearAndNavigate(Routes.rules())
                externalRuleFileInbox.offer(uri)
            } else {
                appMessenger.post(UiText.StringResource(R.string.rules_import_finish_setup))
            }
        }
    }

    /**
     * A backup file was opened from outside the app. Same gating as [onExternalRuleFile]: a user who
     * finished setup lands on the Backup screen (with Settings underneath) holding the file as the one
     * to restore; anyone still onboarding gets a message instead.
     */
    fun onExternalBackupFile(uri: String) {
        viewModelScope.launch {
            val flowState = appFlowState.filterNotNull().first()
            if (flowState == AppFlowState.MAIN_APP) {
                navigationHandler.clearAndNavigate(Routes.settings())
                navigationHandler.navigate(Routes.backup())
                externalBackupFileInbox.offer(uri)
            } else {
                appMessenger.post(UiText.StringResource(R.string.rules_import_finish_setup))
            }
        }
    }

    private suspend fun determineAppFlowState(isListenerEnabled: Boolean): AppFlowState {
        // getAllApps() already wraps failures in Result.failure (ADR 006) rather than throwing,
        // so a failed/empty read and "no apps selected" fall to the same default here.
        val hasApps = repository.getAllApps().getOrNull()?.isNotEmpty() == true

        return when {
            // Saved apps mean onboarding was completed once. If access was revoked since, go Home
            // and let its "access off" banner handle it instead of replaying onboarding.
            hasApps -> AppFlowState.MAIN_APP
            // First-time user, access not granted yet.
            !isListenerEnabled -> AppFlowState.ONBOARDING
            // Access granted but nothing saved yet (opt-in selection): setup isn't finished.
            else -> AppFlowState.APP_SELECTION
        }
    }
}

private const val STOP_TIMEOUT_MS = 5_000L
