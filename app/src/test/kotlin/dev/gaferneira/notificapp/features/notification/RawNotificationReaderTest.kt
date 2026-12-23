package dev.gaferneira.notificapp.features.notification

import android.app.Application
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.test.core.app.ApplicationProvider
import dev.gaferneira.notificapp.domain.model.ButtonSemanticType
import dev.gaferneira.notificapp.domain.model.NotificationButton
import io.kotest.matchers.shouldBe
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
// Plain Application: the real one starts background database work that races Robolectric between SDKs.
@Config(sdk = [36], application = Application::class)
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

    @Test
    fun `the declared category is read`() {
        val notification = Notification.Builder(context, "chat").setCategory(Notification.CATEGORY_MESSAGE).build()

        sbn(notification).toRawData().category shouldBe Notification.CATEGORY_MESSAGE
    }

    @Test
    fun `a notification without a category has none`() {
        sbn(message(groupSummary = false)).toRawData().category shouldBe null
    }

    @Test
    fun `button capture keeps eligible actions in platform order`() {
        val archive = action("Archive").setSemanticAction(Notification.Action.SEMANTIC_ACTION_ARCHIVE).build()
        val freeForm = action("Reply").addRemoteInput(
            RemoteInput.Builder("reply").setChoices(arrayOf("Yes")).build(),
        ).build()
        val noChoices = action("Input without choices").addRemoteInput(
            RemoteInput.Builder("empty").setAllowFreeFormInput(false).build(),
        ).build()
        val choices = action("Choose").addRemoteInput(
            RemoteInput.Builder("choice").setAllowFreeFormInput(false).setChoices(arrayOf("Yes")).build(),
        ).build()
        val dataOnly = action("Attach image").addRemoteInput(
            RemoteInput.Builder("image").setAllowFreeFormInput(false).setAllowDataType("image/png", true).build(),
        ).build()
        val markAsRead = action("Mark as read").setSemanticAction(Notification.Action.SEMANTIC_ACTION_MARK_AS_READ).build()
        val notification = Notification.Builder(context, "chat")
            .addAction(archive)
            .addAction(freeForm)
            .addAction(noChoices)
            .addAction(contextualAction("Smart action"))
            .addAction(action(" ").build())
            .addAction(choices)
            .addAction(dataOnly)
            .addAction(markAsRead)
            .build()

        val buttons = sbn(notification).toRawData().actionButtons

        buttons shouldBe listOf(
            NotificationButton("Archive", ButtonSemanticType.ARCHIVE),
            NotificationButton("Mark as read", ButtonSemanticType.MARK_AS_READ),
        )
    }

    @Test
    @Config(sdk = [31])
    fun `button capture excludes activity intents on Android 12`() {
        sbn(notificationWithActivityButton()).toRawData().actionButtons shouldBe emptyList()
    }

    @Test
    @Config(sdk = [30])
    fun `button capture keeps activity intents before Android 12`() {
        sbn(notificationWithActivityButton()).toRawData().actionButtons shouldBe listOf(NotificationButton("Open", null))
    }

    @Test
    @Config(sdk = [26])
    fun `button capture works before Android exposes semantic actions`() {
        val notification = Notification.Builder(context, "chat").addAction(action("Open").build()).build()

        sbn(notification).toRawData().actionButtons shouldBe listOf(NotificationButton("Open", null))
    }

    private fun notificationWithActivityButton(): Notification {
        val intent = Intent("test.action.OPEN").setPackage(context.packageName)
        val pendingIntent = PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        val open = Notification.Action.Builder(null, "Open", pendingIntent).build()
        return Notification.Builder(context, "chat").addAction(open).build()
    }

    /** The platform rejects a contextual action without an icon. */
    private fun contextualAction(label: String): Notification.Action {
        val intent = PendingIntent.getBroadcast(context, 0, Intent("test.action.BUTTON"), PendingIntent.FLAG_IMMUTABLE)
        val icon = Icon.createWithResource(context, android.R.drawable.ic_menu_send)
        return Notification.Action.Builder(icon, label, intent).setContextual(true).build()
    }

    private fun action(label: String): Notification.Action.Builder {
        val intent = PendingIntent.getBroadcast(context, 0, Intent("test.action.BUTTON"), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(null, label, intent)
    }
}
