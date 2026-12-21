package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.extraction.UserRegex
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.MatchingOperator
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.TapActionTarget
import dev.gaferneira.notificapp.domain.model.getTapActionTarget
import dev.gaferneira.notificapp.domain.repository.NotificationRepository
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.LabelValidation
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.Mode
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.TapNotificationActionContract.UiState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class TapNotificationActionViewModel @Inject constructor(
    private val notificationRepository: NotificationRepository,
) : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {

    private var lastInitialization: UiEvent.Initialize? = null
    private var labelsJob: Job? = null

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event)
            is UiEvent.SelectMode -> setState { copy(mode = event.mode) }
            is UiEvent.SelectType -> setState { copy(type = type.copy(type = event.type)) }
            is UiEvent.ChangeFallback -> changeFallback(event.value)
            is UiEvent.SelectPosition -> setState { copy(position = event.position) }
            UiEvent.Confirm -> confirm()
            UiEvent.Dismiss -> closeSheet()
            else -> setState { reduceLabelEvent(event) }
        }
    }

    private fun UiState.reduceLabelEvent(event: UiEvent): UiState = when (event) {
        is UiEvent.SelectOperator -> withLabelTarget(label.copy(operator = event.operator))
        is UiEvent.ChangeLabelInput -> withLabelInput(event.value)
        UiEvent.AddLabelInput -> addLabelInput()
        is UiEvent.AddPreset -> withLabel(event.value)
        is UiEvent.PickSeenLabel -> withLabel(event.value, fromRecent = true)
        is UiEvent.RemoveLabel -> removeLabel(event.index)
        is UiEvent.ChangeIgnoreCase -> copy(label = label.copy(ignoreCase = event.ignoreCase))
        else -> this
    }

    private fun initialize(event: UiEvent.Initialize) {
        if (lastInitialization == event) return
        closeSheet()
        lastInitialization = event
        val defaults = if (event.targetPackages.isEmpty()) UiState() else UiState(seenLabels = persistentListOf())
        val state = when (val target = event.initial?.getTapActionTarget()) {
            is TapActionTarget.Label -> defaults.withLabelTarget(target)
            is TapActionTarget.Type -> defaults.copy(mode = Mode.TYPE, type = target)
            is TapActionTarget.Position -> defaults.copy(mode = Mode.POSITION, position = target.index)
            null -> defaults
        }
        setState { state }
        labelsJob = if (state.seenLabels != null) {
            viewModelScope.launch {
                val labels = notificationRepository.recentButtonLabels(event.targetPackages, SEEN_LABEL_LIMIT)
                    .getOrDefault(emptyList()).filter { it.isNotBlank() }.distinct().toImmutableList()
                ensureActive()
                setState { copy(seenLabels = labels) }
            }
        } else {
            null
        }
    }

    private fun UiState.withLabelTarget(target: TapActionTarget.Label): UiState = copy(
        label = target,
        labelValidation = LabelValidation(
            inputError = regexError(target.operator, labelInput.trim()),
            valuesError = target.values.firstNotNullOfOrNull { regexError(target.operator, it) },
        ),
    )

    private fun UiState.withLabelInput(value: String): UiState = copy(labelInput = value, labelValidation = labelValidation.copy(inputError = regexError(label.operator, value.trim())))

    private fun UiState.addLabelInput(): UiState {
        val updated = withLabel(labelInput.trim())
        return if (updated.labelValidation.inputError == null) updated.copy(labelInput = "") else updated
    }

    private fun UiState.withLabel(value: String, fromRecent: Boolean = false): UiState {
        val error = regexError(label.operator, value)
        return when {
            error != null -> copy(labelValidation = labelValidation.copy(inputError = error))
            value.isBlank() || value in label.values -> withLabelInput(labelInput)
            else -> withLabelTarget(label.copy(values = label.values + value, operator = operatorAfterAdding(fromRecent)))
        }
    }

    /** Picking a seen label as the first value switches to Equals, unless the user chose Regex. */
    private fun UiState.operatorAfterAdding(fromRecent: Boolean): MatchingOperator = if (fromRecent && label.values.isEmpty() && label.operator != MatchingOperator.REGEX_MATCH) MatchingOperator.EQUALS else label.operator

    private fun UiState.removeLabel(index: Int): UiState = withLabelTarget(label.copy(values = label.values.filterIndexed { currentIndex, _ -> currentIndex != index }))

    private fun regexError(operator: MatchingOperator, value: String): UiText? {
        if (operator != MatchingOperator.REGEX_MATCH || value.isBlank()) return null
        return when (UserRegex.validate(value)) {
            UserRegex.ValidationResult.Valid -> null
            UserRegex.ValidationResult.Unsupported -> UiText.StringResource(R.string.regex_error_unsupported)
            is UserRegex.ValidationResult.Invalid -> UiText.StringResource(R.string.matching_logic_error_regex_invalid)
        }
    }

    private fun changeFallback(value: String) {
        val fallback = TapActionTarget.Label(listOf(value), MatchingOperator.CONTAINS, ignoreCase = true)
        setState { copy(type = type.copy(fallback = fallback)) }
    }

    private fun confirm() {
        val target = uiState.value.targetOrNull() ?: return
        val initialAction = lastInitialization?.initial
        closeSheet()
        sendEffect(
            UiEffect.Save(
                RuleAction.createTapNotificationAction(
                    id = initialAction?.id ?: UUID.randomUUID().toString(),
                    target = target,
                    isEnabled = initialAction?.isEnabled ?: true,
                ),
            ),
        )
    }

    private fun closeSheet() {
        lastInitialization = null
        labelsJob?.cancel()
        labelsJob = null
    }

    private companion object {
        const val SEEN_LABEL_LIMIT = 20
    }
}
