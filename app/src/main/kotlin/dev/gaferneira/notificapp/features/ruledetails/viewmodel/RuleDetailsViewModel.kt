package dev.gaferneira.notificapp.features.ruledetails.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.notification.action.opennotification.AppLaunchTargets
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationCapability
import dev.gaferneira.notificapp.core.notification.action.opennotification.availability
import dev.gaferneira.notificapp.core.rulesharing.PendingRuleExport
import dev.gaferneira.notificapp.core.rulesharing.RuleExport
import dev.gaferneira.notificapp.core.rulesharing.RuleExportAction
import dev.gaferneira.notificapp.core.rulesharing.RuleExporter
import dev.gaferneira.notificapp.core.rulesharing.RuleFileStore
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec.duplicate
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.core.ui.navigation.NavigationHandler
import dev.gaferneira.notificapp.core.ui.navigation.Routes
import dev.gaferneira.notificapp.core.ui.security.OutboundAuthorization
import dev.gaferneira.notificapp.core.ui.security.outboundAuthorizationDenied
import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.getOpenAppName
import dev.gaferneira.notificapp.domain.model.getOpenAppPackage
import dev.gaferneira.notificapp.domain.model.needsOutboundAuthorization
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.domain.repository.SelectedAppRepository
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.NotificationPicker
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.OutboundChangeType
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.PendingOutboundChange
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.PickableNotification
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.UiEffect
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.UiEvent
import dev.gaferneira.notificapp.features.ruledetails.contract.RuleDetailsContract.UiState
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthAction
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthChecker
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthInput
import dev.gaferneira.notificapp.features.ruledetails.domain.RuleHealthIssue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * ViewModel for the Rule Details screen.
 *
 * Observes the rule through [RuleRepository.observeRule] so edits made in the editor are
 * reflected when the user returns, and its match statistics through
 * [RuleExecutionRepository.observeRuleStats]. When the rule disappears (deleted here or from the editor
 * stacked above this screen) the screen pops itself.
 */
