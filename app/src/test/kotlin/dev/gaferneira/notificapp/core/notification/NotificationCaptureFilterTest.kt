package dev.gaferneira.notificapp.core.notification

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class NotificationCaptureFilterTest {

    private fun raw(isGroupSummary: Boolean) = RawNotificationData(
        packageName = "com.whatsapp",
        notificationId = 1,
        postTime = 1_000L,
        key = "0|com.whatsapp|1|null|10319",
        title = "Malin",
        text = "See you at 5",
        bigText = null,
        textLines = emptyList(),
        subText = null,
        tickerText = null,
        isGroupSummary = isGroupSummary,
    )

    @Test
    fun `a group summary is not captured`() {
        // Given: the summary WhatsApp posts alongside a message, repeating its text
        val summary = raw(isGroupSummary = true)

        // When / Then: it is skipped, so no rule can act on it (Android snoozes it with its only child; acting on it
        // again at the release re-snoozes the whole group)
        NotificationCaptureFilter.shouldCapture(summary) shouldBe false
    }

    @Test
    fun `a notification that is not a group summary is captured`() {
        // Given: the message itself (grouped or not, the summary flag is what matters)
        val message = raw(isGroupSummary = false)

        // When / Then
        NotificationCaptureFilter.shouldCapture(message) shouldBe true
    }
}
