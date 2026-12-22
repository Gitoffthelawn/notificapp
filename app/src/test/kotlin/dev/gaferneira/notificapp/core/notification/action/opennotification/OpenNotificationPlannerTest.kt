package dev.gaferneira.notificapp.core.notification.action.opennotification

import dev.gaferneira.notificapp.domain.model.LockedBehavior
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class OpenNotificationPlannerTest {
    @Test
    fun `plans every combination of lock state and available mechanisms`() {
        val blocked = OpenNotificationPlan.Skip(OpenNotificationSkipReason.PROMPT_BLOCKED)
        val locked = OpenNotificationPlan.Skip(OpenNotificationSkipReason.DEVICE_LOCKED)
        val rows = listOf(
            Triple(false, LockedBehavior.ASK, listOf(OpenNotificationPlan.Direct, OpenNotificationPlan.Direct, OpenNotificationPlan.Prompt, blocked)),
            Triple(true, LockedBehavior.ASK, listOf(OpenNotificationPlan.Direct, OpenNotificationPlan.Direct, OpenNotificationPlan.Prompt, blocked)),
            Triple(true, LockedBehavior.SKIP, List(4) { locked }),
            Triple(false, LockedBehavior.SKIP, listOf(OpenNotificationPlan.Direct, OpenNotificationPlan.Direct, OpenNotificationPlan.Prompt, blocked)),
        )
        val capabilities = listOf(true to true, true to false, false to true, false to false)

        for ((isLocked, behavior, expected) in rows) {
            capabilities.forEachIndexed { index, (direct, prompt) ->
                OpenNotificationPlanner.plan(true, isLocked, direct, prompt, behavior) shouldBe expected[index]
                OpenNotificationPlanner.plan(false, isLocked, direct, prompt, behavior) shouldBe OpenNotificationPlan.SendNow
            }
        }
    }
}
