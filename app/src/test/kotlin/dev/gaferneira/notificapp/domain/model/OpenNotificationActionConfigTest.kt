package dev.gaferneira.notificapp.domain.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class OpenNotificationActionConfigTest {
    @Test
    fun `factory writes both lock options and reads them back`() {
        val ask = RuleAction.createOpenNotification("ask")
        val skip = RuleAction.createOpenNotification("skip", LockedBehavior.SKIP, isEnabled = false)

        ask.config shouldBe mapOf("locked_behavior" to "ask")
        ask.getLockedBehavior() shouldBe LockedBehavior.ASK
        skip.config shouldBe mapOf("locked_behavior" to "skip")
        skip.getLockedBehavior() shouldBe LockedBehavior.SKIP
        skip.isEnabled shouldBe false
    }

    @Test
    fun `open notification is beta and runs in phase one without outbound authorization`() {
        val type = RuleAction.createOpenNotification("open").type

        type shouldBe ActionType.OPEN_NOTIFICATION
        type.isBeta shouldBe true
        type.isTerminal shouldBe false
        type.isOutbound shouldBe false
    }
}
