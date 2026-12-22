package dev.gaferneira.notificapp.features.ruleeditor.contract

import androidx.compose.ui.text.input.TextFieldValue
import dev.gaferneira.notificapp.domain.model.AppInfo
import dev.gaferneira.notificapp.domain.model.BroadcastConfig
import dev.gaferneira.notificapp.domain.model.BroadcastConfigProblem
import dev.gaferneira.notificapp.domain.model.BroadcastExtra
import dev.gaferneira.notificapp.domain.model.BroadcastPreset
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.defaults
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

object SendBroadcastContract {
    const val MAX_VALUES = 10
    const val NTFY_PACKAGE = "io.heckel.ntfy"
    const val HOME_ASSISTANT_PACKAGE = "io.homeassistant.companion.android"
    const val TOPIC = "topic"
    const val TITLE = "title"
    const val MESSAGE = "message"

    data class ExtraDraft(val id: Int, val key: String, val value: TextFieldValue) {
        fun toExtra() = BroadcastExtra(key, value.text)
    }

    data class ValueEditor(val row: ExtraDraft, val fixedKey: Boolean)

    data class UiState(
        val preset: BroadcastPreset = BroadcastPreset.AUTOMATION,
        val action: String = preset.defaults().action,
        val targetPackage: String? = null,
        val targetLabel: String? = null,
        val extras: ImmutableList<ExtraDraft> = persistentListOf(),
        val valueEditor: ValueEditor? = null,
        val showTopicValidation: Boolean = false,
        val dirty: Boolean = false,
        val pendingPresetSwitch: BroadcastPreset? = null,
        val setupExpanded: Boolean = true,
        val initialized: Boolean = false,
        val availableApps: ImmutableList<AppInfo> = persistentListOf(),
        val appsLoading: Boolean = true,
        val pickerOpen: Boolean = false,
        val homeAssistantInstalled: Boolean? = null,
        val ntfyInstalled: Boolean? = null,
    ) {
        fun config() = BroadcastConfig(preset, action, targetPackage, extras.map(ExtraDraft::toExtra))
        val problems get() = config().validate()
        val canSave get() = initialized && problems.isEmpty()

        val showTopicError get() = showTopicValidation && BroadcastConfigProblem.NTFY_TOPIC_REQUIRED in problems
        val topicInvalid get() = BroadcastConfigProblem.NTFY_TOPIC_INVALID in problems
        val canAttemptSave get() = canSave ||
            (initialized && !showTopicValidation && problems == listOf(BroadcastConfigProblem.NTFY_TOPIC_REQUIRED))
        val topicRow get() = ntfyRow(TOPIC)
        val messageRow get() = ntfyRow(MESSAGE)
        val canAddValue get() = extras.size < MAX_VALUES && (preset != BroadcastPreset.NTFY || ntfyRow(TITLE) == null)
        val editorProblem get() = valueEditor?.let { editor ->
            val row = editor.row
            when {
                row.key.isBlank() -> BroadcastConfigProblem.BLANK_EXTRA_KEY
                extras.any { it.id != row.id && it.key == row.key } -> BroadcastConfigProblem.DUPLICATE_EXTRA_KEY
                editor.fixedKey && row.key == MESSAGE && row.value.text.isBlank() -> BroadcastConfigProblem.NTFY_MESSAGE_REQUIRED
                else -> null
            }
        }

        fun ntfyRow(key: String) = extras.firstOrNull { preset == BroadcastPreset.NTFY && it.key == key }

        fun withConfig(config: BroadcastConfig): UiState = copy(
            initialized = true,
            preset = config.preset,
            action = config.action,
            targetPackage = config.targetPackage,
            targetLabel = availableApps.firstOrNull { it.packageName == config.targetPackage }?.name,
            extras = config.extras.mapIndexed { index, extra ->
                ExtraDraft(index, extra.key, TextFieldValue(extra.valueTemplate))
            }.toImmutableList(),
            valueEditor = null,
            showTopicValidation = false,
            dirty = false,
            pendingPresetSwitch = null,
        )
    }

    sealed interface UiEvent {
        sealed interface FormEvent : UiEvent
        sealed interface ValueEvent : FormEvent

        data class Initialize(val initial: RuleAction?) : UiEvent
        data class SelectPreset(val preset: BroadcastPreset) : UiEvent
        data class ResolvePresetSwitch(val replace: Boolean) : UiEvent
        data class ChangeAction(val action: String) : FormEvent
        data class ChangeKey(val key: String) : ValueEvent
        data class ChangeValue(val value: TextFieldValue) : ValueEvent
        data class ChangeTopic(val topic: String) : FormEvent
        data class EditValue(val id: Int) : ValueEvent
        data class RemoveValue(val id: Int) : ValueEvent
        data class PickApp(val app: AppInfo?) : FormEvent
        data object RefreshApps : UiEvent
        data object OpenAppPicker : UiEvent
        data object CloseAppPicker : UiEvent
        data object ToggleSetup : UiEvent
        data object AddValue : ValueEvent
        data object SaveValue : ValueEvent
        data object CancelValue : ValueEvent
        data object GenerateTopic : FormEvent
        data object CopyTopic : UiEvent
        data object CopyAction : UiEvent
        data object InstallApp : UiEvent
        data object Confirm : UiEvent
        data object Dismiss : UiEvent
    }

    sealed interface UiEffect {
        data class Save(val action: RuleAction) : UiEffect
        data class Copy(val text: String) : UiEffect
        data class OpenListing(val packageName: String) : UiEffect
    }
}
