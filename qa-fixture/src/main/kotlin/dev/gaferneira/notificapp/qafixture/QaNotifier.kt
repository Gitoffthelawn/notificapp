package dev.gaferneira.notificapp.qafixture

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicInteger

/**
 * Posts synthetic QA notifications on channel [CHANNEL_ID] (IMPORTANCE_DEFAULT), except the vibrating one, which uses
 * [VIBRATE_CHANNEL_ID]. Synthetic content only.
 *
 * Every posted text ends with the post-time stamp [stamp] (` · posted HH:mm:ss`, device local time), so repeated
 * posts are never identical (Notificapp drops a title+content it saw in the last 5 minutes) and the shade shows
 * when each one was generated. Every post also gets a fresh notification id, so repeated posts are separate
 * notifications (separate keys, snoozed and released independently) instead of replacing one another.
 *
 * Exact text formats (E2E tests parse/match these; `<marker>` is the run marker, `<stamp>` the post-time stamp):
 * - Bank alert:    title `QA Bank`, text `Card purchase of <currency> <amount> at <merchant>. Ref <marker><stamp>`
 *   (defaults: currency `USD`, amount `42.50`, merchant `Corner Cafe`).
 * - Control:       title `QA Weather`, text `Sunny tomorrow <marker><stamp>`.
 * - Chat alerts:   five notifications, title `QA Chat`, text `Message <n> of 5 <marker><stamp>` (n = 1..5).
 * - Reply:        title `QA Messenger`, text `Can you reply? <marker><stamp>`, a `Reply` action with a RemoteInput; status
 *   `Posted reply-able message: <text>`. [ReplyReceiver] handles the reply (see there).
 * - Buttons:      title `QA Inbox`, text `New message <marker><stamp>`, with Reply, Mark as read, and Archive;
 *   status `Posted message with buttons: <text>`. [ButtonReceiver] handles Mark as read and Archive.
 * - Template:     title and text from [QaTemplates] (one per bundled rule template; a `{code}` placeholder becomes a
 *   fresh random 6-digit code per post) followed by `<stamp>`, sub text `<marker>`;
 *   status `Posted template <key> (<marker>)<stamp>`.
 * - Grouped:      a child, then a group summary (same group `qa_group_<marker>`), both titled `QA Group` with text
 *   `Grouped message <marker><stamp>`; status `Posted grouped message: <text>`.
 * - Custom:       title and text as typed, text followed by `<stamp>`, sub text `<marker>`;
 *   status `Posted custom notification: <title> | <text><stamp>` ([CUSTOM_EMPTY] when both are blank).
 * - Vibrate:       as Custom, on the channel with a [VIBRATION_MILLIS] ms vibration; status
 *   `Posted vibrating notification: <title> | <text><stamp>`. Logs `Vibrate <marker> id=<id>`.
 * - Message:       a message of one conversation, on the vibrating channel: title is the sender, text followed by
 *   `<stamp>`, sub text `<marker>`, optional shortcut id (the conversation id); status
 *   `Posted message: <title> | <text><stamp>`. With `sameId`, every message of that sender updates one notification,
 *   as WhatsApp does. Logs `Message <marker> id=<id>`.
 * - Clear:         cancels every notification this app has posted; status `Cleared all test alerts (<marker>)`.
 * - If POST_NOTIFICATIONS is not granted nothing is posted and the status is [NOT_POSTED] (it never contains the marker).
 */
