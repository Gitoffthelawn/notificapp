package dev.gaferneira.notificapp.domain.model

import dev.gaferneira.notificapp.testutil.createTestAction
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class MuteActionConfigTest {

    private fun mute(vararg config: Pair<String, String>) = createTestAction(type = ActionType.MUTE_NOTIFICATION, config = mapOf(*config))

    @Test
    fun `a missing or unknown mode mutes every match`() {
        mute().getMuteMode() shouldBe MuteMode.EVERY_MATCH
        mute(MUTE_MODE_KEY to "sometimes").getMuteMode() shouldBe MuteMode.EVERY_MATCH
        mute().muteRepeatsWindowMinutesOrNull() shouldBe null
    }

    @Test
    fun `a malformed window is coerced`() {
        mute().getMuteWindowMinutes() shouldBe DEFAULT_MUTE_WINDOW_MINUTES
        mute(MUTE_WINDOW_MINUTES_KEY to "soon").getMuteWindowMinutes() shouldBe DEFAULT_MUTE_WINDOW_MINUTES
        mute(MUTE_WINDOW_MINUTES_KEY to "-5").getMuteWindowMinutes() shouldBe MIN_MUTE_WINDOW_MINUTES
        mute(MUTE_WINDOW_MINUTES_KEY to "100000").getMuteWindowMinutes() shouldBe MAX_MUTE_WINDOW_MINUTES
    }

    @Test
    fun `alert after read is on unless the config says false`() {
        mute().getMuteAlertAfterRead() shouldBe true
        mute(MUTE_ALERT_AFTER_READ_KEY to "maybe").getMuteAlertAfterRead() shouldBe true
        mute(MUTE_ALERT_AFTER_READ_KEY to "false").getMuteAlertAfterRead() shouldBe false
    }

    @Test
    fun `alert after read is written only when off and only for only repeats`() {
        RuleAction.createMute("m", MuteMode.ONLY_REPEATS).config.containsKey(MUTE_ALERT_AFTER_READ_KEY) shouldBe false
        RuleAction.createMute("m", MuteMode.ONLY_REPEATS, alertAfterRead = false).config[MUTE_ALERT_AFTER_READ_KEY] shouldBe "false"
        RuleAction.createMute("m", alertAfterRead = false).config shouldBe emptyMap()
    }

    @Test
    fun `only repeats stores its mode and window, every match stores nothing`() {
        val repeats = RuleAction.createMute("m", MuteMode.ONLY_REPEATS, windowMinutes = 2)

        repeats.getMuteMode() shouldBe MuteMode.ONLY_REPEATS
        repeats.muteRepeatsWindowMinutesOrNull() shouldBe 2
        RuleAction.createMute("m").config shouldBe emptyMap()
    }
}
