package dev.gaferneira.notificapp.features.alarm.ui

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AlarmVolumeKeyDecisionTest {

    @Test
    fun `first press of a volume key dismisses a ringing alarm`() {
        // Given the shortcut is enabled and the alarm rings
        // When a volume key goes down for the first time
        val decision = alarmVolumeKeyDecision(isVolumeKey = true, isFirstDown = true, enabled = true, ringing = true)

        // Then the alarm is dismissed
        decision shouldBe AlarmVolumeKeyDecision.Dismiss
    }

    @Test
    fun `key-up and held repeats of that press are consumed without dismissing again`() {
        // Given the shortcut is enabled and the alarm rings
        // When the key repeats or is released
        val decision = alarmVolumeKeyDecision(isVolumeKey = true, isFirstDown = false, enabled = true, ringing = true)

        // Then the event is swallowed so the device volume does not change
        decision shouldBe AlarmVolumeKeyDecision.Consume
    }

    @Test
    fun `volume keys reach the system when nothing rings`() {
        // Given the shortcut is enabled but the alarm already stopped
        // When a volume key goes down
        val decision = alarmVolumeKeyDecision(isVolumeKey = true, isFirstDown = true, enabled = true, ringing = false)

        // Then the system adjusts the volume as usual
        decision shouldBe AlarmVolumeKeyDecision.PassThrough
    }

    @Test
    fun `volume keys reach the system when the shortcut is disabled`() {
        // Given the user turned the shortcut off
        // When a volume key goes down while ringing
        val decision = alarmVolumeKeyDecision(isVolumeKey = true, isFirstDown = true, enabled = false, ringing = true)

        // Then the system adjusts the volume as usual
        decision shouldBe AlarmVolumeKeyDecision.PassThrough
    }

    @Test
    fun `other keys are never handled`() {
        // Given the shortcut is enabled and the alarm rings
        // When a non-volume key goes down
        val decision = alarmVolumeKeyDecision(isVolumeKey = false, isFirstDown = true, enabled = true, ringing = true)

        // Then it is left to the system
        decision shouldBe AlarmVolumeKeyDecision.PassThrough
    }
}
