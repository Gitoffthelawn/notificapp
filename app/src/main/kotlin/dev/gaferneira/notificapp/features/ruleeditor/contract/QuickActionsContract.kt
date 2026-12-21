package dev.gaferneira.notificapp.features.ruleeditor.contract

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import dev.gaferneira.notificapp.domain.model.DEFAULT_QUICK_ACTION_DURATION_MINUTES
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_DATE_FIELD_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_DURATION_MINUTES_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_NUMBER_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_QUERY_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TIME_FIELD_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TITLE_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_URL_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.QuickActionsBodyTap
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.hasLiteralQuickActionWebHost
import dev.gaferneira.notificapp.features.ruleeditor.contract.QuickActionsContract.Param
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf

object QuickActionsContract {
    enum class Param(
        val key: String,
    ) {
        TITLE(QUICK_ACTION_TITLE_KEY),
        DATE(QUICK_ACTION_DATE_FIELD_KEY),
        TIME(QUICK_ACTION_TIME_FIELD_KEY),
        DURATION(QUICK_ACTION_DURATION_MINUTES_KEY),
        TEXT(QUICK_ACTION_TEXT_KEY),
        QUERY(QUICK_ACTION_QUERY_KEY),
        NUMBER(QUICK_ACTION_NUMBER_KEY),
        URL(QUICK_ACTION_URL_KEY),
    }

    fun touchKey(
        buttonId: String,
        param: Param,
    ): String = "$buttonId:${param.key}"

    data class ButtonDraft(
        val id: String,
        val button: QuickActionButton,
    ) {
        fun value(param: Param): String = button.params[param.key]
            ?: if (param == Param.DURATION) DEFAULT_QUICK_ACTION_DURATION_MINUTES.toString() else ""

        fun error(
            param: Param,
            fieldIds: Set<String>,
        ): UiText? {
            val value = value(param)
            val res =
                when (param) {
                    Param.TITLE -> null
                    Param.DATE -> if (value.isBlank()) R.string.quick_actions_error_date else fieldError(value, fieldIds)
                    Param.TIME -> fieldError(value, fieldIds)
                    Param.DURATION -> if ((value.toIntOrNull() ?: 0) in 1..1440) null else R.string.quick_actions_error_duration
                    Param.URL -> if (hasLiteralQuickActionWebHost(value)) null else R.string.quick_actions_error_url
                    Param.TEXT, Param.QUERY, Param.NUMBER -> if (value.isBlank()) R.string.quick_actions_error_required else null
                }
            return res?.let { UiText.StringResource(it) }
        }

        fun firstError(fieldIds: Set<String>): UiText? = button.kind.editorParams().firstNotNullOfOrNull { error(it, fieldIds) }

        private fun fieldError(
            value: String,
            fieldIds: Set<String>,
        ): Int? = if (value.isNotBlank() && value !in fieldIds) R.string.quick_actions_error_missing_field else null
    }

    data class UiState(
        val bodyTap: QuickActionsBodyTap = QuickActionsBodyTap.ORIGINAL,
        val text: String = "",
        val buttons: ImmutableList<ButtonDraft> = persistentListOf(),
        val fieldIds: ImmutableSet<String> = persistentSetOf(),
        val expandedButtonId: String? = null,
        /** [touchKey]s of the params the user edited or left; only those show their error. */
        val touched: ImmutableSet<String> = persistentSetOf(),
    ) {
        fun visibleError(
            draft: ButtonDraft,
            param: Param,
        ): UiText? = draft.error(param, fieldIds).takeIf { touchKey(draft.id, param) in touched }

        fun firstVisibleError(draft: ButtonDraft): UiText? = draft.button.kind.editorParams().firstNotNullOfOrNull { visibleError(draft, it) }

        val canSave: Boolean
            get() =
                buttons.isNotEmpty() &&
                    buttons.all { it.firstError(fieldIds) == null }
    }

    enum class Move(
        val offset: Int,
    ) {
        UP(-1),
        DOWN(1),
    }

    sealed interface UiEvent {
        data class Initialize(
            val initial: RuleAction?,
            val fieldIds: ImmutableSet<String>,
        ) : UiEvent

        data class SelectBodyTap(
            val bodyTap: QuickActionsBodyTap,
        ) : UiEvent

        data class ChangeBodyText(
            val text: String,
        ) : UiEvent

        sealed interface ButtonEvent : UiEvent {
            val id: String
        }

        data class AddButton(val kind: QuickActionKind) : UiEvent

        data class ToggleButton(override val id: String) : ButtonEvent

        data class RemoveButton(
            override val id: String,
        ) : ButtonEvent

        data class MoveButton(
            override val id: String,
            val move: Move,
        ) : ButtonEvent

        data class SelectKind(
            override val id: String,
            val kind: QuickActionKind,
        ) : ButtonEvent

        data class ChangeLabel(
            override val id: String,
            val label: String,
        ) : ButtonEvent

        data class ChangeParam(
            override val id: String,
            val param: Param,
            val value: String,
        ) : ButtonEvent

        /** The user left the param's field, so its error may show. */
        data class TouchParam(
            override val id: String,
            val param: Param,
        ) : ButtonEvent

        data object Confirm : UiEvent

        data object Dismiss : UiEvent
    }

    sealed interface UiEffect {
        data class Save(
            val action: RuleAction,
        ) : UiEffect
    }
}

internal fun QuickActionKind.editorParams(): List<Param> = when (this) {
    QuickActionKind.CALENDAR ->
        listOf(
            Param.TITLE,
            Param.DATE,
            Param.TIME,
            Param.DURATION,
        )
    QuickActionKind.SHARE, QuickActionKind.COPY -> listOf(Param.TEXT)
    QuickActionKind.MAPS -> listOf(Param.QUERY)
    QuickActionKind.DIAL -> listOf(Param.NUMBER)
    QuickActionKind.OPEN_LINK -> listOf(Param.URL)
    QuickActionKind.DETAILS -> emptyList()
}
