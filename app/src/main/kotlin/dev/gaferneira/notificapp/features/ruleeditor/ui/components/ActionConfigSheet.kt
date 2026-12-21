package dev.gaferneira.notificapp.features.ruleeditor.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.component.SheetAction
import dev.gaferneira.notificapp.core.designsystem.component.SheetScaffold

/**
 * Shared chrome of the type-scoped action configuration sheets (snooze, alarm, flash, extract
 * data): a modal sheet around a [SheetScaffold] with the title, the optional [description] under
 * it, the scrolling [content] and sticky Cancel / confirm buttons. Each type has its own sheet
 * composable that owns its state and validation.
 *
 * Pass a null [onConfirm] to render the confirm button disabled (e.g. while the sheet's input is
 * incomplete).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionConfigSheet(
    modifier: Modifier = Modifier,
    title: String,
    confirmLabel: String,
    onConfirm: (() -> Unit)?,
    onDismiss: () -> Unit,
    description: String? = null,
    confirmModifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        modifier = modifier.statusBarsPadding(),
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        SheetScaffold(
            title = title,
            subtitle = description,
            primaryAction = SheetAction(
                label = confirmLabel,
                onClick = { onConfirm?.invoke() },
                enabled = onConfirm != null,
                modifier = confirmModifier,
            ),
            secondaryAction = SheetAction(
                label = stringResource(R.string.rule_editor_action_cancel),
                onClick = onDismiss,
            ),
            content = content,
        )
    }
}

/** Confirm-button label for an add vs. edit flow. */
@Composable
internal fun confirmLabelFor(isEdit: Boolean): String = stringResource(if (isEdit) R.string.rule_editor_action_update else R.string.rule_editor_action_add_action)