@Suppress("LongParameterList") // Hilt constructor: lists its collaborators
@HiltViewModel
class RuleDetailsViewModel @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val ruleExecutionRepository: RuleExecutionRepository,
    private val notificationRepository: NotificationRepository,
    private val selectedAppRepository: SelectedAppRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val ruleExporter: RuleExporter,
    private val ruleFileStore: RuleFileStore,
    private val outboundAuthorization: OutboundAuthorization,
    private val navigationHandler: NavigationHandler,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
    private val openNotificationCapability: OpenNotificationCapability,
    private val appLaunchTargets: AppLaunchTargets,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    private var ruleId: String? = null
    private var observeJob: Job? = null
    private var statsJob: Job? = null
    private var pickerJob: Job? = null
    private var healthJob: Job? = null
    private var healthInputsJob: Job? = null

    /** Health-check inputs that live outside the rule; null until loaded (the dependent check is skipped). */
    private var monitoredPackages: Set<String>? = null
    private var monitoringPaused = false
    private var hasExited = false

    /** Content waiting for the file picker to return a destination (Save to file flow). */
    private var exportAwaitingLocation: RuleExport? = null

    /**
     * Set the ID of the rule to display and start observing it.
     */
    fun setRuleId(id: String) {
        if (ruleId == id) return
        ruleId = id
        hasExited = false
        viewModelScope.launch { outboundAuthorization.clear(id) }
        observeRule(id)
        observeStats(id)
        observeHealthInputs()
    }

    override fun onEvent(event: UiEvent) {
        when (event) {
            UiEvent.OnResume -> refreshHealth()
            UiEvent.OnBackClicked -> exit()
            UiEvent.OnEditClicked -> onEditClicked()
            UiEvent.OnActivityLogClicked -> onActivityLogClicked()
            UiEvent.OnSaveToFileClicked,
            is UiEvent.OnSaveLocationChosen,
            UiEvent.OnShareClicked,
            UiEvent.OnExportConfirmed,
            UiEvent.OnExportCancelled,
            -> onExportEvent(event)
            UiEvent.OnDeleteClicked -> setState { copy(showDeleteConfirmation = true) }
            UiEvent.OnDeleteConfirmed -> onDeleteConfirmed()
            UiEvent.OnDeleteDismissed -> setState { copy(showDeleteConfirmation = false) }
            is UiEvent.DeviceCredentialResult,
            UiEvent.OnToggleActiveClicked,
            is UiEvent.OnDuplicateClicked,
            UiEvent.OnGoLiveClicked,
            UiEvent.OnGoLiveConfirmed,
            UiEvent.OnGoLiveDismissed,
            -> onOutboundChangeEvent(event)
            UiEvent.OnTestAgainstNotificationClicked,
            is UiEvent.OnNotificationChosen,
            UiEvent.OnNotificationPickerDismissed,
            -> onRuleCheckEvent(event)
            is UiEvent.OnHealthIssueClicked -> onHealthIssueClicked(event.issue)
            UiEvent.OnRetryClicked -> ruleId?.let {
                observeRule(it)
                observeStats(it)
            }
        }
    }

    private fun onOutboundChangeEvent(event: UiEvent) {
        when (event) {
            is UiEvent.DeviceCredentialResult -> onDeviceCredentialResult(event.granted)
            UiEvent.OnToggleActiveClicked -> onToggleActiveClicked()
            is UiEvent.OnDuplicateClicked -> onDuplicateClicked(event.nameSuffix)
            UiEvent.OnGoLiveClicked -> setState { copy(showGoLiveConfirmation = true) }
            UiEvent.OnGoLiveConfirmed -> onGoLiveConfirmed()
            UiEvent.OnGoLiveDismissed -> setState { copy(showGoLiveConfirmation = false) }
            else -> Unit
        }
    }

    private fun onExportEvent(event: UiEvent) {
        when (event) {
            UiEvent.OnSaveToFileClicked -> startExport(RuleExportAction.SAVE)
            is UiEvent.OnSaveLocationChosen -> onSaveLocationChosen(event.uri)
            UiEvent.OnShareClicked -> startExport(RuleExportAction.SHARE)
            UiEvent.OnExportConfirmed -> onExportConfirmed()
            UiEvent.OnExportCancelled -> setState { copy(pendingExport = null) }
            else -> Unit
        }
    }

    private fun observeRule(id: String) {
        observeJob?.cancel()
        setState { copy(isLoading = true, error = null) }
        observeJob = viewModelScope.launch {
            ruleRepository.observeRule(id)
                .catch { e ->
                    Timber.e(e, "Failed to observe rule: $id")
                    setState { copy(isLoading = false, error = UiText.StringResource(R.string.rule_details_error_load)) }
                }
                .collect { rule ->
                    if (rule == null) {
                        // Deleted (here or from the editor) or never existed: nothing left to show.
                        exit()
                    } else {
                        setState { copy(rule = rule, isLoading = false, error = null) }
                        refreshHealth()
                    }
                }
        }
    }

    /**
     * Stats are secondary: a failure is logged and the section hidden (`stats = null`), never
     * surfaced as a screen error.
     */
    private fun observeStats(id: String) {
        statsJob?.cancel()
        statsJob = viewModelScope.launch {
            ruleExecutionRepository.observeRuleStats(id)
                .catch { e ->
                    Timber.e(e, "Failed to observe stats for rule: $id")
                    setState { copy(stats = null) }
                }
                .collect { stats ->
                    setState { copy(stats = stats) }
                    refreshHealth()
                }
        }
    }

    /** Monitored apps and the global pause flag feed the health checks; failures just skip those checks. */
    private fun observeHealthInputs() {
        healthInputsJob?.cancel()
        healthInputsJob = viewModelScope.launch {
            launch {
                selectedAppRepository.observeEnabledApps()
                    .catch { e -> Timber.e(e, "Failed to observe monitored apps") }
                    .collect { apps ->
                        monitoredPackages = apps.map { it.packageName }.toSet()
                        refreshHealth()
                    }
            }
            launch {
                userPreferencesRepository.observeMonitoringPaused()
                    .catch { e -> Timber.e(e, "Failed to observe monitoring paused") }
                    .collect { paused ->
                        monitoringPaused = paused
                        refreshHealth()
                    }
            }
        }
    }

    /** Recomputes [UiState.healthIssues]; the idle check only queries stored notifications when it could apply. */
    private fun refreshHealth() {
        val rule = uiState.value.rule ?: return
        val matches30d = uiState.value.stats?.matchesLast30Days
        healthJob?.cancel()
        healthJob = viewModelScope.launch {
            val now = System.currentTimeMillis()
            val hasRecent = RuleHealthChecker.isIdleCandidate(rule, matches30d, now) && hasRecentScopeNotification(rule, now)
            val issues = withContext(ioDispatcher) {
                RuleHealthChecker.check(
                    RuleHealthInput(
                        rule = rule,
                        monitoredPackages = monitoredPackages,
                        monitoringPaused = monitoringPaused,
                        matchesLast30Days = matches30d,
                        hasRecentScopeNotifications = hasRecent,
                        now = now,
                        openNotificationAvailability = openNotificationCapability.availability(),
                        missingOpenApps = missingOpenApps(rule),
                    ),
                )
            }
            setState { copy(healthIssues = issues) }
        }
    }

    private fun missingOpenApps(rule: Rule): List<String> = rule.actions
        .filter { it.isEnabled && it.type == ActionType.OPEN_APP }
        .mapNotNull { action ->
            action.getOpenAppPackage()?.takeUnless(appLaunchTargets::canLaunch)?.let { action.getOpenAppName() }
        }

    private suspend fun hasRecentScopeNotification(rule: Rule, now: Long): Boolean {
        val since = now - TimeUnit.DAYS.toMillis(RuleHealthChecker.IDLE_WINDOW_DAYS)
        return notificationRepository.getNotificationsForBacktest(
            targetPackages = rule.targetApps?.map { it.packageName }?.takeIf { it.isNotEmpty() },
            isIncludeMode = rule.isIncludeMode,
            limit = 1,
        ).getOrNull().orEmpty().any { it.timestamp >= since }
    }

    private fun onHealthIssueClicked(issue: RuleHealthIssue) {
        when (issue.action) {
            RuleHealthAction.OPEN_APP_SELECTION -> viewModelScope.launch { navigationHandler.navigate(Routes.appSelection(isInitialSetup = false)) }
            RuleHealthAction.OPEN_SETTINGS -> viewModelScope.launch { navigationHandler.navigate(Routes.settings()) }
            RuleHealthAction.EDIT_RULE -> onEditClicked()
            RuleHealthAction.TEST_AGAINST_NOTIFICATION -> openNotificationPicker()
        }
    }

    private fun onEditClicked() {
        val id = ruleId ?: return
        viewModelScope.launch {
            navigationHandler.navigate(Routes.ruleEditor(ruleId = id))
        }
    }

    private fun onActivityLogClicked() {
        val rule = uiState.value.rule ?: return
        viewModelScope.launch {
            navigationHandler.navigate(Routes.activityLog(ruleId = rule.id, includeDryRun = rule.isDryRun))
        }
    }

    private fun onRuleCheckEvent(event: UiEvent) {
        when (event) {
            UiEvent.OnTestAgainstNotificationClicked -> openNotificationPicker()
            is UiEvent.OnNotificationChosen -> openRuleTrace(event.notificationId)
            UiEvent.OnNotificationPickerDismissed -> {
                pickerJob?.cancel()
                setState { copy(notificationPicker = null) }
            }
            else -> Unit
        }
    }

    /** Recent stored notifications from the apps the rule's scope includes, newest first. */
    private fun openNotificationPicker() {
        val rule = uiState.value.rule ?: return
        pickerJob?.cancel()
        setState { copy(notificationPicker = NotificationPicker()) }
        pickerJob = viewModelScope.launch {
            notificationRepository.getNotificationsForBacktest(
                targetPackages = rule.targetApps?.map { it.packageName }?.takeIf { it.isNotEmpty() },
                isIncludeMode = rule.isIncludeMode,
                limit = PICKER_NOTIFICATION_LIMIT,
            )
                .onSuccess { notifications ->
                    val items = notifications
                        .sortedByDescending { it.timestamp }
                        .map { PickableNotification(it.id, it.packageName, it.appName, it.title, it.timestamp) }
                    setState { copy(notificationPicker = NotificationPicker(isLoading = false, notifications = items)) }
                }
                .onFailure { e ->
                    Timber.e(e, "Failed to load notifications for the rule check picker")
                    setState { copy(notificationPicker = NotificationPicker(isLoading = false, failed = true)) }
                }
        }
    }

    private fun openRuleTrace(notificationId: String) {
        val id = ruleId ?: return
        setState { copy(notificationPicker = null) }
        viewModelScope.launch { navigationHandler.navigate(Routes.ruleTrace(ruleId = id, notificationId = notificationId)) }
    }

    private fun onToggleActiveClicked() {
        val rule = uiState.value.rule ?: return
        authorizeChange(rule.copy(isActive = !rule.isActive), rule, OutboundChangeType.TOGGLE)
    }

    private fun authorizeChange(rule: Rule, previous: Rule?, type: OutboundChangeType) {
        if (uiState.value.pendingOutboundChange != null) return
        val change = PendingOutboundChange(rule, type)
        val needsAuthorization = rule.needsOutboundAuthorization(previous)
        if (needsAuthorization && outboundAuthorization.credentialStatus.isDeviceSecure()) {
            setState { copy(pendingOutboundChange = change) }
            viewModelScope.launch {
                sendEffect(UiEffect.RequestDeviceCredential(rule.name, outboundAuthorization.destinationLabel(rule)))
            }
        } else {
            applyChange(change, needsAuthorization)
        }
    }

    private fun onDeviceCredentialResult(granted: Boolean) {
        val change = uiState.value.pendingOutboundChange ?: return
        setState { copy(pendingOutboundChange = null) }
        if (granted) applyChange(change, markPending = true) else sendEffect(UiEffect.ShowMessage(outboundAuthorizationDenied))
    }

    private fun applyChange(change: PendingOutboundChange, markPending: Boolean) {
        val (rule, type) = change
        if (type == OutboundChangeType.GO_LIVE) setState { copy(isGoingLive = true) }
        viewModelScope.launch {
            val reviewIds = if (markPending) listOf(rule.id) else emptyList()
            val result = outboundAuthorization.writeWithPendingReviews(reviewIds) {
                when (type) {
                    OutboundChangeType.TOGGLE -> ruleRepository.setRulesActive(listOf(rule.id), rule.isActive)
                    OutboundChangeType.DUPLICATE -> ruleRepository.saveRule(rule)
                    OutboundChangeType.GO_LIVE -> ruleRepository.updateRule(rule)
                }
            }
            if (type == OutboundChangeType.GO_LIVE) setState { copy(isGoingLive = false) }
            result.onSuccess {
                when (type) {
                    OutboundChangeType.TOGGLE -> Unit
                    OutboundChangeType.DUPLICATE -> if (markPending) {
                        // Opening the copy here would immediately clear its pending review.
                        sendEffect(UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_outbound_copy_created, arrayOf(rule.name))))
                    } else {
                        navigationHandler.navigate(Routes.ruleDetails(ruleId = rule.id))
                    }
                    OutboundChangeType.GO_LIVE -> sendEffect(UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_go_live_success)))
                }
            }.onFailure { e ->
                Timber.e(e, "Failed to apply $type to rule: ${rule.id}")
                val message = when (type) {
                    OutboundChangeType.TOGGLE -> R.string.rule_details_error_toggle
                    OutboundChangeType.DUPLICATE -> R.string.rule_details_error_duplicate
                    OutboundChangeType.GO_LIVE -> R.string.rule_details_error_go_live
                }
                sendEffect(UiEffect.ShowMessage(UiText.StringResource(message)))
            }
        }
    }

    /** Builds the file; when it carries webhooks or ntfy topics the user must confirm before anything leaves the app. */
    private fun startExport(action: RuleExportAction) {
        val rule = uiState.value.rule ?: return
        viewModelScope.launch {
            val export = ruleExporter.prepare(listOf(rule), rule.name)
            if (export.needsConfirmation) {
                setState { copy(pendingExport = PendingRuleExport(action, export)) }
            } else {
                deliver(action, export)
            }
        }
    }

    private fun onExportConfirmed() {
        val pending = uiState.value.pendingExport ?: return
        setState { copy(pendingExport = null) }
        viewModelScope.launch { deliver(pending.action, pending.export) }
    }

    private suspend fun deliver(action: RuleExportAction, export: RuleExport) {
        when (action) {
            RuleExportAction.SAVE -> {
                exportAwaitingLocation = export
                sendEffect(UiEffect.LaunchSaveFile(export.fileName))
            }
            RuleExportAction.SHARE -> {
                withContext(ioDispatcher) { ruleFileStore.writeToShareCache(export.fileName, export.json) }
                    .onSuccess { uri -> sendEffect(UiEffect.ShareFile(uri)) }
                    .onFailure { e ->
                        Timber.e(e, "Failed to prepare rule file for sharing")
                        sendEffect(UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_error_export)))
                    }
            }
        }
    }

    private fun onSaveLocationChosen(uri: String?) {
        val export = exportAwaitingLocation
        exportAwaitingLocation = null
        // A null uri means the user cancelled the picker.
        if (uri == null || export == null) return
        viewModelScope.launch {
            withContext(ioDispatcher) { ruleFileStore.writeTo(uri, export.json) }
                .onSuccess { sendEffect(UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_saved_to_file))) }
                .onFailure { e ->
                    Timber.e(e, "Failed to write rule file")
                    sendEffect(UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_error_export)))
                }
        }
    }

    /** Same-device copy with fresh IDs; the copy keeps the original's active/dry-run state and webhook. */
    private fun onDuplicateClicked(nameSuffix: String) {
        val rule = uiState.value.rule ?: return
        val copy = rule.duplicate(name = "${rule.name} $nameSuffix".trim())
        authorizeChange(copy, previous = null, OutboundChangeType.DUPLICATE)
    }

    private fun onDeleteConfirmed() {
        val id = ruleId ?: return
        setState { copy(showDeleteConfirmation = false) }
        viewModelScope.launch {
            ruleRepository.deleteRule(id)
                .onSuccess { exit() }
                .onFailure { e ->
                    Timber.e(e, "Failed to delete rule: $id")
                    sendEffect(UiEffect.ShowMessage(UiText.StringResource(R.string.rule_details_error_delete)))
                }
        }
    }

    /**
     * Turns dry run off and saves the rule through [RuleRepository.updateRule], like the editor
     * does (which also refreshes `updatedAt`). The observed rule then re-emits with
     * `isDryRun = false`, so the banner disappears without any extra state handling here.
     */
    private fun onGoLiveConfirmed() {
        val rule = uiState.value.rule
        setState { copy(showGoLiveConfirmation = false) }
        if (rule == null || !rule.isDryRun || uiState.value.isGoingLive) return
        authorizeChange(rule.copy(isDryRun = false, updatedAt = System.currentTimeMillis()), rule, OutboundChangeType.GO_LIVE)
    }

    /**
     * Pops this screen at most once. Both a successful delete and the observed rule turning null
     * lead here, and popping twice would also pop the screen underneath.
     */
    private fun exit() {
        if (hasExited) return
        hasExited = true
        viewModelScope.launch {
            navigationHandler.goBack()
        }
    }

    private companion object {
        /** How many recent notifications the "Test against a notification" picker offers. */
        const val PICKER_NOTIFICATION_LIMIT = 30
    }
}
