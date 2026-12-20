package dev.gaferneira.notificapp.core.notification.action

import dev.gaferneira.notificapp.core.notification.action.alarm.alarmSoundCandidates
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AlarmSoundCandidatesTest {

    private val customUri = "content://media/custom-alarm"
    private val actualDefaultUri = "content://media/default-alarm"
    private val builtInDefaultUri = "content://settings/system/alarm_alert"

    @Test
    fun `custom sound comes before both defaults`() {
        val candidates = alarmSoundCandidates(customUri, actualDefaultUri, builtInDefaultUri)

        candidates shouldBe listOf(customUri, actualDefaultUri, builtInDefaultUri)
    }

    @Test
    fun `without a custom sound the actual default comes first`() {
        val candidates = alarmSoundCandidates(null, actualDefaultUri, builtInDefaultUri)

        candidates shouldBe listOf(actualDefaultUri, builtInDefaultUri)
    }

    @Test
    fun `identical defaults appear only once`() {
        val candidates = alarmSoundCandidates(customUri, actualDefaultUri, actualDefaultUri)

        candidates shouldBe listOf(customUri, actualDefaultUri)
    }

    @Test
    fun `missing defaults are omitted`() {
        val candidates = alarmSoundCandidates(customUri, null, null)

        candidates shouldBe listOf(customUri)
    }

    @Test
    fun `a custom sound matching a default appears only once`() {
        val candidates = alarmSoundCandidates(actualDefaultUri, actualDefaultUri, builtInDefaultUri)

        candidates shouldBe listOf(actualDefaultUri, builtInDefaultUri)
    }
}
