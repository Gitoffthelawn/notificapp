package dev.gaferneira.notificapp.core.ui.text

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.TapActionTarget

@StringRes
fun ButtonSemanticType.labelRes(): Int = when (this) {
    ButtonSemanticType.MARK_AS_READ -> R.string.tap_action_type_mark_as_read
    ButtonSemanticType.MARK_AS_UNREAD -> R.string.tap_action_type_mark_as_unread
    ButtonSemanticType.DELETE -> R.string.tap_action_type_delete
    ButtonSemanticType.ARCHIVE -> R.string.tap_action_type_archive
    ButtonSemanticType.MUTE -> R.string.tap_action_type_mute
    ButtonSemanticType.UNMUTE -> R.string.tap_action_type_unmute
    ButtonSemanticType.THUMBS_UP -> R.string.tap_action_type_thumbs_up
    ButtonSemanticType.THUMBS_DOWN -> R.string.tap_action_type_thumbs_down
    ButtonSemanticType.CALL -> R.string.tap_action_type_call
}

@Composable
fun TapActionTarget.summaryText(): String = when (this) {
    is TapActionTarget.Label -> stringResource(
        R.string.tap_action_summary_label,
        values.map { stringResource(R.string.tap_action_quoted_label, it) }.joinToString(", "),
    )
    is TapActionTarget.Type -> stringResource(R.string.tap_action_summary_type, stringResource(type.labelRes()))
    is TapActionTarget.Position -> stringResource(R.string.tap_action_summary_position, index)
}
