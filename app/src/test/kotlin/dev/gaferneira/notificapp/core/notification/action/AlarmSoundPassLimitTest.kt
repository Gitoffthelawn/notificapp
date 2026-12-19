package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.alarm.MAX_ALARM_SOUND_PASS_MS
import dev.gaferneira.notificapp.core.notification.action.alarm.SOUND_PASS_MARGIN_MS
import dev.gaferneira.notificapp.core.notification.action.alarm.alarmSoundPassLimitMs
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AlarmSoundPassLimitTest {

    @Test
    fun `a short sound waits for its duration plus a margin`() {
        // Given a 3-second sound
        val duration = 3_000

        // When the pass limit is computed
        val limit = alarmSoundPassLimitMs(duration)

        // Then the wait covers the whole sound
        limit shouldBe duration + SOUND_PASS_MARGIN_MS
    }

    @Test
    fun `a long sound is capped`() {
        // Given a 10-minute custom sound
        val duration = 600_000

        // When the pass limit is computed
        val limit = alarmSoundPassLimitMs(duration)

        // Then one pass never blocks the repeat reminder longer than the cap
        limit shouldBe MAX_ALARM_SOUND_PASS_MS
    }

    @Test
    fun `an unknown duration uses the cap`() {
        // Given a stream whose duration MediaPlayer reports as -1
        val duration = -1

        // When the pass limit is computed
        val limit = alarmSoundPassLimitMs(duration)

        // Then the wait is still bounded
        limit shouldBe MAX_ALARM_SOUND_PASS_MS
    }
}
