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

/** What an alert opens. It decides the tag, so one notification carries its own alert per destination. */
sealed interface OpenAlertKind {
    data object Notification : OpenAlertKind

    data class App(val packageName: String) : OpenAlertKind
}

private const val NOTIFICATION_TAG_PREFIX = "open_notification:"
private const val APP_TAG_PREFIX = "open_app:"

interface OpenNotificationPromptNotifier {
    fun post(sbnKey: String, appName: String, sourceTitle: String?, target: OriginalContentIntent, kind: OpenAlertKind): Boolean

    /** Cancels every alert posted for the notification, whatever it opens. */
    fun cancel(sbnKey: String)
}

internal class AndroidOpenNotificationPromptNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
    private val capability: OpenNotificationCapability,
) : OpenNotificationPromptNotifier {
    private val manager = NotificationManagerCompat.from(context)

    @SuppressLint("MissingPermission") // canPrompt checks permission and notification settings.
    override fun post(sbnKey: String, appName: String, sourceTitle: String?, target: OriginalContentIntent, kind: OpenAlertKind): Boolean {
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

        manager.notify(tag(kind, sbnKey), 0, notification)
        return true
    }

    override fun cancel(sbnKey: String) {
        manager.cancel(tag(OpenAlertKind.Notification, sbnKey), 0)
        // App alerts are tagged "open_app:<package>:<sbnKey>". Packages have no ':', so the key is compared whole.
        context.getSystemService(NotificationManager::class.java).activeNotifications
            .mapNotNull { it.tag }
            .filter { it.startsWith(APP_TAG_PREFIX) && it.removePrefix(APP_TAG_PREFIX).substringAfter(':') == sbnKey }
            .forEach { manager.cancel(it, 0) }
    }

    private fun builder(title: String) = NotificationCompat.Builder(context, OPEN_NOTIFICATION_CHANNEL)
        .setSmallIcon(R.drawable.ic_notificapp_glyph)
        .setContentTitle(title)

    private fun tag(kind: OpenAlertKind, sbnKey: String) = when (kind) {
        OpenAlertKind.Notification -> "$NOTIFICATION_TAG_PREFIX$sbnKey"
        is OpenAlertKind.App -> "$APP_TAG_PREFIX${kind.packageName}:$sbnKey"
    }
}
