package dev.gaferneira.notificapp.features.opennotification

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class OpenNotificationSessionTest {
    @Test
    fun `automatic dismissal waits for focus and only retries one quick cancellation`() {
        val session = OpenNotificationSession(arrivedAt = 100L)

        session.focused(200L)
        session.automaticAt shouldBe 700L
        session.lostFocus()
        session.automaticAt shouldBe null
        session.focused(300L)
        session.automaticAt shouldBe 800L

        session.startedDismissal(automatic = true)
        session.dismissalCancelled(start = 800L, now = 1_799L, automatic = true)
        session.automaticAt shouldBe 2_499L

        session.startedDismissal(automatic = true)
        session.dismissalCancelled(start = 2_499L, now = 2_500L, automatic = true)
        session.focused(3_000L)
        session.automaticAt shouldBe null
    }

    @Test
    fun `a slow cancellation or a manual cancellation leaves only the button`() {
        val slow = OpenNotificationSession(0L)
        slow.startedDismissal(automatic = true)
        slow.dismissalCancelled(start = 500L, now = 1_500L, automatic = true)
        slow.focused(1_501L)
        slow.automaticAt shouldBe null

        val manual = OpenNotificationSession(0L)
        manual.startedDismissal(automatic = false)
        manual.dismissalCancelled(start = 50L, now = 100L, automatic = false)
        manual.focused(500L)
        manual.automaticAt shouldBe null
    }

    @Test
    fun `the user has to unlock only once no automatic attempt is pending`() {
        val session = OpenNotificationSession(0L)
        session.needsManualUnlock shouldBe false
        session.focused(0L)
        session.needsManualUnlock shouldBe false

        session.startedDismissal(automatic = true)
        session.dismissalCancelled(start = 500L, now = 600L, automatic = true)
        session.needsManualUnlock shouldBe false

        session.startedDismissal(automatic = true)
        session.dismissalCancelled(start = 1_300L, now = 1_400L, automatic = true)
        session.needsManualUnlock shouldBe true
    }

    @Test
    fun `a restored session cannot consume a target twice`() {
        val session = OpenNotificationSession(500L)
        session.consume(1_000L) shouldBe true

        val restored = OpenNotificationSession(500L, consumed = session.consumed)
        restored.consume(1_001L) shouldBe false
    }

    @Test
    fun `a session expires at its elapsed deadline and a newer request gets its own deadline`() {
        val original = OpenNotificationSession(500L)
        val newer = OpenNotificationSession(2_000L)

        original.consume(60_500L) shouldBe false
        newer.consume(60_500L) shouldBe true
    }
}
