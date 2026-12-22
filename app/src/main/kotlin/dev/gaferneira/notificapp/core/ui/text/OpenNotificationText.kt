package dev.gaferneira.notificapp.core.ui.text

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.domain.model.LockedBehavior

@Composable
internal fun LockedBehavior.summaryText(): String = stringResource(
    when (this) {
        LockedBehavior.ASK -> R.string.open_notification_summary_ask
        LockedBehavior.SKIP -> R.string.open_notification_summary_skip
    },
)

@Composable
internal fun LockedBehavior.openNotificationActionText(): String = stringResource(
    R.string.open_notification_action_summary,
    stringResource(R.string.action_type_open_notification_label),
    summaryText(),
)

/** "Open Maps (Asks you to unlock if locked)", or without the lock option when [behavior] is null; null without an app. */
@Composable
internal fun openAppActionText(appName: String?, behavior: LockedBehavior?): String? {
    if (appName == null) return null
    val action = stringResource(R.string.open_app_action_name, appName)
    return behavior?.let { stringResource(R.string.open_notification_action_summary, action, it.summaryText()) } ?: action
}
