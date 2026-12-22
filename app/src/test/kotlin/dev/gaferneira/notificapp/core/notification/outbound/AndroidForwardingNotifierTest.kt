package dev.gaferneira.notificapp.core.notification.outbound

import android.Manifest
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.testutil.createTestRule
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class AndroidForwardingNotifierTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val manager = application.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val notifier = AndroidForwardingNotifier(application)

    @Test
    fun `missing notification permission prevents both safeguard posts`() {
        shadowOf(application).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifier.show(2, 12)
        notifier.post(createTestRule(), "Hook") shouldBe false

        manager.activeNotifications.size shouldBe 0
    }

    @Test
    fun `indicator is ongoing at minimum importance and can be canceled`() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)

        notifier.show(2, 12)

        val notification = manager.activeNotifications.single().notification
        manager.getNotificationChannel(notification.channelId).importance shouldBe NotificationManager.IMPORTANCE_MIN
        (notification.flags and Notification.FLAG_ONGOING_EVENT) shouldBe Notification.FLAG_ONGOING_EVENT
        notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString() shouldBe "2 rules · 12 sent today"

        notifier.cancel()
        manager.activeNotifications.size shouldBe 0
    }

    @Test
    fun `each notification tap retains its own Rules destination`() {
        shadowOf(application).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val first = createTestRule(id = "first")
        val second = createTestRule(id = "second")

        notifier.show(2, 0)
        notifier.post(first, "Hook") shouldBe true
        notifier.post(second, "Hook") shouldBe true

        val targets = manager.activeNotifications.associate { posted ->
            val intent = shadowOf(posted.notification.contentIntent).savedIntent
            intent.action shouldBe AndroidForwardingNotifier.ACTION_OPEN_FORWARDING_RULES
            posted.tag to intent.getStringExtra(AndroidForwardingNotifier.EXTRA_OUTBOUND_RULE_ID)
        }
        targets shouldBe mapOf(
            AndroidForwardingNotifier.FORWARDING_CHANNEL_ID to null,
            "outbound_review:first" to first.id,
            "outbound_review:second" to second.id,
        )
    }
}
