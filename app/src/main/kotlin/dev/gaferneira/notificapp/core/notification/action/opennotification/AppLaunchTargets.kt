package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.app.PendingIntent
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidOriginalContentIntent
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import javax.inject.Inject

/** The launcher activity of an installed app, resolved at the time of the call. */
interface AppLaunchTargets {
    /** False when the app is missing or has no launcher activity. */
    fun canLaunch(packageName: String): Boolean

    /** Null when the app is missing or has no launcher activity. */
    fun target(packageName: String): OriginalContentIntent?
}

internal class AndroidAppLaunchTargets @Inject constructor(
    @ApplicationContext private val context: Context,
) : AppLaunchTargets {
    override fun canLaunch(packageName: String): Boolean = context.packageManager.getLaunchIntentForPackage(packageName) != null

    override fun target(packageName: String): OriginalContentIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return null
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return AndroidOriginalContentIntent(PendingIntent.getActivity(context, 0, intent, flags))
    }
}
