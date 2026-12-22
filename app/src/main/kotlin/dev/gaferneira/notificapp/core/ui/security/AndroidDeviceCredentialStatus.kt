package dev.gaferneira.notificapp.core.ui.security

import android.app.KeyguardManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.gaferneira.notificapp.domain.DeviceCredentialStatus
import javax.inject.Inject

class AndroidDeviceCredentialStatus @Inject constructor(
    @ApplicationContext context: Context,
) : DeviceCredentialStatus {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    override fun isDeviceSecure(): Boolean = keyguard.isDeviceSecure
}
