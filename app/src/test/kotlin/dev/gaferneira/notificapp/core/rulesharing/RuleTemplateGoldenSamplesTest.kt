package dev.gaferneira.notificapp.core.rulesharing

import dev.gaferneira.notificapp.core.extraction.RuleEngine
import dev.gaferneira.notificapp.core.rulesharing.RuleJsonCodec.withFreshIdentityForImport
import dev.gaferneira.notificapp.domain.model.saveDataFields
import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.matchers.collections.shouldContainAll
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.MethodSource
import java.time.LocalDateTime

/**
 * Golden samples for every bundled rule template: realistic synthetic notifications that must
 * match (with exact extracted values) and near-misses that must not, all run through [RuleEngine]
 * exactly as the editor loads a template (fresh ids). A guard test fails when a template ships
 * without at least one matching and one non-matching sample.
 *
 * Inputs are deterministic: [THURSDAY_MORNING] is the reference clock (2026-11-19, a Thursday),
 * and no bundled template targets specific apps, so the package name is irrelevant.
 */
class RuleTemplateGoldenSamplesTest {

    /** [expected] is the extracted values by field name when the rule must match, or null when it must not. */
    data class Sample(
        val template: String,
        val label: String,
        val title: String,
        val content: String,
        val expected: Map<String, String>?,
        val now: LocalDateTime = THURSDAY_MORNING,
        val category: String? = null,
    ) {
        override fun toString() = "$template: $label"
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("samples")
    fun `template behaves as the golden sample expects`(sample: Sample) {
        val rule = RuleJsonCodec.decode(readTemplateAsset(sample.template)).getOrThrow().single().rule.withFreshIdentityForImport()
        val notification = createTestNotification(title = sample.title, content = sample.content).copy(category = sample.category)

        val match = RuleEngine().evaluate(notification, listOf(rule), sample.now).singleOrNull()
        val extracted = match?.let { m -> rule.saveDataFields().mapNotNull { f -> m.extractedData[f.id]?.let { f.name to it } }.toMap() }

        extracted shouldBe sample.expected
    }

    @Test
    fun `every bundled template has at least one matching and one non-matching sample`() {
        RuleTemplates.all.forEach { template ->
            val own = samples.filter { it.template == template.assetFileName }

            (own.any { it.expected != null }) shouldBe true
            if (template.assetFileName !in MATCH_ALL_TEMPLATES) (own.any { it.expected == null }) shouldBe true
        }
    }

    @Test
    fun `no sample references a template that does not exist`() {
        val known = RuleTemplates.all.map { it.assetFileName }

        known shouldContainAll samples.map { it.template }.distinct()
    }

    private fun readTemplateAsset(assetFileName: String): String {
        val resource = checkNotNull(javaClass.classLoader?.getResourceAsStream("rules/$assetFileName")) {
            "Template asset not found on classpath: rules/$assetFileName"
        }
        return resource.bufferedReader().use { it.readText() }
    }

    companion object {
        private val THURSDAY_MORNING = LocalDateTime.of(2026, 11, 19, 10, 0)
        private val THURSDAY_NIGHT = LocalDateTime.of(2026, 11, 19, 22, 30)
        private val SATURDAY_MORNING = LocalDateTime.of(2026, 11, 21, 10, 0)

        /** Templates with no conditions: they apply to every notification of the chosen apps, so no near-miss exists. */
        private val MATCH_ALL_TEMPLATES = setOf(
            "batch-news-every-2h.json",
            "only-latest-update.json",
            "forward-to-another-device.json",
            "send-to-tasker-or-macrodroid.json",
            "push-to-my-other-devices-with-ntfy.json",
            "send-to-home-assistant.json",
            "alert-once-per-chat.json",
        )

        private val none = emptyMap<String, String>()

        private fun at(hour: Int, minute: Int) = LocalDateTime.of(2026, 11, 19, hour, minute)

        private val samples: List<Sample> = listOf(
            // bank-payment-tracker
            Sample("bank-payment-tracker.json", "card payment", "Payment received", "Your payment of \$54.20 to Coffee House was paid on Nov 18", mapOf("Amount" to "\$54.20", "Date" to "Nov 18", "Merchant" to "Coffee House")),
            Sample("bank-payment-tracker.json", "purchase", "Card purchase", "Purchase of \$12.99 at Corner Market", mapOf("Amount" to "\$12.99", "Merchant" to "Corner Market")),
            Sample("bank-payment-tracker.json", "balance alert is not a payment", "Account balance", "Your balance is \$1,204.55", null),
            Sample("bank-payment-tracker.json", "download size is not a payment", "Downloading update", "42 MB of 120 MB", null),
            Sample("bank-payment-tracker.json", "paid in dollars", "Card alert", "You paid \$42.00 at Store", mapOf("Amount" to "\$42.00", "Merchant" to "Store")),
            Sample("bank-payment-tracker.json", "compra in CLP", "Banco", "Compra por CLP 42.000", mapOf("Amount" to "CLP 42.000")),
            Sample("bank-payment-tracker.json", "merchant after at", "Card purchase", "Purchase of \$12.99 at Corner Market", mapOf("Amount" to "\$12.99", "Merchant" to "Corner Market")),
            Sample("bank-payment-tracker.json", "debit card charge", "Debit alert", "Debited \$30.00 for transfer to Maria Lopez", mapOf("Amount" to "\$30.00", "Merchant" to "Maria Lopez")),
            Sample("bank-payment-tracker.json", "spanish pago", "Banco", "Pago de \$15.00 en Tienda Central", mapOf("Amount" to "\$15.00", "Merchant" to "Tienda Central")),
            // large-purchase-alert
            Sample("large-purchase-alert.json", "purchase above limit", "Card alert", "Purchase of \$250.00 at Electro Store", mapOf("Amount" to "\$250.00", "Merchant" to "Electro Store")),
            Sample("large-purchase-alert.json", "purchase below limit", "Card alert", "Purchase of \$45.00 at Coffee Bar", null),
            Sample("large-purchase-alert.json", "download size is not a purchase", "Downloading update", "250 MB of 900 MB", null),
            Sample("large-purchase-alert.json", "large amount but not a purchase", "Account balance", "Your balance is \$1,500.00", null),
            Sample("large-purchase-alert.json", "merchant is captured", "Card alert", "Purchase of \$250.00 at Electro Store", mapOf("Amount" to "\$250.00", "Merchant" to "Electro Store")),
            Sample("large-purchase-alert.json", "spanish compra above limit", "Banco", "Compra de \$300.00 en Mega Tienda", mapOf("Amount" to "\$300.00", "Merchant" to "Mega Tienda")),
            // bill-due-today
            Sample("bill-due-today.json", "bill due today", "Billing reminder", "Your electricity bill of \$80.00 is due today", mapOf("Amount" to "\$80.00", "Due date" to "today")),
            Sample("bill-due-today.json", "bill due later", "Billing reminder", "Your electricity bill of \$80.00 is due Nov 30", null),
            Sample("bill-due-today.json", "due today but not a bill", "Library", "Your library book is due today", null),
            Sample("bill-due-today.json", "spanish factura due today", "Facturación", "Tu factura de \$80.00 vence today", mapOf("Amount" to "\$80.00", "Due date" to "today")),
            Sample("bill-due-today.json", "statement due today", "Billing", "Your card statement of \$120.00 is due today", mapOf("Amount" to "\$120.00", "Due date" to "today")),
            // appointment-tracker
            Sample("appointment-tracker.json", "appointment with time", "Clinic", "Your appointment with Dr. Lee is on Nov 21 at 3:30 PM", mapOf("Date" to "Nov 21", "Time" to "3:30 PM")),
            Sample("appointment-tracker.json", "booking without time", "Restaurant", "Your booking is confirmed for Nov 22", mapOf("Date" to "Nov 22")),
            Sample("appointment-tracker.json", "unrelated reminder", "Gym", "Time to stretch and drink some water", null),
            Sample("appointment-tracker.json", "spanish cita", "Clínica", "Tu cita es el Nov 21 a las 3:30 PM", mapOf("Date" to "Nov 21", "Time" to "3:30 PM")),
            Sample("appointment-tracker.json", "scheduled visit", "Dentist", "Visit scheduled for Nov 23 at 9:00 AM", mapOf("Date" to "Nov 23", "Time" to "9:00 AM")),
            // package-delivery-tracker
            Sample("package-delivery-tracker.json", "delivered with tracking number", "Order 1Z999AA10123456784", "Your package was delivered to the front door", mapOf("Tracking number" to "1Z999AA10123456784", "Delivered" to "true", "Out for delivery" to "false")),
            Sample("package-delivery-tracker.json", "shipped with expected date", "Order shipped", "Your order has shipped and is on its way, arriving Nov 24", mapOf("Expected date" to "Nov 24", "Delivered" to "false", "Out for delivery" to "false")),
            Sample("package-delivery-tracker.json", "unrelated order promo", "Store", "Your cart is waiting, check out now", null),
            Sample("package-delivery-tracker.json", "carrier and out for delivery", "UPS", "Your package is out for delivery today", mapOf("Expected date" to "today", "Delivered" to "false", "Carrier" to "UPS", "Out for delivery" to "true")),
            Sample("package-delivery-tracker.json", "spanish entregado", "Pedido 1Z999AA10123456784", "Tu paquete fue entregado en la puerta", mapOf("Tracking number" to "1Z999AA10123456784", "Delivered" to "true", "Out for delivery" to "false")),
            Sample("package-delivery-tracker.json", "spanish en camino", "Pedido", "Tu pedido va en camino", mapOf("Delivered" to "false", "Out for delivery" to "false")),
            // delivery-updates
            Sample("delivery-updates.json", "tracking number in body", "Delivery update", "Tracking number: 1Z999AA10123456784", mapOf("Tracking number" to "1Z999AA10123456784")),
            Sample("delivery-updates.json", "tracking number in Spanish title", "Número de seguimiento: ES123456789", "Tu pedido va en camino", mapOf("Tracking number" to "ES123456789")),
            Sample("delivery-updates.json", "tracking number unavailable", "Delivery update", "Tracking number: unavailable", null),

            // data-usage-tracker
            Sample("data-usage-tracker.json", "usage alert", "Data usage", "You have used 4.5 GB of your 10 GB data plan", mapOf("Used" to "4.5 GB", "Plan" to "10 GB")),
            Sample("data-usage-tracker.json", "mentions data without size", "Carrier", "Your data plan renews tomorrow", null),
            Sample("data-usage-tracker.json", "percent used", "Data usage", "You have used 8 GB of your 10 GB data plan (80%)", mapOf("Used" to "8 GB", "Plan" to "10 GB", "Percent used" to "80")),
            Sample("data-usage-tracker.json", "spanish datos", "Operador", "Has consumido 2 GB de tus 5 GB de datos", mapOf("Used" to "2 GB", "Plan" to "5 GB")),
            // mute-promotions
            Sample("mute-promotions.json", "percent off", "Weekend offer", "Get 40% off everything today only", none),
            Sample("mute-promotions.json", "sale keyword", "Big sale", "Shop the sale before it ends", none),
            Sample("mute-promotions.json", "regular message", "Anna", "Are we still on for dinner tonight?", null),
            Sample("mute-promotions.json", "sale inside another word", "Wholesaler", "Your wholesaler order is ready", null),
            Sample("mute-promotions.json", "free shipping", "Store", "Free shipping on every order today", none),
            Sample("mute-promotions.json", "spanish descuento", "Tienda", "Aprovecha un descuento del 30 por ciento", none),
            Sample("mute-promotions.json", "spanish oferta", "Tienda", "Oferta especial solo hoy", none),
            Sample("mute-promotions.json", "coupon", "Rewards", "Your coupon expires soon", none),
            // snooze-digests
            Sample("snooze-digests.json", "newsletter", "Tech Weekly", "Your weekly newsletter is here", none),
            Sample("snooze-digests.json", "daily digest", "Daily digest", "5 stories you may have missed", none),
            Sample("snooze-digests.json", "regular message", "Anna", "Dinner at 8?", null),
            Sample("snooze-digests.json", "weekly summary", "Fitness", "Your weekly summary is ready", none),
            Sample("snooze-digests.json", "spanish boletin", "Noticias", "Tu boletín de la mañana", none),
            Sample("snooze-digests.json", "top stories", "News", "Top stories for you today", none),
            // flash-verification-codes
            Sample("flash-verification-codes.json", "verification code", "Acme", "Your verification code is 482913", none),
            Sample("flash-verification-codes.json", "otp word", "Bank", "Use OTP 771204 to confirm your login", none),
            Sample("flash-verification-codes.json", "regular message", "Anna", "Code review is done, thanks", null),
            Sample("flash-verification-codes.json", "confirmation code", "Shop", "Your confirmation code is 123456", none),
            Sample("flash-verification-codes.json", "spanish codigo", "Banco", "Tu código de verificación es 482913", none),
            Sample("flash-verification-codes.json", "2fa", "Login", "2FA 655321 expires soon", none),
            // copy-otp-and-dismiss
            Sample("copy-otp-and-dismiss.json", "verification code", "Acme", "Your verification code is 482913", mapOf("Code" to "482913", "Sender" to "Acme")),
            Sample("copy-otp-and-dismiss.json", "otp word", "Bank", "OTP 771204 for your transfer. Do not share it", mapOf("Code" to "771204", "Sender" to "Bank")),
            Sample("copy-otp-and-dismiss.json", "regular message", "Anna", "Meet me at 5, the code is in the shared doc", null),
            Sample("copy-otp-and-dismiss.json", "sender and expiry", "Acme", "Your verification code is 482913. It expires in 10 minutes", mapOf("Code" to "482913", "Sender" to "Acme", "Expires in" to "10")),
            Sample("copy-otp-and-dismiss.json", "spanish codigo", "Banco", "Tu código de verificación es 482913", mapOf("Code" to "482913", "Sender" to "Banco")),
            // wake-for-urgent-alerts
            Sample("wake-for-urgent-alerts.json", "urgent", "Monitoring", "URGENT: server cpu above 95%", mapOf("Alert" to "Monitoring")),
            Sample("wake-for-urgent-alerts.json", "emergency", "City alerts", "Emergency: severe storm warning in your area", mapOf("Alert" to "City alerts")),
            Sample("wake-for-urgent-alerts.json", "explicitly not urgent", "Reports", "Not urgent: weekly report is ready", null),
            Sample("wake-for-urgent-alerts.json", "urgency inside another word", "Shop", "Urgently needed items are back in stock", null),
            Sample("wake-for-urgent-alerts.json", "alert title is saved", "Monitoring", "URGENT: server cpu above 95%", mapOf("Alert" to "Monitoring")),
            Sample("wake-for-urgent-alerts.json", "spanish urgente", "Sistema", "Urgente: servidor caído", mapOf("Alert" to "Sistema")),
            Sample("wake-for-urgent-alerts.json", "spanish emergencia", "Alertas", "Emergencia: tormenta severa", mapOf("Alert" to "Alertas")),
            Sample("wake-for-urgent-alerts.json", "spanish not urgent", "Informe", "No es urgente: informe semanal", null),
            Sample("wake-for-urgent-alerts.json", "critical", "Monitor", "Critical disk usage", mapOf("Alert" to "Monitor")),
            // batch-news-every-2h (no conditions: matches everything it is applied to)
            Sample("batch-news-every-2h.json", "any news notification", "Morning Brief", "Markets open higher after earnings", none),
            Sample("send-to-tasker-or-macrodroid.json", "automation event", "Order update", "Your order is ready", none),
            Sample("push-to-my-other-devices-with-ntfy.json", "remote alert", "Delivery update", "Your package has shipped", none),
            Sample("send-to-home-assistant.json", "sensor event", "Garage", "The garage door is open", none),
            // forward-to-another-device
            Sample("forward-to-another-device.json", "any notification", "Delivery update", "Your package has shipped", none),
            // hold-until-5pm (later notifications are not held until the next day)
            Sample("hold-until-5pm.json", "before 5 PM", "Weekend deals", "New offers for you", none),
            Sample("hold-until-5pm.json", "after 5 PM", "Weekend deals", "New offers for you", null, THURSDAY_NIGHT),
            // throttle-chatty-group
            Sample("throttle-chatty-group.json", "sample group name", "Group name", "Mia: who's bringing snacks?", none),
            Sample("throttle-chatty-group.json", "other chat", "Family", "Mia: who's bringing snacks?", null),
            // device-alert-sound-vibration
            Sample("device-alert-sound-vibration.json", "fully charged", "Battery", "Your device is fully charged", none),
            Sample("device-alert-sound-vibration.json", "still charging", "Battery", "Your device is charging, 80% full", null),
            Sample("device-alert-sound-vibration.json", "battery full", "Battery", "Battery full, unplug the charger", none),
            Sample("device-alert-sound-vibration.json", "spanish carga completa", "Batería", "Carga completa", none),
            // only-latest-update (no conditions: the older ones are picked at execution)
            Sample("only-latest-update.json", "delivery progress", "Your order", "Your courier is 3 stops away", none),
            // alert-once-per-chat (no conditions: the repeat window is applied at execution)
            Sample("alert-once-per-chat.json", "any chat message", "Anna", "Are you there?", none),
            // silence-chats-at-night (the range is inclusive and wraps midnight)
            Sample("silence-chats-at-night.json", "just before the night", "Anna", "Are you there?", null, at(21, 59), "msg"),
            Sample("silence-chats-at-night.json", "night starts", "Anna", "Are you there?", none, at(22, 0), "msg"),
            Sample("silence-chats-at-night.json", "before midnight", "Anna", "Are you there?", none, at(23, 59), "msg"),
            Sample("silence-chats-at-night.json", "midnight", "Anna", "Are you there?", none, at(0, 0), "msg"),
            Sample("silence-chats-at-night.json", "early morning", "Anna", "Are you there?", none, at(3, 30), "msg"),
            Sample("silence-chats-at-night.json", "night ends", "Anna", "Are you there?", none, at(7, 0), "msg"),
            Sample("silence-chats-at-night.json", "after the night", "Anna", "Are you there?", null, at(7, 1), "msg"),
            Sample("silence-chats-at-night.json", "daytime", "Anna", "Are you there?", null, at(13, 0), "msg"),
            Sample("silence-chats-at-night.json", "not a message", "Anna", "Are you there?", null, at(23, 59), "email"),
            Sample("silence-chats-at-night.json", "no kind declared", "Anna", "Are you there?", null, at(23, 59), ""),
            // quiet-work-chat-after-hours (the range is inclusive and wraps midnight)
            Sample("quiet-work-chat-after-hours.json", "still in the workday", "Anna", "Are you there?", null, at(17, 59)),
            Sample("quiet-work-chat-after-hours.json", "after hours start", "Anna", "Are you there?", none, at(18, 0)),
            Sample("quiet-work-chat-after-hours.json", "before midnight", "Anna", "Are you there?", none, at(23, 59)),
            Sample("quiet-work-chat-after-hours.json", "midnight", "Anna", "Are you there?", none, at(0, 0)),
            Sample("quiet-work-chat-after-hours.json", "after hours end", "Anna", "Are you there?", none, at(9, 0)),
            Sample("quiet-work-chat-after-hours.json", "workday starts", "Anna", "Are you there?", null, at(9, 1)),
            Sample("quiet-work-chat-after-hours.json", "midday", "Anna", "Are you there?", null, at(13, 0)),
            Sample("quiet-work-chat-after-hours.json", "weekend morning", "Anna", "Are you there?", none, SATURDAY_MORNING),
            // silence-likes-and-follows
            Sample("silence-likes-and-follows.json", "liked photo", "Social", "anna liked your photo.", none),
            Sample("silence-likes-and-follows.json", "likes post", "Social", "Sam likes your post", none),
            Sample("silence-likes-and-follows.json", "liked reel", "Social", "anna and 3 others liked your reel", none),
            Sample("silence-likes-and-follows.json", "liked comment", "Social", "sam liked your comment: nice", none),
            Sample("silence-likes-and-follows.json", "reaction", "Social", "Anna reacted to your story", none),
            Sample("silence-likes-and-follows.json", "reaction with emoji", "Social", "Anna reacted ❤️ to your story", none),
            Sample("silence-likes-and-follows.json", "new follower", "Social", "anna_92 started following you.", none),
            Sample("silence-likes-and-follows.json", "now following", "Social", "Sam is now following you", none),
            Sample("silence-likes-and-follows.json", "follower count", "Social", "You have a new follower", none),
            Sample("silence-likes-and-follows.json", "follow suggestions", "Social", "People you may know: Anna and 4 others", none),
            Sample("silence-likes-and-follows.json", "suggested accounts", "Social", "Suggested accounts for you to follow", none),
            Sample("silence-likes-and-follows.json", "spanish me gusta", "Social", "A anna le gustó tu foto.", none),
            Sample("silence-likes-and-follows.json", "spanish le gusta", "Social", "A Sam le gusta tu publicación", none),
            Sample("silence-likes-and-follows.json", "spanish plural", "Social", "A anna y 3 más les gusta tu historia", none),
            Sample("silence-likes-and-follows.json", "spanish le ha gustado", "Social", "A Ana le ha gustado tu vídeo", none),
            Sample("silence-likes-and-follows.json", "spanish reaccion", "Social", "Ana reaccionó a tu historia", none),
            Sample("silence-likes-and-follows.json", "spanish follower", "Social", "anna empezó a seguirte.", none),
            Sample("silence-likes-and-follows.json", "spanish comenzo", "Social", "Sam ha comenzado a seguirte", none),
            Sample("silence-likes-and-follows.json", "spanish new follower", "Social", "Tienes un nuevo seguidor", none),
            Sample("silence-likes-and-follows.json", "spanish suggestions", "Social", "Personas que quizá conozcas", none),
            Sample("silence-likes-and-follows.json", "i like it", "Anna", "I like it, see you there", null),
            Sample("silence-likes-and-follows.json", "would you like", "Anna", "Would you like to come over tonight?", null),
            Sample("silence-likes-and-follows.json", "liked your idea", "Anna", "I liked your idea from yesterday", null),
            Sample("silence-likes-and-follows.json", "reaction to a message", "Anna", "Anna reacted ❤️ to your message", null),
            Sample("silence-likes-and-follows.json", "likely is not like", "Anna", "It is unlikely your post arrives today", null),
            Sample("silence-likes-and-follows.json", "following a game", "Anna", "Are you following the game?", null),
            Sample("silence-likes-and-follows.json", "follow up", "Anna", "I will follow up with you tomorrow", null),
            Sample("silence-likes-and-follows.json", "liked your photography", "Anna", "I liked your photography class", null),
            Sample("silence-likes-and-follows.json", "spanish me gusta", "Anna", "Me gusta tu foto", null),
            Sample("silence-likes-and-follows.json", "spanish liked a gift", "Anna", "A mamá le gustó tu regalo", null),
            Sample("silence-likes-and-follows.json", "spanish te gustaria", "Anna", "¿Te gustaría venir a cenar?", null),
            Sample("silence-likes-and-follows.json", "spanish follow", "Anna", "Voy a seguirte en el coche", null),
            Sample("silence-likes-and-follows.json", "spanish reaction to message", "Anna", "Ana reaccionó a tu mensaje", null),
            // partner-priority-reminder
            Sample("partner-priority-reminder.json", "weekday daytime", "Name", "Can you call me when you're free?", none),
            Sample("partner-priority-reminder.json", "weekday after hours", "Name", "Can you call me when you're free?", null, THURSDAY_NIGHT),
            Sample("partner-priority-reminder.json", "weekend", "Name", "Can you call me when you're free?", null, SATURDAY_MORNING),
            Sample("partner-priority-reminder.json", "other sender", "Sam", "Can you call me when you're free?", null),
        )

        @JvmStatic
        fun samples(): List<Sample> = Companion.samples
    }
}
