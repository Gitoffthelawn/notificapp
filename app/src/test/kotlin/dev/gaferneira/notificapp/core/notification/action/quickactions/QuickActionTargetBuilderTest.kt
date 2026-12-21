package dev.gaferneira.notificapp.core.notification.action.quickactions

import dev.gaferneira.notificapp.core.notification.action.CurrentTimeProvider
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionBuild.Dropped
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionBuild.Ready
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionTarget.InsertCalendarEvent
import dev.gaferneira.notificapp.core.notification.action.quickactions.QuickActionTarget.View
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_DATE_FIELD_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_DURATION_MINUTES_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_NUMBER_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_QUERY_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TEXT_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TIME_FIELD_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_TITLE_KEY
import dev.gaferneira.notificapp.domain.model.QUICK_ACTION_URL_KEY
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import io.kotest.matchers.shouldBe
import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class QuickActionTargetBuilderTest {
    private val builder =
        QuickActionTargetBuilder(
            object : CurrentTimeProvider {
                override fun now() = LocalDateTime.ofInstant(Instant.ofEpochMilli(nowEpochMillis()), zone())

                override fun nowEpochMillis() = epochMillis("2026-12-20T12:00:00Z")

                override fun zone() = ZoneId.of("Europe/Stockholm")
            },
        )

    @Nested
    inner class Calendar {
        @ParameterizedTest
        @ValueSource(
            strings = ["2026-12-21", "21/12/2026", "12/21/2026", "21 Dec 2026", "Dec 21, 2026", "21 de diciembre de 2026", "tomorrow"],
        )
        fun `valid date without a time spans one UTC day with an empty title`(date: String) {
            buildCalendar(date) shouldBe
                Ready(
                    InsertCalendarEvent("", epochMillis("2026-12-21T00:00:00Z"), epochMillis("2026-12-22T00:00:00Z"), allDay = true),
                )
        }

        @ParameterizedTest
        @CsvSource("3:30 PM,14:30,15:30", "21h30,20:30,21:30", "15:30,14:30,15:30")
        fun `timed event uses local time and defaults to an hour`(
            time: String,
            start: String,
            end: String,
        ) {
            buildCalendar("2026-12-21", time, titleTemplate = "{{title}}") shouldBe
                Ready(
                    InsertCalendarEvent(
                        "Appointment",
                        epochMillis("2026-12-21T$start:00Z"),
                        epochMillis("2026-12-21T$end:00Z"),
                        allDay = false,
                    ),
                )
        }

        @Test
        fun `configured duration adds elapsed minutes across spring DST transition`() {
            buildCalendar("2026-03-29", "01:45", duration = "30") shouldBe
                Ready(
                    InsertCalendarEvent("", epochMillis("2026-03-29T00:45:00Z"), epochMillis("2026-03-29T01:15:00Z"), allDay = false),
                )
        }

        @Test
        fun `unparseable optional time produces an all-day event`() {
            buildCalendar("2026-12-21", "25:00") shouldBe buildCalendar("2026-12-21")
        }

        @ParameterizedTest
        @ValueSource(strings = ["", "bad date", "01/02/2026", "2026-02-29", "9223372036854775807"])
        fun `invalid or unrepresentable date drops the button`(date: String) {
            buildCalendar(date) shouldBe Dropped(DropReason.INVALID_DATE)
        }

        @Test
        fun `missing date field value drops the button`() {
            buildCalendar(null) shouldBe Dropped(DropReason.INVALID_DATE)
        }

        private fun buildCalendar(
            date: String?,
            time: String? = null,
            titleTemplate: String = "",
            duration: String? = null,
        ): QuickActionBuild {
            val params =
                buildMap {
                    put(QUICK_ACTION_TITLE_KEY, titleTemplate)
                    put(QUICK_ACTION_DATE_FIELD_KEY, "date-id")
                    if (time != null) put(QUICK_ACTION_TIME_FIELD_KEY, "time-id")
                    if (duration != null) put(QUICK_ACTION_DURATION_MINUTES_KEY, duration)
                }
            val fields = mapOf("date-id" to date, "time-id" to time)
            return builder.build(QuickActionButton(QuickActionKind.CALENDAR, params = params), { "Appointment" }, fields::get)
        }
    }

    @Nested
    inner class Text {
        @Test
        fun `share preserves substituted text`() {
            build(QuickActionKind.SHARE, QUICK_ACTION_TEXT_KEY, "{{title}}", " hello ") shouldBe
                Ready(QuickActionTarget.ShareText(" hello "))
        }

        @Test
        fun `share drops a blank value`() {
            build(QuickActionKind.SHARE, QUICK_ACTION_TEXT_KEY, "{{title}}", " ") shouldBe Dropped(DropReason.BLANK_VALUE)
        }

        @Test
        fun `copy preserves substituted text`() {
            build(QuickActionKind.COPY, QUICK_ACTION_TEXT_KEY, "Code {{field.code}}", "A&/ B") shouldBe
                Ready(QuickActionTarget.CopyText("Code A&/ B"))
        }

        @Test
        fun `copy drops a blank value`() {
            build(QuickActionKind.COPY, QUICK_ACTION_TEXT_KEY, "{{field.code}}") shouldBe Dropped(DropReason.BLANK_VALUE)
        }
    }

    @Nested
    inner class MapsAndDial {
        @Test
        fun `maps encodes UTF-8 and uses percent-encoded spaces`() {
            build(QuickActionKind.MAPS, QUICK_ACTION_QUERY_KEY, "{{field.address}}", "Café & Main") shouldBe
                Ready(View("geo:0,0?q=Caf%C3%A9%20%26%20Main"))
        }

        @Test
        fun `maps drops a blank query`() {
            build(QuickActionKind.MAPS, QUICK_ACTION_QUERY_KEY, " ") shouldBe Dropped(DropReason.BLANK_VALUE)
        }

        @ParameterizedTest
        @CsvSource("+1 (555) 010-9999,+15550109999", "555+010-9999,5550109999")
        fun `dial keeps digits and a leading plus`(
            number: String,
            expected: String,
        ) {
            build(QuickActionKind.DIAL, QUICK_ACTION_NUMBER_KEY, "{{field.phone}}", number) shouldBe Ready(View("tel:$expected"))
        }

        @Test
        fun `dial drops a value with no digits`() {
            build(QuickActionKind.DIAL, QUICK_ACTION_NUMBER_KEY, "+ (phone)") shouldBe Dropped(DropReason.NO_DIGITS)
        }
    }

    @Nested
    inner class OpenLink {
        @Test
        fun `encodes token values while preserving the literal URL`() {
            val template = "https://carrier.example/track?n={{field.tracking}}&from=app"
            build(QuickActionKind.OPEN_LINK, QUICK_ACTION_URL_KEY, template, "A&B/C D") shouldBe
                Ready(View("https://carrier.example/track?n=A%26B%2FC%20D&from=app"))
        }

        @Test
        fun `a full URL token remains data at the literal host`() {
            val template = "https://carrier.example/{{field.tracking}}"
            build(QuickActionKind.OPEN_LINK, QUICK_ACTION_URL_KEY, template, "https://evil.example") shouldBe
                Ready(View("https://carrier.example/https%3A%2F%2Fevil.example"))
        }

        @Test
        fun `accepts a literal HTTP URL`() {
            val url = "http://carrier.example/track"
            build(QuickActionKind.OPEN_LINK, QUICK_ACTION_URL_KEY, url) shouldBe Ready(View(url))
        }

        @ParameterizedTest
        @ValueSource(strings = ["javascript:alert(1)", "file:///tmp/test", "https:///track", "https://bad host/", ""])
        fun `drops invalid URLs`(template: String) {
            build(QuickActionKind.OPEN_LINK, QUICK_ACTION_URL_KEY, template) shouldBe Dropped(DropReason.INVALID_URL)
        }

        @ParameterizedTest
        @ValueSource(strings = ["{{title}}", "{{title}}://carrier.example", "https://{{title}}/track", "https://{{title}}@carrier.example"])
        fun `requires a literal scheme and authority`(template: String) {
            build(QuickActionKind.OPEN_LINK, QUICK_ACTION_URL_KEY, template, "https://evil.example") shouldBe
                Dropped(DropReason.INVALID_URL)
        }
    }

    @Test
    fun `details is ready without values`() {
        builder.build(QuickActionButton(QuickActionKind.DETAILS), {
            error("Unexpected token lookup")
        }, { error("Unexpected field lookup") }) shouldBe
            Ready(QuickActionTarget.OpenDetails)
    }

    private fun build(
        kind: QuickActionKind,
        key: String,
        template: String,
        value: String = "",
    ): QuickActionBuild = builder.build(QuickActionButton(kind, params = mapOf(key to template)), { value }, { null })

    private fun epochMillis(instant: String): Long = Instant.parse(instant).toEpochMilli()
}
