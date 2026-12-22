package dev.gaferneira.notificapp.features.rules.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.common.Failure
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.notification.outbound.ForwardingNotificationStatus
import dev.gaferneira.notificapp.core.rulesharing.ExternalRuleFileInbox
import dev.gaferneira.notificapp.core.rulesharing.PendingRuleExport
import dev.gaferneira.notificapp.core.rulesharing.ResolvedRuleImport
import dev.gaferneira.notificapp.core.rulesharing.RuleExport
import dev.gaferneira.notificapp.core.rulesharing.RuleExportAction
import dev.gaferneira.notificapp.core.rulesharing.RuleExporter
import dev.gaferneira.notificapp.core.rulesharing.RuleFileStore
import dev.gaferneira.notificapp.core.rulesharing.RuleImportFailure
import dev.gaferneira.notificapp.core.rulesharing.RuleImportResolver
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec.withFreshIdentityForImport
import dev.gaferneira.notificapp.core.ui.Resource
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.core.ui.security.OutboundAuthorization
import dev.gaferneira.notificapp.core.ui.security.outboundAuthorizationDenied
import dev.gaferneira.notificapp.domain.model.Rule
import dev.gaferneira.notificapp.domain.model.isArmedOutbound
import dev.gaferneira.notificapp.domain.model.needsOutboundAuthorization
import dev.gaferneira.notificapp.domain.repository.InsightsRepository
import dev.gaferneira.notificapp.domain.repository.OutboundReviewRepository
import dev.gaferneira.notificapp.domain.repository.RuleExecutionRepository
import dev.gaferneira.notificapp.domain.repository.RuleRepository
import dev.gaferneira.notificapp.domain.repository.UserPreferencesRepository
import dev.gaferneira.notificapp.features.rules.contract.ForwardingCard
import dev.gaferneira.notificapp.features.rules.contract.PendingActivation
import dev.gaferneira.notificapp.features.rules.contract.PendingRuleImport
import dev.gaferneira.notificapp.features.rules.contract.RuleFilter
import dev.gaferneira.notificapp.features.rules.contract.RulesEffect
import dev.gaferneira.notificapp.features.rules.contract.RulesEvent
import dev.gaferneira.notificapp.features.rules.contract.RulesUiState
import dev.gaferneira.notificapp.features.rules.contract.filterAndSort
import dev.gaferneira.notificapp.features.rules.contract.quickFiltersFor
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableMap
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.time.Clock
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * ViewModel for the Rules Screen.
 *
 * Implements MVI pattern per ADR 001:
 * - StateFlow for UI state using Resource pattern
 * - Channel for effects
 * - Centralized event handling via onEvent()
 * - The applied filter and sort are persisted in [UserPreferencesRepository] (restored on start,
 *   saved whenever they change); the search query is not.
 */
