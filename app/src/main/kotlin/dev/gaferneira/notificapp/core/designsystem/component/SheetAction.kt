package dev.gaferneira.notificapp.core.designsystem.component

import androidx.compose.ui.Modifier

/** One button of a [SheetScaffold]'s sticky action row; [label] is already localized. */
data class SheetAction(
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val modifier: Modifier = Modifier,
)
