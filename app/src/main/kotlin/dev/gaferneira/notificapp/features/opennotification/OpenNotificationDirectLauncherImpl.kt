package dev.gaferneira.notificapp.features.opennotification

import android.content.Context
import android.content.Intent
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.core.notification.action.opennotification.OpenNotificationDirectLauncher
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidOriginalContentIntent
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import dev.gaferneira.notificapp.features.opennotification.ui.OpenNotificationActivity
import javax.inject.Inject

internal const val EXTRA_OPEN_TARGET = "open_notification_target"
internal const val EXTRA_OPEN_APP_NAME = "open_notification_app_name"
internal const val EXTRA_SKIP_IF_LOCKED = "open_notification_skip_if_locked"

internal class OpenNotificationDirectLauncherImpl @Inject constructor(
    @ApplicationContext private val context: Context,
) : OpenNotificationDirectLauncher {
    override fun launch(target: OriginalContentIntent, appName: String, lockedBehavior: LockedBehavior) {
        context.startActivity(
            Intent(context, OpenNotificationActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_OPEN_TARGET, (target as AndroidOriginalContentIntent).pendingIntent)
                .putExtra(EXTRA_OPEN_APP_NAME, appName)
                .putExtra(EXTRA_SKIP_IF_LOCKED, lockedBehavior == LockedBehavior.SKIP),
        )
    }
}
