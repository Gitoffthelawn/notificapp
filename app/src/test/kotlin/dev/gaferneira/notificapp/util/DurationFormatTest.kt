package dev.gaferneira.notificapp.util

import dev.gaferneira.notificapp.R
import dev.gaferneira.notificapp.core.ui.UiText
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test

class DurationFormatTest {

    private fun UiText.resource(): Pair<Int, List<Any>> {
        val resource = this as UiText.StringResource
        return resource.id to resource.args.toList()
    }

    @Nested
    inner class Minutes {

        @Test
        fun `under an hour uses the minutes resource`() {
            // Given / When
            val text = formatDurationMinutes(45)

            // Then
            text.resource() shouldBe (R.string.duration_minutes to listOf(45))
        }

        @Test
        fun `whole hours use the hours resource`() {
            formatDurationMinutes(120).resource() shouldBe (R.string.duration_hours to listOf(2))
        }

        @Test
        fun `hours with leftover minutes use the hours and minutes resource`() {
            formatDurationMinutes(90).resource() shouldBe (R.string.duration_hours_minutes to listOf(1, 30))
        }
    }

    @Nested
    inner class Seconds {

        @Test
        fun `under a minute uses the seconds resource`() {
            formatDurationSeconds(30).resource() shouldBe (R.string.duration_seconds to listOf(30))
        }

        @Test
        fun `whole minutes use the minutes resource`() {
            formatDurationSeconds(60).resource() shouldBe (R.string.duration_minutes to listOf(1))
        }

        @Test
        fun `minutes with leftover seconds use the minutes and seconds resource`() {
            formatDurationSeconds(90).resource() shouldBe (R.string.duration_minutes_seconds to listOf(1, 30))
        }

        @Test
        fun `whole hours use the hours resource`() {
            formatDurationSeconds(3600).resource() shouldBe (R.string.duration_hours to listOf(1))
        }

        @Test
        fun `hours with leftover minutes use the hours and minutes resource`() {
            formatDurationSeconds(5400).resource() shouldBe (R.string.duration_hours_minutes to listOf(1, 30))
        }
    }
}