@Suppress("LongParameterList") // Hilt-injected: two repositories, import/export collaborators, file store, external-file inbox, dispatcher
@HiltViewModel
class RulesViewModel @Inject constructor(
    private val ruleRepository: RuleRepository,
    private val ruleExecutionRepository: RuleExecutionRepository,
    private val insightsRepository: InsightsRepository,
    private val userPreferencesRepository: UserPreferencesRepository,
    private val ruleImportResolver: RuleImportResolver,
    private val ruleExporter: RuleExporter,
    private val ruleFileStore: RuleFileStore,
    private val outboundAuthorization: OutboundAuthorization,
    private val outboundReview: OutboundReviewRepository,
    private val forwardingNotificationStatus: ForwardingNotificationStatus,
    externalRuleFileInbox: ExternalRuleFileInbox,
    @Dispatcher(DispatcherType.IO) private val ioDispatcher: CoroutineDispatcher,
) : MviViewModel<RulesUiState, RulesEvent, RulesEffect>(RulesUiState()) {

    /** Documents opened from outside the app; the screen forwards each as [RulesEvent.OnRuleFileChosen] while it is shown. */
    val externalRuleFileUris: Flow<String> = externalRuleFileInbox.uris

    private val allRules = MutableStateFlow<ImmutableList<Rule>>(persistentListOf())
    private val searchQuery = MutableStateFlow("")
    private val filter = MutableStateFlow(RuleFilter())
    private var observeRulesJob: Job? = null
    private var observeActivityJob: Job? = null
    private var observeQuietRulesJob: Job? = null

    /** Time source for the 7-day activity window; replaceable in tests (kept out of the Hilt constructor). */
    internal var clock: Clock = Clock.systemDefaultZone()

    /** Content waiting for the file picker to return a destination (Save to file flow). */
    private var exportAwaitingLocation: RuleExport? = null

    private val forwardingStatus = MutableStateFlow(ForwardingNotificationStatus.Availability.ENABLED)

    init {
        restoreSavedFilter()
        loadRules()
        loadActivity()
        loadQuietRules()
        observeForwardingCard()

        // Combine all state flows to produce filtered rules
        viewModelScope.launch {
            combine(allRules, searchQuery, filter) { _, _, _ -> }
                .collectLatest {
                    // Until the first load answers, an empty list means "not known yet": loadRules publishes it.
                    // A failed load stays visible until the user retries.
                    if (uiState.value.rules is Resource.Success) publishRules()
                }
        }
    }

    private fun observeForwardingCard() {
        forwardingStatus.value = forwardingNotificationStatus.availability()
        viewModelScope.launch {
            combine(allRules, forwardingStatus, outboundReview.observeExplainerShown()) { rules, status, shown ->
                when {
                    rules.none { it.isArmedOutbound } -> null
                    status != ForwardingNotificationStatus.Availability.ENABLED -> ForwardingCard.BLOCKED
                    !shown -> ForwardingCard.EXPLAINER
                    else -> null
                }
            }.catch { Timber.w(it, "Could not observe forwarding card") }
                .collect { card -> setState { copy(forwardingCard = card) } }
        }
    }

    private fun onForwardingCardEvent(event: RulesEvent) {
        when (event) {
            RulesEvent.OnResume -> forwardingStatus.value = forwardingNotificationStatus.availability()
            RulesEvent.OnForwardingSettingsClicked -> sendEffect(
                RulesEffect.OpenForwardingSettings(forwardingStatus.value == ForwardingNotificationStatus.Availability.APP_BLOCKED),
            )
            RulesEvent.OnForwardingExplainerDismissed -> viewModelScope.launch {
                outboundReview.markExplainerShown().onFailure { Timber.w(it, "Could not dismiss forwarding explainer") }
            }
            else -> Unit
        }
    }

    private fun publishRules() {
        val rules = allRules.value
        val query = searchQuery.value
        val currentFilter = filter.value
        val filteredRules = currentFilter.filterAndSort(rules, query).toImmutableList()
        setState {
            copy(
                rules = Resource.Success(filteredRules),
                allRules = rules,
                quickFilters = quickFiltersFor(rules),
                searchQuery = query,
                filter = currentFilter,
            )
        }
    }

    override fun onEvent(event: RulesEvent) {
        when (event) {
            RulesEvent.OnResume,
            RulesEvent.OnForwardingSettingsClicked,
            RulesEvent.OnForwardingExplainerDismissed,
            -> onForwardingCardEvent(event)
            is RulesEvent.LoadRules -> {
                loadRules()
                loadActivity()
                loadQuietRules()
            }
            is RulesEvent.Refresh -> refreshRules()
            is RulesEvent.OnRuleClick -> onRuleClick(event.ruleId)
            is RulesEvent.OnRuleLongClick,
            RulesEvent.OnSelectionCleared,
            RulesEvent.OnSaveSelectedClicked,
            RulesEvent.OnShareSelectedClicked,
            is RulesEvent.OnSaveLocationChosen,
            RulesEvent.OnExportConfirmed,
            RulesEvent.OnExportCancelled,
            -> onSelectionExportEvent(event)
            RulesEvent.OnSelectAllClicked,
            RulesEvent.OnDeleteSelectedClicked,
            RulesEvent.OnDeleteSelectedConfirmed,
            RulesEvent.OnDeleteSelectedCancelled,
            is RulesEvent.DeviceCredentialResult,
            RulesEvent.OnEnableSelectedClicked,
            RulesEvent.OnDisableSelectedClicked,
            -> onBulkSelectionEvent(event)
            is RulesEvent.OnImportRuleToggled,
            is RulesEvent.OnImportSelectAllChanged,
            RulesEvent.OnImportConfirmed,
            RulesEvent.OnImportCancelled,
            RulesEvent.OnDismissImportError,
            -> onImportEvent(event)
            is RulesEvent.OnRuleToggleActive -> onRuleToggleActive(event.ruleId)
            is RulesEvent.OnAddRuleClick -> onAddRuleClick()
            is RulesEvent.OnSearchQueryChange -> onSearchQueryChange(event.query)
            is RulesEvent.OnFilterChange,
            is RulesEvent.OnQuickStatusSelected,
            is RulesEvent.OnQuickCategoryToggled,
            RulesEvent.OnClearAppFilter,
            is RulesEvent.OnRemoveFilter,
            RulesEvent.OnClearFilters,
            -> onFilterEvent(event)
            is RulesEvent.OnRuleTextReceived -> onRuleTextReceived(event.text)
            is RulesEvent.OnRuleFileChosen -> onRuleFileChosen(event.uri)
        }
    }

    private fun onFilterEvent(event: RulesEvent) {
        when (event) {
            is RulesEvent.OnFilterChange -> onFilterChange(event.filter)
            is RulesEvent.OnQuickStatusSelected -> onFilterChange(filter.value.copy(status = event.status))
            is RulesEvent.OnQuickCategoryToggled -> onFilterChange(filter.value.withCategoryToggled(event.name))
            RulesEvent.OnClearAppFilter -> onFilterChange(filter.value.copy(selectedApps = emptySet(), includeGlobalRules = false))
            is RulesEvent.OnRemoveFilter -> onFilterChange(filter.value.without(event.chip))
            RulesEvent.OnClearFilters -> onClearFilters()
            else -> Unit
        }
    }

    private fun onSelectionExportEvent(event: RulesEvent) {
        when (event) {
            is RulesEvent.OnRuleLongClick -> toggleSelection(event.ruleId)
            RulesEvent.OnSelectionCleared -> clearSelection()
            RulesEvent.OnSaveSelectedClicked -> startExport(RuleExportAction.SAVE)
            RulesEvent.OnShareSelectedClicked -> startExport(RuleExportAction.SHARE)
            is RulesEvent.OnSaveLocationChosen -> onSaveLocationChosen(event.uri)
            RulesEvent.OnExportConfirmed -> onExportConfirmed()
            RulesEvent.OnExportCancelled -> setState { copy(pendingExport = null) }
            else -> Unit
        }
    }

    private fun onBulkSelectionEvent(event: RulesEvent) {
        when (event) {
            is RulesEvent.DeviceCredentialResult -> onDeviceCredentialResult(event.granted)
            RulesEvent.OnSelectAllClicked -> selectAllVisible()
            RulesEvent.OnDeleteSelectedClicked -> if (uiState.value.selectedRuleIds.isNotEmpty()) setState { copy(showDeleteConfirmation = true) }
            RulesEvent.OnDeleteSelectedCancelled -> setState { copy(showDeleteConfirmation = false) }
            RulesEvent.OnDeleteSelectedConfirmed -> deleteSelected()
            RulesEvent.OnEnableSelectedClicked -> setSelectedActive(true)
            RulesEvent.OnDisableSelectedClicked -> setSelectedActive(false)
            else -> Unit
        }
    }

    private fun onImportEvent(event: RulesEvent) {
        when (event) {
            is RulesEvent.OnImportRuleToggled -> onImportRuleToggled(event.ruleId)
            is RulesEvent.OnImportSelectAllChanged -> onImportSelectAllChanged(event.selectAll)
            RulesEvent.OnImportConfirmed -> onImportConfirmed()
            RulesEvent.OnImportCancelled -> setState { copy(pendingImport = null, importSkippedActions = emptyList(), importSkippedFields = emptyList(), importNeedsSetupActions = emptyList()) }
            RulesEvent.OnDismissImportError -> setState { copy(importError = null) }
            else -> Unit
        }
    }

    private fun loadRules() {
        setState {
            copy(
                rules = Resource.Loading(),
            )
        }

        observeRulesJob?.cancel()
        observeRulesJob = viewModelScope.launch {
            ruleRepository.observeAllRules()
                .catch { e ->
                    Timber.e(e, "Failed to load rules")
                    setState { copy(rules = Resource.Error(Failure.UnknownException(e))) }
                }
                .collectLatest { rules ->
                    allRules.value = rules.toImmutableList()
                    // After a failed load + retry the list may be unchanged, so the combine in
                    // init does not re-emit; leave the Loading/Error state explicitly.
                    if (uiState.value.rules !is Resource.Success) publishRules()
                }
        }
    }

    /**
     * Observes per-rule activity (matches in the last 7 days + last match). It is decoration for the
     * rows, so a failure is logged and leaves the activity empty without touching the rules list.
     */
    /** Only a hint next to the name, so a failure just leaves the rules unflagged. */
    private fun loadQuietRules() {
        observeQuietRulesJob?.cancel()
        observeQuietRulesJob = viewModelScope.launch {
            insightsRepository.observeQuietRuleIds().collect { result ->
                setState { copy(quietRuleIds = result.getOrDefault(emptySet()).toImmutableSet()) }
            }
        }
    }

    private fun loadActivity() {
        observeActivityJob?.cancel()
        observeActivityJob = viewModelScope.launch {
            val since = clock.millis() - TimeUnit.DAYS.toMillis(ACTIVITY_WINDOW_DAYS)
            ruleExecutionRepository.observeRuleActivity(since)
                .catch { e ->
                    Timber.e(e, "Failed to load rule activity")
                    setState { copy(activity = persistentMapOf()) }
                }
                .collectLatest { activity -> setState { copy(activity = activity.toImmutableMap()) } }
        }
    }

    private fun refreshRules() {
        viewModelScope.launch {
            ruleRepository.getAllRules()
                .onSuccess { rules ->
                    allRules.value = rules.toImmutableList()
                }
                .onFailure { e ->
                    Timber.e(e, "Failed to refresh rules")
                    sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_refresh)))
                }
        }
    }

    private fun onSearchQueryChange(query: String) {
        searchQuery.value = query
    }

    private fun onFilterChange(newFilter: RuleFilter) {
        filter.value = newFilter
        saveFilter(newFilter)
    }

    /** Clears search and every filter dimension; the sort order is not a filter and is kept. */
    private fun onClearFilters() {
        searchQuery.value = ""
        onFilterChange(filter.value.withoutFilters())
    }

    private fun restoreSavedFilter() {
        viewModelScope.launch {
            runCatching { userPreferencesRepository.observeRulesFilters().first() }
                .onSuccess { saved ->
                    // A filter the user changed before the restore finished wins over the saved one.
                    if (filter.value == RuleFilter()) filter.value = saved.toRuleFilter()
                }
                .onFailure { e -> Timber.e(e, "Failed to restore rules filter") }
        }
    }

    private fun saveFilter(newFilter: RuleFilter) {
        viewModelScope.launch {
            userPreferencesRepository.setRulesFilters(newFilter.toSettings())
                .onFailure { e -> Timber.e(e, "Failed to save rules filter") }
        }
    }

    private fun onRuleClick(ruleId: String) {
        // While selecting, a tap toggles the row instead of opening it.
        if (uiState.value.isSelecting) {
            toggleSelection(ruleId)
        } else {
            sendEffect(RulesEffect.NavigateToRuleDetails(ruleId))
        }
    }

    /** Toggles [ruleId] in the selection, starting multi-select if needed; emptying it ends the mode. */
    private fun toggleSelection(ruleId: String) {
        setState {
            val selected = if (ruleId in selectedRuleIds) selectedRuleIds - ruleId else selectedRuleIds + ruleId
            copy(isSelecting = selected.isNotEmpty(), selectedRuleIds = selected)
        }
    }

    private fun clearSelection() {
        setState { copy(isSelecting = false, selectedRuleIds = emptySet(), showDeleteConfirmation = false) }
    }

    /** Selects every rule in the current (filtered) list; starts multi-select if needed. */
    private fun selectAllVisible() {
        val visible = (uiState.value.rules as? Resource.Success)?.data.orEmpty().map { it.id }.toSet()
        if (visible.isEmpty()) return
        setState { copy(isSelecting = true, selectedRuleIds = visible) }
    }

    /** Ids still present among the selection (a selected rule may have been deleted elsewhere meanwhile). */
    private fun selectedExistingIds(): List<String> = uiState.value.let { state ->
        state.allRules.map { it.id }.filter { it in state.selectedRuleIds }
    }

    private fun deleteSelected() {
        val ids = selectedExistingIds()
        setState { copy(showDeleteConfirmation = false) }
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ruleRepository.deleteRules(ids)
                .onSuccess {
                    clearSelection()
                    sendEffect(RulesEffect.ShowSuccess(UiText.PluralResource(R.plurals.rules_bulk_deleted, ids.size, arrayOf(ids.size))))
                }
                .onFailure { e ->
                    Timber.e(e, "Failed to delete ${ids.size} rules")
                    sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_bulk_delete)))
                }
        }
    }

    private fun setSelectedActive(active: Boolean) {
        if (uiState.value.pendingActivation != null) return
        val state = uiState.value
        val rules = state.allRules.filter { it.id in state.selectedRuleIds }
        if (active) authorizeActivation(rules, bulk = true) else applyBulkActivation(rules.map { it.id }, active = false)
    }

    private fun authorizeActivation(rules: List<Rule>, bulk: Boolean) {
        if (rules.isEmpty()) return
        val gated = rules.filter { it.copy(isActive = true).needsOutboundAuthorization(it) }
        val activation = PendingActivation(rules, gated, bulk)
        if (gated.isNotEmpty() && outboundAuthorization.credentialStatus.isDeviceSecure()) {
            setState { copy(pendingActivation = activation) }
            viewModelScope.launch {
                if (bulk) {
                    sendEffect(RulesEffect.RequestBulkDeviceCredential(gated.size))
                } else {
                    val rule = gated.single()
                    sendEffect(RulesEffect.RequestDeviceCredential(rule.name, outboundAuthorization.destinationLabel(rule)))
                }
            }
        } else {
            applyActivation(activation, granted = true)
        }
    }

    private fun onDeviceCredentialResult(granted: Boolean) {
        val activation = uiState.value.pendingActivation ?: return
        setState { copy(pendingActivation = null) }
        applyActivation(activation, granted)
    }

    private fun applyActivation(activation: PendingActivation, granted: Boolean) {
        // Only apply to rules that still match the selection the user authorized.
        val current = allRules.value.associateBy { it.id }
        val gated = activation.gated.filter { current[it.id] == it }
        val eligible = activation.rules.filter { current[it.id] == it && (granted || it !in gated) }
        val reviewIds = gated.map { it.id }.toSet()
        if (activation.bulk) {
            val denied = gated.size.takeUnless { granted } ?: 0
            applyBulkActivation(eligible.map { it.id }, active = true, reviewIds, denied)
        } else if (granted) {
            eligible.singleOrNull()?.let { applySingleToggle(it.id, active = true, markPending = it.id in reviewIds) }
        } else {
            sendEffect(RulesEffect.ShowError(outboundAuthorizationDenied))
        }
    }

    private fun applyBulkActivation(ids: List<String>, active: Boolean, reviewIds: Set<String> = emptySet(), denied: Int = 0) {
        viewModelScope.launch {
            if (ids.isNotEmpty()) {
                outboundAuthorization.writeWithPendingReviews(ids.filter { it in reviewIds }) {
                    ruleRepository.setRulesActive(ids, active)
                }
                    .onSuccess {
                        clearSelection()
                        if (denied == 0) {
                            val message = if (active) R.plurals.rules_bulk_enabled else R.plurals.rules_bulk_disabled
                            sendEffect(RulesEffect.ShowSuccess(UiText.PluralResource(message, ids.size, arrayOf(ids.size))))
                        }
                    }
                    .onFailure { e ->
                        Timber.e(e, "Failed to set ${ids.size} rules active=$active")
                        sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_toggle)))
                    }
            }
            if (denied > 0) {
                sendEffect(RulesEffect.ShowError(UiText.PluralResource(R.plurals.outbound_bulk_denied, denied, arrayOf(denied))))
            }
        }
    }

    /** Builds one file for the selected rules; with webhooks or ntfy topics inside, the user confirms first. */
    private fun startExport(action: RuleExportAction) {
        val selected = uiState.value.let { state -> state.allRules.filter { it.id in state.selectedRuleIds } }
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val baseName = selected.singleOrNull()?.name ?: MULTI_RULE_FILE_NAME
            val export = ruleExporter.prepare(selected, baseName)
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
                sendEffect(RulesEffect.LaunchSaveFile(export.fileName))
            }
            RuleExportAction.SHARE -> {
                withContext(ioDispatcher) { ruleFileStore.writeToShareCache(export.fileName, export.json) }
                    .onSuccess { uri ->
                        clearSelection()
                        sendEffect(RulesEffect.ShareFile(uri))
                    }
                    .onFailure { e ->
                        Timber.e(e, "Failed to prepare rules file for sharing")
                        sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_export)))
                    }
            }
        }
    }

    private fun onSaveLocationChosen(uri: String?) {
        val export = exportAwaitingLocation
        exportAwaitingLocation = null
        // A null uri means the user cancelled the picker; the selection stays so they can retry.
        if (uri == null || export == null) return
        viewModelScope.launch {
            withContext(ioDispatcher) { ruleFileStore.writeTo(uri, export.json) }
                .onSuccess {
                    clearSelection()
                    sendEffect(RulesEffect.ShowSuccess(UiText.StringResource(R.string.rules_export_saved)))
                }
                .onFailure { e ->
                    Timber.e(e, "Failed to write rules file")
                    sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_export)))
                }
        }
    }

    private fun onImportRuleToggled(ruleId: String) {
        setState {
            val pending = pendingImport ?: return@setState this
            val selected = if (ruleId in pending.selectedRuleIds) pending.selectedRuleIds - ruleId else pending.selectedRuleIds + ruleId
            copy(pendingImport = pending.copy(selectedRuleIds = selected))
        }
    }

    private fun onImportSelectAllChanged(selectAll: Boolean) {
        setState {
            val pending = pendingImport ?: return@setState this
            copy(pendingImport = pending.copy(selectedRuleIds = if (selectAll) pending.rules.map { it.id }.toSet() else emptySet()))
        }
    }

    private fun onRuleToggleActive(ruleId: String) {
        if (uiState.value.pendingActivation != null) return
        val rule = allRules.value.firstOrNull { it.id == ruleId } ?: return
        if (rule.isActive) applySingleToggle(ruleId, active = false, markPending = false) else authorizeActivation(listOf(rule), bulk = false)
    }

    private fun applySingleToggle(ruleId: String, active: Boolean, markPending: Boolean) {
        viewModelScope.launch {
            val reviewIds = if (markPending) listOf(ruleId) else emptyList()
            outboundAuthorization.writeWithPendingReviews(reviewIds) {
                ruleRepository.setRulesActive(listOf(ruleId), active)
            }
                .onSuccess {
                    Timber.d("Toggled rule active state: $ruleId")
                }
                .onFailure { e ->
                    Timber.e(e, "Failed to toggle rule: $ruleId")
                    sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_toggle)))
                }
        }
    }

    private fun onAddRuleClick() {
        sendEffect(RulesEffect.NavigateToRuleEditor())
    }

    private fun onRuleFileChosen(uri: String) {
        viewModelScope.launch {
            val text = withContext(ioDispatcher) { ruleFileStore.read(uri) }
                .onFailure { Timber.w(it, "Failed to read the file to import") }
                .getOrElse {
                    setState { copy(importError = UiText.StringResource(R.string.rules_import_error_read)) }
                    return@launch
                }
            onRuleTextReceived(text)
        }
    }

    private fun onRuleTextReceived(text: String) {
        RuleJsonCodec.decode(text)
            .onSuccess { file ->
                setState {
                    copy(
                        pendingImport = PendingRuleImport(
                            rules = file.rules.map { it.rule.withFreshIdentityForImport() },
                            webhooks = file.webhooks,
                        ),
                        importSkippedActions = file.rules.flatMap { it.skippedActions },
                        importSkippedFields = file.rules.flatMap { it.skippedFields },
                        importNeedsSetupActions = file.rules.flatMap { it.needsSetupActions },
                        importError = null,
                    )
                }
            }
            .onFailure { e ->
                Timber.w(e, "Failed to decode imported rule")
                setState { copy(importError = e.toImportErrorText()) }
            }
    }

    private fun onImportConfirmed() {
        val pending = uiState.value.pendingImport ?: return
        // Nothing checked: keep the selection step open rather than "importing" zero rules.
        if (pending.selectedRules.isEmpty()) return
        viewModelScope.launch {
            setState { copy(pendingImport = null, importSkippedActions = emptyList(), importSkippedFields = emptyList(), importNeedsSetupActions = emptyList()) }
            val resolved = ruleImportResolver.resolve(pending.selectedRules, pending.selectedWebhooks).getOrElse { e ->
                Timber.e(e, "Failed to resolve imported webhooks")
                sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_import)))
                return@launch
            }
            for (rule in resolved.rules) {
                ruleRepository.saveRule(rule).onFailure { e ->
                    Timber.e(e, "Failed to save imported rule")
                    sendEffect(RulesEffect.ShowError(UiText.StringResource(R.string.rules_error_import)))
                    return@launch
                }
                Timber.d("Imported rule: ${rule.id}")
            }
            sendEffect(RulesEffect.ShowSuccess(importSuccessText(resolved)))
        }
    }

    private fun importSuccessText(resolved: ResolvedRuleImport): UiText = when {
        resolved.webhooksNeedingSetup > 0 -> UiText.StringResource(
            R.string.rules_imported_webhooks_need_setup,
            arrayOf(resolved.rules.size, resolved.webhooksNeedingSetup),
        )
        resolved.rules.size > 1 -> UiText.StringResource(R.string.rules_imported_many_dry_run, arrayOf(resolved.rules.size))
        else -> UiText.StringResource(R.string.rules_imported_dry_run, arrayOf(resolved.rules.first().name))
    }
}

