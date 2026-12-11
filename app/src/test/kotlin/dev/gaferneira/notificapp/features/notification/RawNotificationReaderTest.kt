package dev.gaferneira.notificapp.features.notification

import android.app.Notification
import android.content.Context
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RawNotificationReaderTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Suppress("DEPRECATION") // the only public constructor taking a Notification; the score argument is unused
    private fun sbn(notification: Notification) = StatusBarNotification(
        "com.whatsapp",
        "com.whatsapp",
        1,
        null,
        Process.myUid(),
        0,
        0,
        notification,
        Process.myUserHandle(),
        1_000L,
    )

    private fun message(groupSummary: Boolean): Notification = Notification.Builder(context, "chat")
        .setContentTitle("Malin")
        .setContentText("See you at 5")
        .setGroup("group_key_messages")
        .setGroupSummary(groupSummary)
        .build()

    @Test
    fun `a group summary is read as a group summary`() {
        sbn(message(groupSummary = true)).toRawData().isGroupSummary shouldBe true
    }

    @Test
    fun `a grouped message that is not the summary is not read as a group summary`() {
        sbn(message(groupSummary = false)).toRawData().isGroupSummary shouldBe false
    }
}
