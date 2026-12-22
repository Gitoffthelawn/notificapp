package dev.gaferneira.notificapp.core.designsystem.component

import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import dev.gaferneira.notificapp.R

/**
 * Click behavior of a list row that a long press selects: names the long press for TalkBack and, in multi-select
 * mode ([selected] not null), announces whether the row is selected.
 */
@Composable
fun Modifier.selectableListRow(selected: Boolean?, onClick: () -> Unit, onLongClick: (() -> Unit)?): Modifier = combinedClickable(
    role = Role.Button,
    onLongClickLabel = onLongClick?.let { stringResource(R.string.list_row_select_action) },
    onLongClick = onLongClick,
    onClick = onClick,
).semantics { selected?.let { this.selected = it } }
