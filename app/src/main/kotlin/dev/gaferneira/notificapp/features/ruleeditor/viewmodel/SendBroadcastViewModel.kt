package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.di.Dispatcher
import dev.gaferneira.notificapp.core.di.DispatcherType
import dev.gaferneira.notificapp.core.notification.action.BroadcastTargetLookup
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.BroadcastConfig
import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.defaults
import dev.gaferneira.notificapp.domain.model.getBroadcastConfig
import dev.gaferneira.notificapp.domain.repository.InstalledAppsRepository
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.ExtraDraft
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.HOME_ASSISTANT_PACKAGE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.MESSAGE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.NTFY_PACKAGE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.TITLE
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.TOPIC
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.contract.SendBroadcastContract.ValueEditor
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.security.SecureRandom
import java.util.UUID
import javax.inject.Inject

/** Draft for the Send to another app sheet in the rule-action-authoring spec. */
@HiltViewModel
class SendBroadcastViewModel @Inject constructor(
    private val installedApps: InstalledAppsRepository,
    private val targets: BroadcastTargetLookup,
    @param:Dispatcher(DispatcherType.IO) private val io: CoroutineDispatcher,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {
    private var initialization: UiEvent.Initialize? = null
    private var appsJob: Job? = null
    private var nextRowId = 0

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event)
            is UiEvent.SelectPreset -> selectPreset(event.preset)
            is UiEvent.ResolvePresetSwitch -> resolvePresetSwitch(event.replace)
            is UiEvent.FormEvent -> editForm(event)
            UiEvent.RefreshApps -> refreshApps()
            UiEvent.OpenAppPicker -> setState { copy(pickerOpen = true) }
            UiEvent.CloseAppPicker -> setState { copy(pickerOpen = false) }
            UiEvent.ToggleSetup -> setState { copy(setupExpanded = !setupExpanded) }
            UiEvent.CopyTopic, UiEvent.CopyAction -> copyText(event == UiEvent.CopyTopic)
            UiEvent.InstallApp -> openListing()
            UiEvent.Confirm -> confirm()
            UiEvent.Dismiss -> close()
        }
    }

    private fun editForm(event: UiEvent.FormEvent) {
        when (event) {
            is UiEvent.ValueEvent -> editValues(event)
            is UiEvent.ChangeAction -> setState { copy(action = event.action, dirty = dirty || action != event.action) }
            is UiEvent.ChangeTopic -> changeTopic(event.topic)
            is UiEvent.PickApp -> setState {
                copy(
                    targetPackage = event.app?.packageName,
                    targetLabel = event.app?.name,
                    pickerOpen = false,
                    dirty = dirty || targetPackage != event.app?.packageName,
                )
            }
            UiEvent.GenerateTopic -> changeTopic(newTopic())
        }
    }

    private fun editValues(event: UiEvent.ValueEvent) {
        when (event) {
            is UiEvent.ChangeKey -> updateEditor { if (fixedKey) this else copy(row = row.copy(key = event.key)) }
            is UiEvent.ChangeValue -> updateEditor { copy(row = row.copy(value = event.value)) }
            is UiEvent.EditValue -> openEditor(event.id)
            is UiEvent.RemoveValue -> removeRow(event.id)
            UiEvent.AddValue -> openEditor()
            UiEvent.SaveValue -> saveEditor()
            UiEvent.CancelValue -> setState { copy(valueEditor = null) }
        }
    }

    private fun initialize(event: UiEvent.Initialize) {
        if (event == initialization) return
        initialization = event
        val config = event.initial?.getBroadcastConfig() ?: BroadcastPreset.AUTOMATION.defaults()
        val state = UiState(setupExpanded = event.initial == null).withConfig(prepareDraft(config))
        nextRowId = state.extras.size
        setState { state }
        refreshApps()
    }

    private fun refreshApps() {
        if (initialization == null) return
        appsJob?.cancel()
        appsJob = viewModelScope.launch {
            val packageName = uiState.value.targetPackage
            // Looking up apps can fail; the sheet stays usable with what it already shows.
            val installed = lookUp {
                withContext(io) {
                    Triple(
                        targets.appLabel(HOME_ASSISTANT_PACKAGE) != null || targets.appLabel("$HOME_ASSISTANT_PACKAGE.minimal") != null,
                        targets.appLabel(NTFY_PACKAGE) != null,
                        packageName?.let(targets::appLabel),
                    )
                }
            }
            val apps = lookUp { installedApps.getInstalledApps().toImmutableList() }
            setState {
                copy(
                    homeAssistantInstalled = installed?.first ?: homeAssistantInstalled,
                    ntfyInstalled = installed?.second ?: ntfyInstalled,
                    availableApps = apps ?: availableApps,
                    appsLoading = false,
                    targetLabel = if (installed != null && targetPackage == packageName) installed.third else targetLabel,
                )
            }
        }
    }

    private suspend fun <T> lookUp(block: suspend () -> T): T? = runCatching { block() }
        .onFailure { if (it is CancellationException) throw it }
        .onFailure { Timber.w(it, "Could not look up installed apps for the broadcast sheet") }
        .getOrNull()

    private fun selectPreset(preset: BroadcastPreset) {
        val state = uiState.value
        if (preset == state.preset) return
        if (state.dirty) setState { copy(pendingPresetSwitch = preset) } else applyPreset(preset)
    }

    private fun resolvePresetSwitch(replace: Boolean) {
        val pending = uiState.value.pendingPresetSwitch ?: return
        if (replace) applyPreset(pending) else setState { copy(pendingPresetSwitch = null) }
    }

    private fun applyPreset(preset: BroadcastPreset) {
        val state = uiState.value.withConfig(prepareDraft(preset.defaults()))
        nextRowId = state.extras.size
        setState { state }
    }

    private fun prepareDraft(config: BroadcastConfig): BroadcastConfig {
        if (config.preset != BroadcastPreset.NTFY) return config
        val extras = if (config == BroadcastPreset.NTFY.defaults()) {
            config.extras.map { if (it.key == TOPIC) it.copy(valueTemplate = newTopic()) else it }
        } else {
            config.extras
        }
        // An imported configuration can be missing the required message row.
        return config.copy(extras = if (extras.any { it.key == MESSAGE }) extras else extras + BroadcastExtra(MESSAGE, ""))
    }

    private fun openEditor(id: Int? = null) = setState {
        if (valueEditor != null) return@setState this
        val row = if (id == null) {
            if (!canAddValue) return@setState this
            ExtraDraft(nextRowId++, if (preset == BroadcastPreset.NTFY) TITLE else "", TextFieldValue())
        } else {
            extras.firstOrNull { it.id == id && it != topicRow } ?: return@setState this
        }
        val fixedKey = preset == BroadcastPreset.NTFY && (id == null || row == messageRow || row == ntfyRow(TITLE))
        copy(valueEditor = ValueEditor(row, fixedKey))
    }

    private fun updateEditor(edit: ValueEditor.() -> ValueEditor) = setState {
        copy(valueEditor = valueEditor?.edit())
    }

    private fun saveEditor() = setState {
        val row = valueEditor?.row ?: return@setState this
        if (editorProblem != null) return@setState this
        withRow(row).copy(valueEditor = null)
    }

    private fun UiState.withRow(row: ExtraDraft): UiState {
        val previous = extras.firstOrNull { it.id == row.id }
        val updated = if (previous == null) extras + row else extras.map { if (it.id == row.id) row else it }
        return copy(extras = updated.toImmutableList(), dirty = dirty || previous?.toExtra() != row.toExtra())
    }

    private fun removeRow(id: Int) = setState {
        if (id == messageRow?.id || id == topicRow?.id) return@setState this
        val remaining = extras.filterNot { it.id == id }
        copy(extras = remaining.toImmutableList(), dirty = dirty || remaining.size != extras.size)
    }

    private fun changeTopic(topic: String) = setState {
        if (preset != BroadcastPreset.NTFY) return@setState this
        val value = TextFieldValue(topic)
        val row = topicRow?.copy(value = value) ?: ExtraDraft(nextRowId++, TOPIC, value)
        withRow(row).copy(showTopicValidation = true)
    }

    private fun copyText(topic: Boolean) {
        val state = uiState.value
        val text = if (topic) state.topicRow?.value?.text else state.action
        if (!text.isNullOrBlank()) sendEffect(UiEffect.Copy(text))
    }

    private fun openListing() {
        val packageName = when (uiState.value.preset) {
            BroadcastPreset.HOME_ASSISTANT -> HOME_ASSISTANT_PACKAGE
            BroadcastPreset.NTFY -> NTFY_PACKAGE
            else -> return
        }
        sendEffect(UiEffect.OpenListing(packageName))
    }

    private fun confirm() {
        val initial = initialization ?: return
        val state = uiState.value
        if (!state.canSave) {
            setState { copy(showTopicValidation = true) }
            return
        }
        sendEffect(
            UiEffect.Save(
                RuleAction.createSendBroadcast(
                    id = initial.initial?.id ?: UUID.randomUUID().toString(),
                    config = state.config(),
                    isEnabled = initial.initial?.isEnabled ?: true,
                ),
            ),
        )
        close()
    }

    private fun close() {
        initialization = null
        appsJob?.cancel()
        setState { UiState() }
    }

    private companion object {
        const val TOPIC_LENGTH = 12
        const val TOPIC_CHARACTERS = "abcdefghijklmnopqrstuvwxyz0123456789"
        val random = SecureRandom()

        fun newTopic(): String = buildString {
            repeat(TOPIC_LENGTH) { append(TOPIC_CHARACTERS[random.nextInt(TOPIC_CHARACTERS.length)]) }
        }
    }
}
