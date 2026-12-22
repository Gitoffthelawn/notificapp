package dev.gaferneira.notificapp.features.notificationdetail.ui.components

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.designsystem.theme.NotificappTheme
import dev.gaferneira.notificapp.domain.model.ActionOutcome
import dev.gaferneira.notificapp.domain.model.ActionType

/** Visible outcome wording. */
@StringRes
internal fun ActionOutcome.labelRes(type: ActionType): Int = when (this) {
    ActionOutcome.SUCCESS -> when (type) {
        ActionType.SEND_WEBHOOK -> R.string.notification_detail_outcome_accepted
        ActionType.OPEN_NOTIFICATION, ActionType.OPEN_APP -> R.string.open_notification_outcome_requested
        else -> R.string.notification_detail_outcome_success
    }
    ActionOutcome.FAILED -> R.string.notification_detail_outcome_failed
    ActionOutcome.SKIPPED -> R.string.notification_detail_outcome_skipped
    ActionOutcome.SUPPRESSED -> R.string.notification_detail_outcome_suppressed
}

internal fun ActionOutcome.icon(): ImageVector = when (this) {
    ActionOutcome.SUCCESS -> Icons.Default.CheckCircle
    ActionOutcome.FAILED -> Icons.Default.Error
    ActionOutcome.SKIPPED -> Icons.Default.SkipNext
    ActionOutcome.SUPPRESSED -> Icons.Default.Block
}

/** Tint of an action's icon: green when it worked, red when it failed, muted otherwise (also a dry run's `null`). */
@Composable
internal fun ActionOutcome?.tint(): Color = when (this) {
    ActionOutcome.SUCCESS -> NotificappTheme.tokens.colors.success
    ActionOutcome.FAILED -> MaterialTheme.colorScheme.error
    else -> NotificappTheme.tokens.colors.textSecondary
}