class QaNotifier(
    private val context: Context,
    private val clock: () -> LocalTime = LocalTime::now,
) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    fun ensureChannel() {
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.channel_name), NotificationManager.IMPORTANCE_DEFAULT),
        )
        manager.createNotificationChannel(
            NotificationChannel(
                VIBRATE_CHANNEL_ID,
                context.getString(R.string.vibrate_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                vibrationPattern = longArrayOf(0, VIBRATION_MILLIS)
                enableVibration(true)
            },
        )
    }

    fun postBank(
        marker: String,
        amount: String = DEFAULT_AMOUNT,
        currency: String = DEFAULT_CURRENCY,
        merchant: String = DEFAULT_MERCHANT,
    ): String {
        val text = "Card purchase of $currency $amount at $merchant. Ref $marker${stamp()}"
        if (!post("QA Bank", text)) return NOT_POSTED
        return "Posted bank alert: $text"
    }

    fun postControl(marker: String): String {
        val text = "Sunny tomorrow $marker${stamp()}"
        if (!post("QA Weather", text)) return NOT_POSTED
        return "Posted control alert: $text"
    }

    fun postChats(marker: String): String {
        val stamp = stamp()
        for (n in 1..CHAT_COUNT) {
            if (!post("QA Chat", "Message $n of $CHAT_COUNT $marker$stamp")) return NOT_POSTED
        }
        return "Posted $CHAT_COUNT chat alerts ($marker)$stamp"
    }

    /**
     * Posts one message the way WhatsApp does: a grouped child, then a group summary with the same title and text,
     * both in group `qa_group_<marker>`. Status `Posted grouped message: <text>`.
     */
    fun postGrouped(marker: String, title: String = GROUPED_TITLE, body: String = "Grouped message"): String {
        val text = "$body $marker${stamp()}"
        val group = "qa_group_$marker"
        val childId = nextId.incrementAndGet()
        val summaryId = nextId.incrementAndGet()
        if (!post(title, text, group = group, notificationId = childId)) return NOT_POSTED
        if (!post(title, text, group = group, groupSummary = true, notificationId = summaryId)) return NOT_POSTED
        android.util.Log.i("QaFixture", "Grouped $marker child=$childId summary=$summaryId")
        return "Posted grouped message: $text"
    }

    /** Posts a message with a `Reply` RemoteInput action (what Notificapp's Send reply action needs), handled by [ReplyReceiver]. */
    fun postReply(marker: String): String {
        val text = "Can you reply? $marker${stamp()}"
        if (!post(REPLY_TITLE, text, actions = { id -> addAction(replyAction(id, marker)) })) return NOT_POSTED
        return "Posted reply-able message: $text"
    }

    /** Posts a message with an ineligible Reply button followed by two tappable semantic actions. */
    fun postButtons(marker: String): String {
        val text = "New message $marker${stamp()}"
        val posted = post(BUTTONS_TITLE, text) { id ->
            addAction(replyAction(id, marker, title = BUTTONS_TITLE))
            addAction(buttonAction(id, marker, MARK_AS_READ_LABEL, NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ, id * 2))
            addAction(buttonAction(id, marker, ARCHIVE_LABEL, NotificationCompat.Action.SEMANTIC_ACTION_ARCHIVE, id * 2 + 1))
        }
        if (!posted) return NOT_POSTED
        return "Posted message with buttons: $text"
    }

    /** Updates notification [id] to `Replied: <text>`, like real messaging apps, which also stops the RemoteInput spinner. */
    fun showReplied(id: Int, text: String, title: String = REPLY_TITLE) = updateNotification(id, title, "Replied: $text")

    /** Updates notification [id] with the label of the tapped button. */
    fun showTapped(id: Int, label: String) = updateNotification(id, BUTTONS_TITLE, "Tapped: $label")

    @SuppressLint("MissingPermission") // The notification being updated was posted with the permission.
    private fun updateNotification(id: Int, title: String, text: String) {
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        manager.notify(id, notification)
    }

    /** What [postReply] will post, for the button label. */
    fun replyPreview(): String = "$REPLY_TITLE: Can you reply? <marker>$PREVIEW_STAMP (with a Reply action)"

    /** What [postButtons] will post, for the button label. */
    fun buttonsPreview(): String = "$BUTTONS_TITLE: New message <marker>$PREVIEW_STAMP (Reply, $MARK_AS_READ_LABEL, $ARCHIVE_LABEL)"

    fun postTemplate(
        key: String,
        marker: String,
    ): String {
        val sample = QaTemplates.find(key) ?: return "Unknown template: $key"
        val stamp = stamp()
        if (!post(sample.title, QaTemplates.render(sample) + stamp, subText = marker, actions = { sample.category?.let { setCategory(it) } })) return NOT_POSTED
        return "Posted template ${sample.key} ($marker)$stamp"
    }

    /**
     * Posts [title] and [text] as typed (either may be blank, not both) followed by the post-time stamp, with [marker]
     * as the sub text. Status `Posted custom notification: <title> | <text><stamp>`.
     */
    fun postCustom(
        title: String,
        text: String,
        marker: String,
    ): String {
        if (title.isBlank() && text.isBlank()) return CUSTOM_EMPTY
        val content = text.trim() + stamp()
        if (!post(title.trim(), content, subText = marker)) return NOT_POSTED
        return "Posted custom notification: ${title.trim()} | $content"
    }

    /** [postCustom] on the vibrating channel: a long alert, to check that something cuts it short. */
    fun postVibrate(
        title: String,
        text: String,
        marker: String,
    ): String {
        if (title.isBlank() && text.isBlank()) return CUSTOM_EMPTY
        val content = text.trim() + stamp()
        val id = nextId.incrementAndGet()
        if (!post(title.trim(), content, subText = marker, notificationId = id, channelId = VIBRATE_CHANNEL_ID)) return NOT_POSTED
        Log.i("QaFixture", "Vibrate $marker id=$id")
        return "Posted vibrating notification: ${title.trim()} | $content"
    }

    /** One message of the conversation [title] belongs to; see the class KDoc. */
    fun postMessage(
        title: String,
        text: String,
        marker: String,
        shortcutId: String? = null,
        sameId: Boolean = false,
    ): String {
        if (title.isBlank()) return CUSTOM_EMPTY
        val content = text.trim() + stamp()
        val id = if (sameId) senderId(title.trim()) else nextId.incrementAndGet()
        val posted = post(title.trim(), content, subText = marker, notificationId = id, channelId = VIBRATE_CHANNEL_ID) {
            setCategory(NotificationCompat.CATEGORY_MESSAGE)
            shortcutId?.let { setShortcutId(it) }
        }
        if (!posted) return NOT_POSTED
        Log.i("QaFixture", "Message $marker id=$id")
        return "Posted message: ${title.trim()} | $content"
    }

    /** Stable across process restarts, and above the range [nextId] counts in. */
    private fun senderId(title: String): Int = SENDER_ID_BASE + (title.hashCode() and Int.MAX_VALUE) % SENDER_ID_BASE

    fun scheduleOpen(title: String, text: String, marker: String, delay: String): String {
        val delayMs = delay.toLongOrNull()?.takeIf { it >= 0 } ?: return "Invalid delay_ms: $delay"
        if (!hasPermission()) return NOT_POSTED
        val now = SystemClock.uptimeMillis()
        val accepted = openHandler.postAtTime(
            {
                val posted = post(title, "$text $marker${stamp()}", subText = marker) { id ->
                    // Distinct data per marker: extras are ignored when Android looks for an existing task to resume.
                    val intent = Intent(context, OpenedActivity::class.java)
                        .setData(Uri.fromParts("qa-open", marker, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        .putExtra(MainActivity.EXTRA_MARKER, marker)
                    setContentIntent(PendingIntent.getActivity(context, id, intent, PendingIntent.FLAG_IMMUTABLE))
                }
                Log.i("QaFixture", "Open notification ($marker) posted=$posted")
            },
            openPostToken,
            now + delayMs.coerceAtMost(Long.MAX_VALUE - now),
        )
        return if (accepted) "Scheduled open notification ($marker)" else "Could not schedule open notification"
    }

    /** What [postBank] (with default values) will post, for the button label. */
    fun bankPreview(): String = "QA Bank: Card purchase of $DEFAULT_CURRENCY $DEFAULT_AMOUNT at $DEFAULT_MERCHANT. Ref <marker>$PREVIEW_STAMP"

    /** What [postGrouped] will post, for the button label. */
    fun groupedPreview(): String = "$GROUPED_TITLE: Grouped message <marker>$PREVIEW_STAMP (message + group summary, like WhatsApp)"

    /** What [postChats] will post, for the button label. */
    fun chatsPreview(): String = "$CHAT_COUNT× QA Chat: Message 1…$CHAT_COUNT of $CHAT_COUNT <marker>$PREVIEW_STAMP"

    /** What [postTemplate] will post for [sample], for the button label. */
    fun templatePreview(sample: QaTemplates.Sample): String = "${sample.title}: ${sample.text.replace("{code}", "<6-digit code>")}$PREVIEW_STAMP"

    fun clear(marker: String): String {
        openHandler.removeCallbacksAndMessages(openPostToken)
        manager.cancelAll()
        return "Cleared all test alerts ($marker)"
    }

    /** ` · posted HH:mm:ss`: makes each post's content unique and shows when it was generated. */
    private fun stamp(): String = " · posted " + clock().format(STAMP_FORMAT)

    @SuppressLint("MissingPermission") // Checked via hasPermission() below.
    private fun post(
        title: String,
        text: String,
        subText: String? = null,
        group: String? = null,
        groupSummary: Boolean = false,
        notificationId: Int? = null,
        channelId: String = CHANNEL_ID,
        actions: NotificationCompat.Builder.(Int) -> Unit = {},
    ): Boolean {
        ensureChannel()
        if (!hasPermission()) return false
        val id = notificationId ?: nextId.incrementAndGet()
        val notification =
            NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .apply { subText?.let { setSubText(it) } }
                .apply { group?.let { setGroup(it) } }
                .setGroupSummary(groupSummary)
                .apply { actions(id) }
                .build()
        manager.notify(id, notification)
        return true
    }

    /** `Reply` action: a RemoteInput delivered to [ReplyReceiver] through a mutable PendingIntent (the system fills in the text). */
    private fun replyAction(id: Int, marker: String, title: String = REPLY_TITLE): NotificationCompat.Action {
        val intent = Intent(context, ReplyReceiver::class.java)
            .putExtra(ReplyReceiver.EXTRA_ID, id)
            .putExtra(ReplyReceiver.EXTRA_MARKER, marker)
            .putExtra(ReplyReceiver.EXTRA_TITLE, title)
        val pending = PendingIntent.getBroadcast(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val input = RemoteInput.Builder(ReplyReceiver.KEY_TEXT).setLabel("Reply").build()
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_send, "Reply", pending)
            .addRemoteInput(input)
            .build()
    }

    private fun buttonAction(
        id: Int,
        marker: String,
        label: String,
        semanticAction: Int,
        requestCode: Int,
    ): NotificationCompat.Action {
        val intent = Intent(context, ButtonReceiver::class.java)
            .putExtra(ButtonReceiver.EXTRA_ID, id)
            .putExtra(ButtonReceiver.EXTRA_MARKER, marker)
            .putExtra(ButtonReceiver.EXTRA_LABEL, label)
        val pending = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(android.R.drawable.ic_menu_manage, label, pending)
            .setSemanticAction(semanticAction)
            .build()
    }

    private fun hasPermission(): Boolean = android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

    companion object {
        private val openHandler = Handler(Looper.getMainLooper())
        private val openPostToken = Any()
        const val NOT_POSTED = "Not posted: POST_NOTIFICATIONS not granted"
        const val CUSTOM_EMPTY = "Not posted: enter a title or text"
        const val CHANNEL_ID = "qa_fixture_alerts"
        const val VIBRATE_CHANNEL_ID = "qa_fixture_vibrate"
        private const val VIBRATION_MILLIS = 3_000L
        private const val SENDER_ID_BASE = 2_000_000
        const val CHAT_COUNT = 5
        const val GROUPED_TITLE = "QA Group"
        const val REPLY_TITLE = "QA Messenger"
        const val DEFAULT_AMOUNT = "42.50"
        const val DEFAULT_CURRENCY = "USD"
        const val DEFAULT_MERCHANT = "Corner Cafe"

        private const val BUTTONS_TITLE = "QA Inbox"
        private const val MARK_AS_READ_LABEL = "Mark as read"
        private const val ARCHIVE_LABEL = "Archive"
        private const val PREVIEW_STAMP = " · posted <time>"
        private val STAMP_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

        // Seeded from the clock so ids stay fresh across process restarts too (a reused id would replace, or update
        // a snoozed copy of, an earlier fixture notification instead of posting a new one).
        private val nextId = AtomicInteger((System.currentTimeMillis() / 1000 % 1_000_000).toInt())
    }
}
