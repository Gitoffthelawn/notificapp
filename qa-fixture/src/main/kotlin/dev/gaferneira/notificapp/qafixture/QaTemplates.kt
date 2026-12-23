package dev.gaferneira.notificapp.qafixture

import androidx.core.app.NotificationCompat
import kotlin.random.Random

/**
 * One synthetic notification per bundled Notificapp rule template (`app/src/main/assets/rules/<key>.json`).
 * Titles and texts mirror the golden samples in `RuleTemplateGoldenSamplesTest`, so the matching template fires
 * on them. The run marker is not part of the text (it would feed the extractors); it goes in the sub text.
 *
 * Some templates need context: `throttle-chatty-group` and `partner-priority-reminder` match their placeholder
 * condition values (`Group name`, `Name`) until the user edits them, and `partner-priority-reminder` only fires
 * on weekdays from 9:00 to 21:00. `silence-chats-at-night` only fires on a declared message from 22:00 to 07:00 and
 * `quiet-work-chat-after-hours` from 18:00 to 09:00 and on weekends.
 *
 * A `{code}` placeholder in a sample's text is replaced with a fresh random 6-digit code on every post (see
 * [render]), so reposting is never dropped by Notificapp's duplicate detection (same app + title + text).
 */
object QaTemplates {
    /** What the matching rule template mainly does; the fixture screen colours each button by it. */
    enum class Kind { TRACK, QUIET, ALERT, ACT }

    data class Sample(val key: String, val title: String, val text: String, val kind: Kind, val category: String? = null)

    val all: List<Sample> = listOf(
        Sample("alert-once-per-chat", "Mia", "Are you there?", Kind.QUIET),
        Sample("appointment-tracker", "Clinic", "Your appointment with Dr. Lee is on Nov 21 at 3:30 PM", Kind.TRACK),
        Sample("bank-payment-tracker", "Payment received", "Your payment of \$54.20 to Coffee House was paid on Nov 18", Kind.TRACK),
        Sample("batch-news-every-2h", "Morning Brief", "Markets open higher after earnings", Kind.QUIET),
        Sample("bill-due-today", "Billing reminder", "Your electricity bill of \$80.00 is due today", Kind.ALERT),
        Sample("copy-otp-and-dismiss", "Acme", "Your verification code is {code}. It expires in 10 minutes", Kind.ACT),
        Sample("data-usage-tracker", "Data usage", "You have used 8 GB of your 10 GB data plan (80%)", Kind.TRACK),
        Sample("delivery-updates", "Delivery update", "Tracking number: 1Z999AA10{code}", Kind.ACT),
        Sample("device-alert-sound-vibration", "Battery", "Your device is fully charged", Kind.ALERT),
        Sample("flash-verification-codes", "Acme", "Your verification code is {code}", Kind.ALERT),
        Sample("hold-until-5pm", "Weekend deals", "New offers for you", Kind.QUIET),
        Sample("large-purchase-alert", "Card alert", "Purchase of \$250.00 at Electro Store", Kind.ALERT),
        Sample("mute-promotions", "Weekend offer", "Get 40% off everything today only", Kind.QUIET),
        Sample("only-latest-update", "Your order", "Your courier is 3 stops away", Kind.QUIET),
        Sample("package-delivery-tracker", "Order 1Z999AA10123456784", "Your package was delivered to the front door", Kind.TRACK),
        Sample("partner-priority-reminder", "Name", "Can you call me when you're free?", Kind.ALERT),
        Sample("push-to-my-other-devices-with-ntfy", "Delivery update", "Your package has shipped", Kind.ACT),
        Sample("quiet-work-chat-after-hours", "Release team", "Build is green", Kind.QUIET),
        Sample("send-to-home-assistant", "Garage", "The garage door is open", Kind.ACT),
        Sample("send-to-tasker-or-macrodroid", "Order update", "Your order is ready", Kind.ACT),
        Sample("silence-chats-at-night", "Family", "Good night everyone", Kind.QUIET, NotificationCompat.CATEGORY_MESSAGE),
        Sample("silence-likes-and-follows", "Social", "anna_92 started following you.", Kind.QUIET),
        Sample("snooze-digests", "Tech Weekly", "Your weekly newsletter is here", Kind.QUIET),
        Sample("throttle-chatty-group", "Group name", "Mia: who's bringing snacks?", Kind.QUIET),
        Sample("wake-for-urgent-alerts", "Monitoring", "URGENT: server cpu above 95%", Kind.ALERT),
    )

    private const val CODE_PLACEHOLDER = "{code}"

    /** The text to post for [sample]: its `{code}` placeholder, if any, replaced by a random 6-digit code. */
    fun render(sample: Sample, random: Random = Random.Default): String = sample.text.replace(CODE_PLACEHOLDER, random.nextInt(CODE_MIN, CODE_MAX + 1).toString())

    private const val CODE_MIN = 100_000
    private const val CODE_MAX = 999_999

    fun find(key: String): Sample? = all.firstOrNull { it.key == key }
}
