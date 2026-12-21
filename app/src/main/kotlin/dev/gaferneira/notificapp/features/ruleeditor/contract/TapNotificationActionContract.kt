package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import kotlinx.collections.immutable.ImmutableList

object TapNotificationActionContract {
    enum class Mode { LABEL, TYPE, POSITION }

    data class LabelValidation(
        val inputError: UiText? = null,
        val valuesError: UiText? = null,
    )

    data class UiState(
        val mode: Mode = Mode.LABEL,
        val label: TapActionTarget.Label = TapActionTarget.Label(emptyList(), MatchingOperator.CONTAINS, ignoreCase = true),
        val type: TapActionTarget.Type = TapActionTarget.Type(ButtonSemanticType.MARK_AS_READ, fallback = null),
        val position: Int = TapActionTarget.Position.MIN,
        val labelInput: String = "",
        // Null hides the section. An empty list shows the empty state.
        val seenLabels: ImmutableList<String>? = null,
        val labelValidation: LabelValidation = LabelValidation(),
    ) {
        val labelError: UiText?
            get() = labelValidation.inputError ?: labelValidation.valuesError

        fun targetOrNull(): TapActionTarget? = when (mode) {
            Mode.LABEL -> labelTargetOrNull()
            Mode.TYPE -> type.copy(fallback = type.fallback?.takeIf { fallback -> fallback.values.any { it.isNotBlank() } })
            Mode.POSITION -> position.takeIf { it in TapActionTarget.Position.MIN..TapActionTarget.Position.MAX }
                ?.let { TapActionTarget.Position(it) }
        }

        private fun labelTargetOrNull(): TapActionTarget.Label? {
            if (labelValidation.valuesError != null) return null
            val values = label.values.filter { it.isNotBlank() }
            return label.copy(values = values).takeIf { values.isNotEmpty() }
        }
    }

    sealed interface UiEvent {
        data class Initialize(val initial: RuleAction?, val targetPackages: List<String>) : UiEvent
        data class SelectMode(val mode: Mode) : UiEvent
        data class SelectOperator(val operator: MatchingOperator) : UiEvent
        data class ChangeLabelInput(val value: String) : UiEvent
        data object AddLabelInput : UiEvent
        data class AddPreset(val value: String) : UiEvent
        data class PickSeenLabel(val value: String) : UiEvent
        data class RemoveLabel(val index: Int) : UiEvent
        data class ChangeIgnoreCase(val ignoreCase: Boolean) : UiEvent
        data class SelectType(val type: ButtonSemanticType) : UiEvent
        data class ChangeFallback(val value: String) : UiEvent
        data class SelectPosition(val position: Int) : UiEvent
        data object Confirm : UiEvent
        data object Dismiss : UiEvent
    }

    sealed interface UiEffect {
        data class Save(val action: RuleAction) : UiEffect
    }
}
