package dev.gaferneira.notificapp.core.notification.action

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

fun interface BroadcastSender {
    fun send(intent: Intent)
}

class AndroidBroadcastSender @Inject constructor(@param:ApplicationContext private val context: Context) : BroadcastSender {
    override fun send(intent: Intent) = context.sendBroadcast(intent)
}

fun interface BroadcastTargetLookup {
    /** Label of an installed, visible package, or null if Android cannot find it. */
    fun appLabel(packageName: String): String?
}

/**
 * Named integrations are visible through manifest package queries. A custom package with a launcher
 * activity is visible through the existing launcher query. Android may hide other custom packages
 * from this lookup even when installed.
 */
class AndroidBroadcastTargetLookup @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : BroadcastTargetLookup {
    override fun appLabel(packageName: String): String? {
        val manager = context.packageManager
        return try {
            val info = manager.getApplicationInfo(packageName, 0)
            manager.getApplicationLabel(info).toString().ifBlank { packageName }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }
}
