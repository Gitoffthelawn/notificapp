package dev.gaferneira.notificapp.features.ruleeditor.ui

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.SaverScope
import dev.gaferneira.notificapp.features.ruleeditor.domain.ClipboardSource
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.BatchAtTimeConfig
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.DigestScheduleConfig
import dev.gaferneira.notificapp.features.ruleeditor.ui.components.WeekdayMode
import io.kotest.assertions.withClue
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Test
import java.lang.reflect.Modifier
import java.time.DayOfWeek

class ActionSheetSaversTest {

    @Test
    fun `batch at time config round trips multiple times and custom weekdays`() {
        val config = BatchAtTimeConfig(
            times = listOf(7 to 15, 12 to 30, 20 to 45),
            weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY),
            weekdayMode = WeekdayMode.CUSTOM,
        )

        BatchAtTimeConfigSaver.roundTrip(config) shouldBe config
    }

    @Test
    fun `batch at time config round trips empty weekdays`() {
        val config = BatchAtTimeConfig(times = listOf(10 to 25), weekdays = emptySet())

        BatchAtTimeConfigSaver.roundTrip(config) shouldBe config
    }

    @Test
    fun `digest schedule config round trips all fields`() {
        val config = DigestScheduleConfig(
            startHour = 8,
            startMinute = 15,
            intervalMinutes = 30,
            windowEndHour = 17,
            windowEndMinute = 45,
            weekdays = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY),
            weekdayMode = WeekdayMode.CUSTOM,
        )

        DigestScheduleConfigSaver.roundTrip(config) shouldBe config
    }

    @Test
    fun `clipboard field source round trips`() {
        val source = ClipboardSource.Field("code")

        ClipboardSourceSaver.roundTrip(source) shouldBe source
    }

    @Test
    fun `clipboard builtin source round trips`() {
        val source = ClipboardSource.Builtin("title")

        ClipboardSourceSaver.roundTrip(source) shouldBe source
    }

    @Test
    fun `clipboard custom source round trips`() {
        val source = ClipboardSource.Custom("Code: {{field.code}}")

        ClipboardSourceSaver.roundTrip(source) shouldBe source
    }

    @Test
    fun `batch at time saver covers every config field`() {
        withClue("Update BatchAtTimeConfigSaver in SnoozeBottomSheet.kt when BatchAtTimeConfig fields change.") {
            BatchAtTimeConfig::class.java.instanceFieldCount() shouldBe 3
        }
    }

    @Test
    fun `digest schedule saver covers every config field`() {
        withClue("Update DigestScheduleConfigSaver in SnoozeBottomSheet.kt when DigestScheduleConfig fields change.") {
            DigestScheduleConfig::class.java.instanceFieldCount() shouldBe 7
        }
    }

    private fun <T> Saver<T, Any>.roundTrip(original: T): T? {
        val saved = SaverScope { true }.save(original).shouldNotBeNull()
        return restore(saved)
    }

    private fun Class<*>.instanceFieldCount(): Int = declaredFields.count { !Modifier.isStatic(it.modifiers) && !it.isSynthetic }
}
