package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidOriginalContentIntent
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import javax.inject.Inject

interface OpenNotificationPromptNotifier {
    fun post(sbnKey: String, appName: String, sourceTitle: String?, target: OriginalContentIntent): Boolean
    fun cancel(sbnKey: String)
}

internal class AndroidOpenNotificationPromptNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capability: OpenNotificationCapability,
) : OpenNotificationPromptNotifier {
    private val manager = NotificationManagerCompat.from(context)

    @SuppressLint("MissingPermission") // canPrompt checks permission and notification settings.
    override fun post(sbnKey: String, appName: String, sourceTitle: String?, target: OriginalContentIntent): Boolean {
        manager.createNotificationChannel(
            NotificationChannel(
                OPEN_NOTIFICATION_CHANNEL,
                context.getString(R.string.open_notification_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        if (!capability.canPrompt()) return false

        val title = context.getString(R.string.open_notification_prompt, appName)
        val notification = builder(title)
            .setContentText(sourceTitle)
            .setContentIntent((target as AndroidOriginalContentIntent).pendingIntent)
            .setAutoCancel(true)
            .setTimeoutAfter(OPEN_NOTIFICATION_TIMEOUT_MS)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(builder(title).build())
            .build()

        manager.notify(tag(sbnKey), 0, notification)
        return true
    }

    override fun cancel(sbnKey: String) = manager.cancel(tag(sbnKey), 0)

    private fun builder(title: String) = NotificationCompat.Builder(context, OPEN_NOTIFICATION_CHANNEL)
        .setSmallIcon(R.drawable.ic_notificapp_glyph)
        .setContentTitle(title)

    private fun tag(sbnKey: String) = "open_notification:$sbnKey"
}
