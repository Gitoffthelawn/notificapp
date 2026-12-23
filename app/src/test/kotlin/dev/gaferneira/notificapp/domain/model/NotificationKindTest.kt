package dev.gaferneira.notificapp.domain.model

import dev.gaferneira.notificapp.testutil.createTestNotification
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class NotificationKindTest {

    @Test
    fun `each offered Android category maps to its kind`() {
        // The values of android.app.Notification.CATEGORY_*
        mapOf(
            "msg" to NotificationKind.MESSAGE,
            "call" to NotificationKind.CALL,
            "missed_call" to NotificationKind.MISSED_CALL,
            "email" to NotificationKind.EMAIL,
            "reminder" to NotificationKind.REMINDER,
            "event" to NotificationKind.EVENT,
            "alarm" to NotificationKind.ALARM,
            "promo" to NotificationKind.PROMOTION,
            "social" to NotificationKind.SOCIAL,
        ).forEach { (category, kind) -> NotificationKind.fromCategory(category) shouldBe kind }
    }

    @Test
    fun `no declared category and a category that is not offered are both not specified`() {
        NotificationKind.fromCategory("") shouldBe NotificationKind.NOT_SPECIFIED
        NotificationKind.fromCategory("progress") shouldBe NotificationKind.NOT_SPECIFIED
    }

    @Test
    fun `a notification with no saved category has no kind`() {
        createTestNotification(category = null).kind shouldBe null
        createTestNotification(category = "").kind shouldBe NotificationKind.NOT_SPECIFIED
    }
}