private const val MULTI_RULE_FILE_NAME = "notificapp-rules"
private const val ACTIVITY_WINDOW_DAYS = 7L

/** Toggles [name] in the category dimension; null toggles "Uncategorized". */
private fun RuleFilter.withCategoryToggled(name: String?): RuleFilter = if (name == null) {
    copy(includeUncategorized = !includeUncategorized)
} else {
    copy(selectedCategories = if (name in selectedCategories) selectedCategories - name else selectedCategories + name)
}

/**
 * Maps a [RuleJsonCodec.decode] failure to a localized message. The codec's English `message` is
 * a technical detail for logs only and is never shown; unknown failures fall back to the generic
 * "not a valid rule" text.
 */
internal fun Throwable.toImportErrorText(): UiText = when (this) {
    is RuleImportFailure.UnsupportedSchemaVersion -> UiText.StringResource(R.string.rules_import_error_newer_version)
    is RuleImportFailure.MissingName -> UiText.StringResource(R.string.rules_import_error_missing_name)
    is RuleImportFailure.UnknownValue -> UiText.StringResource(R.string.rules_import_error_unknown_value, arrayOf(value))
    is RuleImportFailure.UnknownCombinator -> UiText.StringResource(R.string.rules_import_error_unknown_combinator, arrayOf(value))
    is RuleImportFailure.InvalidSchedule -> UiText.StringResource(R.string.rules_import_error_invalid_schedule, arrayOf(value))
    is RuleImportFailure.NestedTooDeeply -> UiText.StringResource(R.string.rules_import_error_too_deep, arrayOf(maxDepth))
    is RuleImportFailure.InvalidExtractedValueCondition -> UiText.StringResource(R.string.rules_import_error_invalid_extracted_value)
    is RuleImportFailure.InvalidDetectedValueCondition -> UiText.StringResource(R.string.rules_import_error_invalid_detected_value)
    is RuleImportFailure.InvalidRegex -> UiText.StringResource(R.string.rules_import_error_invalid_regex, arrayOf(pattern))
    is RuleImportFailure.WrongFormat -> UiText.StringResource(R.string.rules_import_error_wrong_format)
    is RuleImportFailure.DanglingWebhookRef, is RuleImportFailure.InvalidWebhook -> UiText.StringResource(R.string.rules_import_error_webhook)
    is RuleImportFailure.UnsupportedRegex -> UiText.StringResource(R.string.rules_import_error_unsupported_regex, arrayOf(pattern))
    else -> toSimpleImportErrorText()
}

/** Failures that carry no message arguments. */
private fun Throwable.toSimpleImportErrorText(): UiText = when (this) {
    is RuleImportFailure.EmptyGroup -> UiText.StringResource(R.string.rules_import_error_empty_group)
    is RuleImportFailure.BlankConditionValue -> UiText.StringResource(R.string.rules_import_error_blank_condition_value)
    else -> UiText.StringResource(R.string.rules_import_invalid)
}
