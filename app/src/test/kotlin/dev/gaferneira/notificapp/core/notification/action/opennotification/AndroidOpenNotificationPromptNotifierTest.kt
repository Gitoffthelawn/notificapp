package dev.gaferneira.notificapp.core.notification.action.opennotification

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.core.notification.action.quickactions.AndroidOriginalContentIntent
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class AndroidOpenNotificationPromptNotifierTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val notifier = AndroidOpenNotificationPromptNotifier(
        context,
        object : OpenNotificationCapability {
            override fun canOpenDirectly() = false
            override fun canPrompt() = true
        },
    )
    private val target = AndroidOriginalContentIntent(
        PendingIntent.getActivity(context, 0, Intent(Intent.ACTION_VIEW), PendingIntent.FLAG_IMMUTABLE),
    )

    private val tags get() = manager.activeNotifications.map { it.tag }

    private fun post(sbnKey: String, kind: OpenAlertKind) = notifier.post(sbnKey, "Bank", "title", target, kind)

    @Test
    fun `each destination has its own alert and cancel removes all of them`() {
        post("key", OpenAlertKind.Notification)
        post("key", OpenAlertKind.App("com.example.auth"))
        post("key", OpenAlertKind.App("com.example.maps"))

        tags shouldContainExactlyInAnyOrder listOf(
            "open_notification:key",
            "open_app:com.example.auth:key",
            "open_app:com.example.maps:key",
        )

        notifier.cancel("key")

        tags.size shouldBe 0
    }

    @Test
    fun `cancel keeps the alerts of notifications whose key only overlaps`() {
        val app = OpenAlertKind.App("com.example.auth")
        listOf("0|pkg|1|a:key", "key", "key2", "akey").forEach { post(it, app) }

        notifier.cancel("key")

        tags shouldContainExactlyInAnyOrder listOf(
            "open_app:com.example.auth:0|pkg|1|a:key",
            "open_app:com.example.auth:key2",
            "open_app:com.example.auth:akey",
        )
    }
}
