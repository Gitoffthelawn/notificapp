package dev.gaferneira.notificapp.domain.model

import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test

class AlarmSoundFileTest {

    @Test
    fun `settings internal media and file URIs do not need a copy`() {
        alarmSoundNeedsLocalCopy("settings:alarm") shouldBe false
        alarmSoundNeedsLocalCopy("content://media/internal/audio/media/4") shouldBe false
        alarmSoundNeedsLocalCopy("file:///data/files/alarm_sounds/abc-tone.ogg") shouldBe false
    }

    @Test
    fun `external media and other providers need a copy`() {
        alarmSoundNeedsLocalCopy("content://media/external/audio/media/4") shouldBe true
        alarmSoundNeedsLocalCopy("content://media/internal_other/audio/media/4") shouldBe true
        alarmSoundNeedsLocalCopy("content://documents/audio/4") shouldBe true
    }

    @Test
    fun `sanitizing keeps readable Unicode names and permitted punctuation`() {
        sanitizeAlarmSoundFileName("  ..Café 東京-2 (mix_1).ogg  ") shouldBe "Café 東京-2 (mix_1).ogg"
    }

    @Test
    fun `sanitizing replaces path separators control characters and punctuation`() {
        sanitizeAlarmSoundFileName("../sub\\tone\n?.wav") shouldBe "_sub_tone__.wav"
    }

    @Test
    fun `sanitizing uses a fallback when no name remains`() {
        sanitizeAlarmSoundFileName(null) shouldBe "alarm_sound"
        sanitizeAlarmSoundFileName("") shouldBe "alarm_sound"
        sanitizeAlarmSoundFileName(" .. ") shouldBe "alarm_sound"
    }

    @Test
    fun `sanitizing caps the length and keeps a usable extension`() {
        sanitizeAlarmSoundFileName("a".repeat(90) + ".flac") shouldBe "a".repeat(75) + ".flac"
        sanitizeAlarmSoundFileName("a".repeat(90)) shouldBe "a".repeat(80)
        sanitizeAlarmSoundFileName("a." + "b".repeat(90)) shouldBe "a." + "b".repeat(78)
    }

    @Test
    fun `truncation keeps supplementary Unicode letters whole`() {
        val letter = "\uD801\uDC00"
        sanitizeAlarmSoundFileName("a".repeat(75) + letter.repeat(5) + ".ogg") shouldBe "a".repeat(75) + ".ogg"
    }

    @Test
    fun `stored names prepend the id and display names omit it and the extension`() {
        val stored = alarmSoundStoredFileName("abc123", "Bell-two.ogg")
        stored shouldBe "abc123-Bell-two.ogg"
        alarmSoundDisplayName(stored) shouldBe "Bell-two"
        alarmSoundDisplayName("abc123-Calendar chime.ogg") shouldBe "Calendar chime"
        alarmSoundDisplayName("Bell.ogg") shouldBe "Bell"
        alarmSoundStoredFileName("abc123", null) shouldBe "abc123-alarm_sound"
    }

    @Test
    fun `display names keep suffixes that are not file extensions`() {
        alarmSoundDisplayName("abc123-Bell-two") shouldBe "Bell-two"
        alarmSoundDisplayName("abc123-.ogg") shouldBe ".ogg"
        alarmSoundDisplayName(".ogg") shouldBe ".ogg"
        alarmSoundDisplayName("Bell.longer") shouldBe "Bell.longer"
        alarmSoundDisplayName("Bell.ogg!") shouldBe "Bell.ogg!"
    }

    @Test
    fun `import name combines the trimmed title and the last extension`() {
        alarmSoundImportName("  Gentle Breeze  ", "sound_picker_track_12.ogg") shouldBe "Gentle Breeze.ogg"
        alarmSoundImportName("Gentle Breeze", "track.backup.mp3") shouldBe "Gentle Breeze.mp3"
    }

    @Test
    fun `import name uses the title alone without a usable extension`() {
        alarmSoundImportName("Gentle Breeze", "track") shouldBe "Gentle Breeze"
        alarmSoundImportName("Gentle Breeze", ".ogg") shouldBe "Gentle Breeze"
        alarmSoundImportName("Gentle Breeze", "track.longer") shouldBe "Gentle Breeze"
        alarmSoundImportName("Gentle Breeze", "track.ogg!") shouldBe "Gentle Breeze"
        alarmSoundImportName("Gentle Breeze", null) shouldBe "Gentle Breeze"
    }

    @Test
    fun `import name falls back to the display name for a blank title`() {
        alarmSoundImportName("  ", "track.ogg") shouldBe "track.ogg"
    }

    @Test
    fun `import name is absent without either name`() {
        alarmSoundImportName(null, null) shouldBe null
    }
}
