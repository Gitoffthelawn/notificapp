package dev.gaferneira.notificapp.core.ui.security

import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.fragment.app.FragmentActivity
import timber.log.Timber

/** Owns one prompt for this screen. Leaving the composition cancels its pending authorization. */
@Composable
fun rememberDeviceCredentialPrompt(onResult: (Boolean) -> Unit): (String, String) -> Unit {
    val result = rememberUpdatedState(onResult)
    val activity = LocalActivity.current as? FragmentActivity
    val launcher = remember(activity) { DeviceCredentialLauncher(activity) { result.value(it) } }
    DisposableEffect(launcher) {
        onDispose { launcher.cancel() }
    }
    return launcher::launch
}

private class DeviceCredentialLauncher(
    private val activity: FragmentActivity?,
    private val onResult: (Boolean) -> Unit,
) {
    private var prompt: BiometricPrompt? = null

    fun launch(title: String, subtitle: String) {
        if (prompt != null) return
        if (activity == null || activity.supportFragmentManager.isStateSaved) {
            onResult(false)
            return
        }
        // Creating a BiometricPrompt replaces the activity's callback. Register it only for a request.
        val request = BiometricPrompt(
            activity,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(authResult: BiometricPrompt.AuthenticationResult) = finish(true)

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = finish(false)
            },
        )
        prompt = request
        val biometric = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) BIOMETRIC_STRONG else BIOMETRIC_WEAK
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(biometric or DEVICE_CREDENTIAL)
            .build()
        runCatching { request.authenticate(info) }
            .onFailure {
                Timber.w(it, "Could not launch device authentication")
                finish(false)
            }
    }

    fun cancel() {
        val current = prompt ?: return
        finish(false)
        current.cancelAuthentication()
    }

    private fun finish(granted: Boolean) {
        if (prompt == null) return
        prompt = null
        onResult(granted)
    }
}
