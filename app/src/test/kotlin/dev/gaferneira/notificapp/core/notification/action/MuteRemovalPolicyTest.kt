package dev.gaferneira.notificapp.core.notification.action

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MuteRemovalPolicyTest {

    private fun signals(vararg reasons: Int) = reasons.map(MuteRemovalPolicy::signalFor).toSet()

    @Test
    fun `a click, a swipe and clear all are the user reading`() {
        signals(1, 2, 3) shouldBe setOf(MuteRemovalSignal.READ_BY_USER)
    }

    @Test
    fun `an app cancel and a cancelled group summary come from the app`() {
        signals(8, 9, 12) shouldBe setOf(MuteRemovalSignal.REMOVED_BY_APP)
    }

    @Test
    fun `our own snooze, a listener cancel and other reasons do not count`() {
        signals(4, 5, 6, 7, 10, 11, 13, 14, 15, 16, 17, 18, 19, 20) shouldBe setOf(null)
    }

    @Test
    fun `a keep latest dismissing older notifications does not count as the user reading`() {
        // NotificationListenerService.REASON_LISTENER_CANCEL, what its cancels carry
        MuteRemovalPolicy.signalFor(10) shouldBe null
    }
}
