package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidOriginalContentIntent
import dev.gaferneira.notificapp.core.notification.action.quickactions.OriginalContentIntent
import dev.gaferneira.notificapp.domain.model.LockedBehavior
import javax.inject.Inject

internal interface OpenNotificationPlatform {
    fun isActivity(target: OriginalContentIntent): Boolean

    /** True when locked, and also while the screen is off with a secure lock: Android may still be locking. */
    fun isLockedOrLocking(): Boolean
    fun send(target: OriginalContentIntent)
}

internal class AndroidOpenNotificationPlatform @Inject constructor(
    @ApplicationContext context: Context,
) : OpenNotificationPlatform {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)

    override fun isActivity(target: OriginalContentIntent): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || (target as AndroidOriginalContentIntent).pendingIntent.isActivity

    override fun isLockedOrLocking(): Boolean = keyguard.isDeviceLocked || (keyguard.isDeviceSecure && !power.isInteractive)

    override fun send(target: OriginalContentIntent) = (target as AndroidOriginalContentIntent).pendingIntent.send()
}

/** Hand the original target off to the focused activity that can open it, which checks the lock again. */
internal fun interface OpenNotificationDirectLauncher {
    fun launch(target: OriginalContentIntent, appName: String, lockedBehavior: LockedBehavior)
}
