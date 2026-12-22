package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidOriginalContentIntent
import io.kotest.matchers.shouldBe
import io.kotest.matchers.types.shouldBeInstanceOf
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidAppLaunchTargetsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val targets = AndroidAppLaunchTargets(context)

    @Test
    fun `an app with a launcher activity resolves to an immutable activity intent`() {
        val component = ComponentName("com.example.auth", "com.example.auth.Main")
        val packageManager = shadowOf(context.packageManager)
        packageManager.addActivityIfNotPresent(component)
        packageManager.addIntentFilterForActivity(
            component,
            IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) },
        )

        targets.canLaunch("com.example.auth") shouldBe true
        val pendingIntent = targets.target("com.example.auth").shouldBeInstanceOf<AndroidOriginalContentIntent>().pendingIntent
        (shadowOf(pendingIntent).flags and PendingIntent.FLAG_IMMUTABLE) shouldBe PendingIntent.FLAG_IMMUTABLE
        shadowOf(pendingIntent).savedIntent.component shouldBe component
    }

    @Test
    fun `a missing app has no target`() {
        targets.canLaunch("com.example.missing") shouldBe false
        targets.target("com.example.missing") shouldBe null
    }
}
