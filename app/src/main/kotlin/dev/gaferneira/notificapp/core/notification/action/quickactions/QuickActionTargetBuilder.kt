package dev.gaferneira.notificapp.core.notification.action.quickactions

import dev.gaferneira.notificapp.core.extraction.ExtractedValueParser
import dev.gaferneira.notificapp.core.notification.action.CurrentTimeProvider
import dev.gaferneira.notificapp.core.notification.action.substituteTemplate
import dev.gaferneira.notificapp.domain.model.QuickActionButton
import dev.gaferneira.notificapp.domain.model.QuickActionKind
import dev.gaferneira.notificapp.domain.model.hasLiteralQuickActionWebHost
import dev.gaferneira.notificapp.domain.model.parseQuickActionWebUri
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.time.temporal.ChronoUnit
import java.util.Locale
import javax.inject.Inject

class QuickActionTargetBuilder
@Inject
constructor(
    private val timeProvider: CurrentTimeProvider,
) {
    /**
     * [resolveToken] supplies the raw value of one token (without braces), using the shared
     * built-in and extracted-field lookup. [fieldValue] supplies the raw value of a field by ID.
     */
    fun build(
        button: QuickActionButton,
        resolveToken: (String) -> String,
        fieldValue: (String) -> String?,
    ): QuickActionBuild {
        fun resolve(template: String?): String = template?.let { substituteTemplate(it, resolveToken) }.orEmpty()

        return when (button.kind) {
            QuickActionKind.CALENDAR -> buildCalendar(button, resolve(button.titleTemplate), fieldValue)
            QuickActionKind.SHARE -> buildShare(resolve(button.textTemplate))
            QuickActionKind.COPY -> buildCopy(resolve(button.textTemplate))
            QuickActionKind.MAPS -> buildMaps(resolve(button.queryTemplate))
            QuickActionKind.DIAL -> buildDial(resolve(button.numberTemplate))
            QuickActionKind.OPEN_LINK -> buildOpenLink(button.urlTemplate.orEmpty(), resolveToken)
            QuickActionKind.DETAILS -> QuickActionBuild.Ready(QuickActionTarget.OpenDetails)
        }
    }

    private fun buildCalendar(
        button: QuickActionButton,
        title: String,
        fieldValue: (String) -> String?,
    ): QuickActionBuild {
        val rawDate = button.dateFieldId?.let(fieldValue) ?: return QuickActionBuild.Dropped(DropReason.INVALID_DATE)
        val zone = timeProvider.zone()
        val today = Instant.ofEpochMilli(timeProvider.nowEpochMillis()).atZone(zone).toLocalDate()
        val date = ExtractedValueParser.parseDate(rawDate, zone, today)
        val time = button.timeFieldId?.let(fieldValue)?.let(::parseTime)

        val target =
            date?.let {
                try {
                    calendarTarget(it, time, zone, title, button.durationMinutes)
                } catch (_: ArithmeticException) {
                    // Extreme epoch values can overflow when rounded to midnight or extended by the duration.
                    null
                }
            }
        return target?.let { QuickActionBuild.Ready(it) } ?: QuickActionBuild.Dropped(DropReason.INVALID_DATE)
    }

    private fun calendarTarget(
        date: LocalDate,
        time: LocalTime?,
        zone: ZoneId,
        title: String,
        durationMinutes: Int,
    ): QuickActionTarget.InsertCalendarEvent {
        // CalendarContract requires all-day events to begin and end at UTC midnight.
        val begin =
            time?.let { date.atTime(it).atZone(zone).toInstant() }
                ?: date.atStartOfDay().toInstant(ZoneOffset.UTC)
        val end =
            if (time == null) {
                date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC)
            } else {
                begin.plus(durationMinutes.toLong(), ChronoUnit.MINUTES)
            }
        return QuickActionTarget.InsertCalendarEvent(title, begin.toEpochMilli(), end.toEpochMilli(), allDay = time == null)
    }

    private fun buildShare(text: String): QuickActionBuild = if (text.isBlank()) {
        QuickActionBuild.Dropped(DropReason.BLANK_VALUE)
    } else {
        QuickActionBuild.Ready(QuickActionTarget.ShareText(text))
    }

    private fun buildCopy(text: String): QuickActionBuild = if (text.isBlank()) {
        QuickActionBuild.Dropped(DropReason.BLANK_VALUE)
    } else {
        QuickActionBuild.Ready(QuickActionTarget.CopyText(text))
    }

    private fun buildMaps(query: String): QuickActionBuild = if (query.isBlank()) {
        QuickActionBuild.Dropped(DropReason.BLANK_VALUE)
    } else {
        QuickActionBuild.Ready(QuickActionTarget.View("geo:0,0?q=${encodeUriValue(query)}"))
    }

    private fun buildDial(number: String): QuickActionBuild {
        val digits = number.filter { it in '0'..'9' }
        val prefix = if (number.trimStart().startsWith('+')) "+" else ""
        return if (digits.isEmpty()) {
            QuickActionBuild.Dropped(DropReason.NO_DIGITS)
        } else {
            QuickActionBuild.Ready(QuickActionTarget.View("tel:$prefix$digits"))
        }
    }

    private fun buildOpenLink(
        template: String,
        resolveToken: (String) -> String,
    ): QuickActionBuild {
        val trimmed = template.trim()
        val uri = if (hasLiteralQuickActionWebHost(trimmed)) {
            parseQuickActionWebUri(substituteTemplate(trimmed, resolveToken, ::encodeUriValue))
        } else {
            null
        }
        return uri?.let { QuickActionBuild.Ready(QuickActionTarget.View(it.toString())) }
            ?: QuickActionBuild.Dropped(DropReason.INVALID_URL)
    }

    private fun encodeUriValue(value: String): String = URLEncoder
        .encode(value, Charsets.UTF_8.name())
        .replace("+", "%20")
        .replace("*", "%2A")
        .replace("%7E", "~")

    private fun parseTime(value: String): LocalTime? = timeFormats.firstNotNullOfOrNull { formatter ->
        try {
            LocalTime.parse(value.trim(), formatter)
        } catch (_: DateTimeParseException) {
            null
        }
    }

    private companion object {
        val timeFormats: List<DateTimeFormatter> =
            listOf("H:mm[:ss]", "H'h'mm", "h[:mm[:ss]] a").map { pattern ->
                DateTimeFormatterBuilder()
                    .parseCaseInsensitive()
                    .appendPattern(pattern)
                    .toFormatter(Locale.ENGLISH)
                    .withResolverStyle(ResolverStyle.STRICT)
            }
    }
}
