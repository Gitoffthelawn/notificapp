package dev.gaferneira.notificapp.core.notification.action

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

internal fun NotificationManagerCompat.canPostToChannel(context: Context, channelId: String): Boolean {
    val hasPermission = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return hasPermission && areNotificationsEnabled() && getNotificationChannel(channelId)?.importance != NotificationManager.IMPORTANCE_NONE
}
