package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.domain.model.ActionType
import dev.gaferneira.notificapp.domain.model.MuteMode
import dev.gaferneira.notificapp.domain.model.RuleAction
import dev.gaferneira.notificapp.domain.model.isTerminal
import dev.gaferneira.notificapp.testutil.createTestAction
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class ActionPlanTest {

    private fun action(id: String, type: ActionType, enabled: Boolean = true) = createTestAction(id = id, type = type, isEnabled = enabled)

    @Test
    fun `only snooze and dismiss are terminal`() {
        // Given / When / Then
        ActionType.entries.filter { it.isTerminal }.toSet() shouldBe
            setOf(ActionType.SNOOZE_NOTIFICATION, ActionType.DISMISS_NOTIFICATION)
    }

    @Test
    fun `non-terminal actions keep their order and terminal ones move out of phase one`() {
        // Given: a rule listing dismiss before reply
        val dismiss = action("d", ActionType.DISMISS_NOTIFICATION)
        val reply = action("r", ActionType.SEND_REPLY)
        val save = action("s", ActionType.SAVE_DATA)

        // When: planning
        val plan = ActionPlan.of(listOf(listOf(dismiss, reply, save)))

        // Then: the reply runs before the save; the dismiss is the terminal pick
        plan.beforeMute shouldBe listOf(listOf(reply))
        plan.phaseOne shouldBe listOf(listOf(save))
        plan.terminal shouldBe ActionPlan.Pick(ruleIndex = 0, action = dismiss)
        plan.suppressed shouldBe listOf(emptyList())
    }

    @Test
    fun `dismiss in one rule suppresses a snooze in another`() {
        // Given: rule A dismisses, rule B snoozes
        val dismiss = action("d", ActionType.DISMISS_NOTIFICATION)
        val snooze = action("z", ActionType.SNOOZE_NOTIFICATION)

        // When
        val plan = ActionPlan.of(listOf(listOf(dismiss), listOf(snooze)))

        // Then: only the dismiss executes, the snooze is suppressed on rule B
        plan.terminal shouldBe ActionPlan.Pick(0, dismiss)
        plan.suppressed shouldBe listOf(emptyList(), listOf(snooze))
    }

    @Test
    fun `two dismisses execute only the first in match order`() {
        // Given
        val first = action("d1", ActionType.DISMISS_NOTIFICATION)
        val second = action("d2", ActionType.DISMISS_NOTIFICATION)

        // When
        val plan = ActionPlan.of(listOf(listOf(first), listOf(second)))

        // Then
        plan.terminal shouldBe ActionPlan.Pick(0, first)
        plan.suppressed shouldBe listOf(emptyList(), listOf(second))
    }

    @Test
    fun `two snoozes execute only the first when no dismiss exists`() {
        // Given
        val first = action("z1", ActionType.SNOOZE_NOTIFICATION)
        val second = action("z2", ActionType.SNOOZE_NOTIFICATION)

        // When
        val plan = ActionPlan.of(listOf(listOf(first), listOf(second)))

        // Then
        plan.terminal shouldBe ActionPlan.Pick(0, first)
        plan.suppressed shouldBe listOf(emptyList(), listOf(second))
    }

    @Test
    fun `a later dismiss wins over an earlier snooze`() {
        // Given: snooze in rule 0, dismiss in rule 1
        val snooze = action("z", ActionType.SNOOZE_NOTIFICATION)
        val dismiss = action("d", ActionType.DISMISS_NOTIFICATION)

        // When
        val plan = ActionPlan.of(listOf(listOf(snooze), listOf(dismiss)))

        // Then
        plan.terminal shouldBe ActionPlan.Pick(1, dismiss)
        plan.suppressed shouldBe listOf(listOf(snooze), emptyList())
    }

    @Test
    fun `disabled actions and empty rule slots never participate`() {
        // Given: a disabled dismiss, and an empty slot standing for a dry-run rule
        val disabledDismiss = action("d", ActionType.DISMISS_NOTIFICATION, enabled = false)
        val snooze = action("z", ActionType.SNOOZE_NOTIFICATION)

        // When
        val plan = ActionPlan.of(listOf(listOf(disabledDismiss), emptyList(), listOf(snooze)))

        // Then: the snooze is the terminal pick and nothing is suppressed
        plan.terminal shouldBe ActionPlan.Pick(2, snooze)
        plan.suppressed shouldBe listOf(emptyList(), emptyList(), emptyList())
    }

    @Test
    fun `actions that need the live notification are planned before the rest, in list order`() {
        // Given
        val webhook = action("w", ActionType.SEND_WEBHOOK)
        val reply = action("r", ActionType.SEND_REPLY)
        val tap = action("t", ActionType.TAP_NOTIFICATION_ACTION)
        val open = action("o", ActionType.OPEN_NOTIFICATION)
        val quick = action("q", ActionType.QUICK_ACTIONS)

        // When
        val plan = ActionPlan.of(listOf(listOf(webhook, reply, tap), listOf(open, quick)))

        // Then
        plan.beforeMute shouldBe listOf(listOf(reply, tap), listOf(open, quick))
        plan.phaseOne shouldBe listOf(listOf(webhook), emptyList())
    }

    @Test
    fun `the first enabled mute in match order executes for every enabled mute`() {
        // Given: mutes listed last, plus a disabled one
        val webhook = action("w", ActionType.SEND_WEBHOOK)
        val dismiss = action("d", ActionType.DISMISS_NOTIFICATION)
        val disabledMute = action("m0", ActionType.MUTE_NOTIFICATION, enabled = false)
        val mute = action("m1", ActionType.MUTE_NOTIFICATION)
        val otherMute = action("m2", ActionType.MUTE_NOTIFICATION)

        // When
        val plan = ActionPlan.of(listOf(listOf(disabledMute), listOf(webhook, dismiss, mute), listOf(otherMute)))

        // Then
        plan.mute shouldBe ActionPlan.Pick(1, mute)
        plan.mutes shouldBe listOf(emptyList(), listOf(mute), listOf(otherMute))
        plan.beforeMute shouldBe listOf(emptyList(), emptyList(), emptyList())
        plan.phaseOne shouldBe listOf(emptyList(), listOf(webhook), emptyList())
        plan.terminal shouldBe ActionPlan.Pick(1, dismiss)
    }

    @Test
    fun `only-repeats mutes are planned apart from the every-match one`() {
        val repeats = RuleAction.createMute("r", MuteMode.ONLY_REPEATS)
        val every = action("e", ActionType.MUTE_NOTIFICATION)

        val plan = ActionPlan.of(listOf(listOf(repeats), listOf(every)))

        plan.mute shouldBe ActionPlan.Pick(1, every)
        plan.repeatMutes shouldBe listOf(ActionPlan.Pick(0, repeats))
        plan.mutes shouldBe listOf(listOf(repeats), listOf(every))
    }
}
