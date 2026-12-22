package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.app.KeyguardManager
import android.content.Context
import android.os.PowerManager
import androidx.test.core.app.ApplicationProvider
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidOpenNotificationPlatformTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val keyguard = shadowOf(context.getSystemService(KeyguardManager::class.java))
    private val power = shadowOf(context.getSystemService(PowerManager::class.java))
    private val platform = AndroidOpenNotificationPlatform(context)

    private fun state(locked: Boolean, secure: Boolean, screenOn: Boolean) {
        keyguard.setIsDeviceLocked(locked)
        keyguard.setIsDeviceSecure(secure)
        power.setIsInteractive(screenOn)
    }

    @Test
    fun `a locked device counts as locked with the screen on`() {
        state(locked = true, secure = true, screenOn = true)

        platform.isLockedOrLocking() shouldBe true
    }

    @Test
    fun `a secure device with the screen off counts as locked before the lock engages`() {
        state(locked = false, secure = true, screenOn = false)

        platform.isLockedOrLocking() shouldBe true
    }

    @Test
    fun `an unlocked device in use is not locked`() {
        state(locked = false, secure = true, screenOn = true)

        platform.isLockedOrLocking() shouldBe false
    }

    @Test
    fun `a device without a secure lock is not locked with the screen off`() {
        state(locked = false, secure = false, screenOn = false)

        platform.isLockedOrLocking() shouldBe false
    }
}
