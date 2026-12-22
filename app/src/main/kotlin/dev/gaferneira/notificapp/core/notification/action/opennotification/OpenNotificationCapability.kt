package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.core.notification.action.canPostToChannel
import javax.inject.Inject

interface OpenNotificationCapability {
    fun canOpenDirectly(): Boolean
    fun canPrompt(): Boolean
}

internal const val OPEN_NOTIFICATION_CHANNEL = "open_notifications"
internal const val OPEN_NOTIFICATION_TIMEOUT_MS = 60_000L

internal class AndroidOpenNotificationCapability @Inject constructor(
    @ApplicationContext private val context: Context,
) : OpenNotificationCapability {
    private val manager = NotificationManagerCompat.from(context)

    override fun canOpenDirectly(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || Settings.canDrawOverlays(context)

    override fun canPrompt(): Boolean = manager.canPostToChannel(context, OPEN_NOTIFICATION_CHANNEL)
}

enum class OpenNotificationAvailability { AUTOMATIC, ALERT, BLOCKED }

fun OpenNotificationCapability.availability(): OpenNotificationAvailability = when {
    canOpenDirectly() -> OpenNotificationAvailability.AUTOMATIC
    canPrompt() -> OpenNotificationAvailability.ALERT
    else -> OpenNotificationAvailability.BLOCKED
}
