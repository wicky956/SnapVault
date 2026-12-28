package app.snapvault.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words of notifications. They appear only when there is something to do. */
object News {
    private fun day(date: LocalDate, locale: Locale) =
        date.format(DateTimeFormatter.ofPattern(if (locale.country == "US") "MMMM d" else "d MMMM", locale))

    /** "Open Air, 14 June" and "Add to calendar?", or null when there is no date, price or task in it. */
    fun found(kind: ShotKind, title: String, details: Details, today: LocalDate, locale: Locale): Pair<String, String>? {
        val date = details.text(Field.DATE)?.let(LocalDate::parse)
        val price = details.text(Field.PRICE) ?: details.text(Field.TOTAL)
        val line = when (kind) {
            ShotKind.EVENT, ShotKind.FLIGHT -> if (date == null || date < today) return null else "$title, ${day(date, locale)}"
            ShotKind.TASK -> if (date == null) title else "$title, ${day(date, locale)}"
            ShotKind.PRODUCT, ShotKind.RECEIPT -> if (price == null) return null else "$title, $price"
            ShotKind.PLACE, ShotKind.OTHER -> return null
        }
        return line to "${kind.action.label}?"
    }

    /** "5 new screenshots sorted, 1 event this weekend." Null after a week without new screenshots. */
    fun week(sorted: Int, eventDates: List<LocalDate>, today: LocalDate): String? {
        if (sorted == 0) return null
        val saturday = today.plusDays((DayOfWeek.SATURDAY.value - today.dayOfWeek.value).toLong().coerceAtLeast(0))
        val events = eventDates.count { it in maxOf(today, saturday.minusDays(if (today.dayOfWeek == DayOfWeek.SUNDAY) 1 else 0))..saturday.plusDays(1) }
        val news = "$sorted new screenshot${if (sorted == 1) "" else "s"} sorted"
        return if (events == 0) "$news." else "$news, $events event${if (events == 1) "" else "s"} this weekend."
    }

    fun soon(kind: ShotKind, title: String, date: LocalDate, time: LocalTime?, today: LocalDate, clock: DateTimeFormatter): String? {
        val day = when (date) {
            today -> "today"
            today.plusDays(1) -> "tomorrow"
            else -> return null
        }
        if (kind != ShotKind.EVENT && kind != ShotKind.FLIGHT) return null
        return "$title is $day${time?.let { " at ${it.format(clock)}" }.orEmpty()}."
    }
}
