package dev.gaferneira.notificapp.features.ruleeditor.viewmodel

import dagger.hilt.android.lifecycle.HiltViewModel
import dev.gaferneira.notificapp.core.ui.mvi.MviViewModel
import dev.gaferneira.notificapp.domain.model.QUICK_ACTIONS_MAX_BUTTONS
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.getQuickActionButtons
import dev.gaferneira.notificapp.domain.model.getQuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.getQuickActionsTextTemplate
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.ButtonDraft
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiEffect
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiEvent
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.UiState
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.touchKey
import dev.gaferneira.notificapp.features.ruleeditor.contract.editorParams
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentSet
import java.util.UUID
import javax.inject.Inject

@HiltViewModel
class QuickActionsViewModel
@Inject
constructor() : MviViewModel<UiState, UiEvent, UiEffect>(UiState()) {
    private var lastInitialization: UiEvent.Initialize? = null

    override fun onEvent(event: UiEvent) {
        when (event) {
            is UiEvent.Initialize -> initialize(event)
            is UiEvent.SelectBodyTap -> setState { copy(bodyTap = event.bodyTap) }
            is UiEvent.ChangeBodyText -> setState { copy(text = event.text) }
            is UiEvent.AddButton -> addButton(event.kind)
            is UiEvent.ButtonEvent -> setState { editButton(event) }
            UiEvent.Confirm -> confirm()
            UiEvent.Dismiss -> closeSheet()
        }
    }

    private fun initialize(event: UiEvent.Initialize) {
        if (event == lastInitialization) return
        val initial = event.initial
        if (lastInitialization?.initial == initial && lastInitialization != null) {
            setState { copy(fieldIds = event.fieldIds) }
        } else {
            val buttons = initial?.getQuickActionButtons().orEmpty().map(::buttonDraft).toPersistentList()
            setState {
                UiState(
                    bodyTap = initial?.getQuickActionsBodyTap() ?: QuickActionsBodyTap.ORIGINAL,
                    text = initial?.getQuickActionsTextTemplate().orEmpty(),
                    buttons = buttons,
                    expandedButtonId = buttons.firstOrNull { it.firstError(event.fieldIds) != null }?.id,
                    fieldIds = event.fieldIds,
                    touched = buttons.flatMap { draft -> draft.button.kind.editorParams().map { touchKey(draft.id, it) } }.toPersistentSet(),
                )
            }
        }
        lastInitialization = event
    }

    private fun addButton(kind: QuickActionKind) = setState {
        if (buttons.size < QUICK_ACTIONS_MAX_BUTTONS) {
            val draft = buttonDraft(QuickActionButton(kind))
            copy(buttons = buttons.toPersistentList().adding(draft), expandedButtonId = draft.id)
        } else {
            this
        }
    }

    private fun UiState.editButton(event: UiEvent.ButtonEvent): UiState {
        val index = buttons.indexOfFirst { it.id == event.id }
        if (index == -1) return this
        val list = buttons.toPersistentList()
        val draft = list[index]
        return when (event) {
            is UiEvent.ToggleButton -> copy(expandedButtonId = event.id.takeUnless { it == expandedButtonId })
            is UiEvent.TouchParam -> copy(touched = (touched + touchKey(event.id, event.param)).toPersistentSet())
            is UiEvent.RemoveButton -> copy(
                buttons = list.removingAt(index),
                expandedButtonId = expandedButtonId.takeUnless { it == event.id },
            )
            is UiEvent.MoveButton -> {
                val destination = index + event.move.offset
                if (destination in list.indices) copy(buttons = list.removingAt(index).addingAt(destination, draft)) else this
            }
            is UiEvent.SelectKind -> copy(
                buttons = list.replacingAt(index, draft.copy(button = draft.button.withKind(event.kind))),
                touched = touched.filterNot { it.startsWith("${event.id}:") }.toPersistentSet(),
            )
            is UiEvent.ChangeLabel ->
                copy(
                    buttons = list.replacingAt(index, draft.copy(button = draft.button.copy(label = event.label))),
                )
            is UiEvent.ChangeParam -> {
                val button = draft.button
                if (event.param in button.kind.editorParams()) {
                    val params = button.params + (event.param.key to event.value)
                    copy(
                        buttons = list.replacingAt(index, draft.copy(button = button.copy(params = params))),
                        touched = (touched + touchKey(event.id, event.param)).toPersistentSet(),
                    )
                } else {
                    this
                }
            }
        }
    }

    private fun QuickActionButton.withKind(newKind: QuickActionKind): QuickActionButton {
        if (kind == newKind) return this
        val validKeys = newKind.editorParams().map { it.key }
        return copy(kind = newKind, params = params.filterKeys { it in validKeys })
    }

    private fun buttonDraft(button: QuickActionButton): ButtonDraft = ButtonDraft(UUID.randomUUID().toString(), button)

    private fun confirm() {
        val state = uiState.value
        if (!state.canSave) return
        val initial = lastInitialization?.initial
        val action =
            RuleAction.createQuickActions(
                id = initial?.id ?: UUID.randomUUID().toString(),
                buttons = state.buttons.map { it.button },
                bodyTap = state.bodyTap,
                textTemplate = state.text,
                isEnabled = initial?.isEnabled ?: true,
            )
        closeSheet()
        sendEffect(UiEffect.Save(action))
    }

    private fun closeSheet() {
        lastInitialization = null
        setState { UiState() }
    }
}
