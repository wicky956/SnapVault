package app.snapvault.core

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs

/** Finds dates and times in text. A screenshot often leaves the year out, so it is worked out from the day it was taken. */
class Dates(private val taken: LocalDate, private val dayFirst: Boolean) {

    data class Found(val date: LocalDate, val sure: Boolean, val at: Int)

    /** The first date in [text]. [past] is for receipts, whose date is never after the day of the screenshot. */
    fun find(text: String, past: Boolean = false): Found? =
        listOfNotNull(iso(text), dayMonth(text, past), monthDay(text, past), numbers(text), relative(text, past)).minWithOrNull(
            compareBy({ it.at }, { !it.sure }),
        )

    private fun iso(text: String) = ISO.find(text)?.let { m ->
        date(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())?.let { Found(it, true, m.range.first) }
    }

    private fun dayMonth(text: String, past: Boolean) = DAY_MONTH.findAll(text).firstNotNullOfOrNull { m ->
        named(m, m.groupValues[1], day = m.groupValues[2], month = m.groupValues[3], year = m.groupValues[4], past)
    }

    private fun monthDay(text: String, past: Boolean) = MONTH_DAY.findAll(text).firstNotNullOfOrNull { m ->
        named(m, m.groupValues[1], day = m.groupValues[3], month = m.groupValues[2], year = m.groupValues[4], past)
    }

    private fun named(match: MatchResult, weekday: String, day: String, month: String, year: String, past: Boolean): Found? {
        val monthNumber = MONTHS.indexOf(month.take(3).lowercase()) + 1
        val date = if (year.isNotEmpty()) {
            date(year.toInt(), monthNumber, day.toInt())
        } else {
            val monthDay = runCatching { MonthDay.of(monthNumber, day.toInt()) }.getOrNull() ?: return null
            guessYear(monthDay, weekday(weekday), past)
        }
        return date?.let { Found(it, true, match.range.first) }
    }

    private fun guessYear(day: MonthDay, weekday: DayOfWeek?, past: Boolean): LocalDate? {
        val options = (taken.year - 1..taken.year + 6).filter { day.isValidYear(it) }.map { day.atYear(it) }
        // "Sat 14 June" fits only some years.
        weekday?.let { w -> options.filter { it.dayOfWeek == w }.minByOrNull { abs(ChronoUnit.DAYS.between(taken, it)) } }?.let { return it }
        // A date a little before the screenshot is more likely past than a year away.
        return if (past) options.lastOrNull { it <= taken } else options.firstOrNull { it >= taken.minusDays(14) }
    }

    private fun numbers(text: String): Found? = NUMBERS.findAll(text).firstNotNullOfOrNull { m ->
        val (first, _, second, yearText) = m.destructured
        val a = first.toInt()
        val b = second.toInt()
        val year = yearText.toInt().let { if (it < 100) 2000 + it else it }
        val asDayFirst = date(year, b, a)
        val asMonthFirst = date(year, a, b)
        val best = (if (dayFirst) asDayFirst ?: asMonthFirst else asMonthFirst ?: asDayFirst) ?: return@firstNotNullOfOrNull null
        val clear = asDayFirst == null || asMonthFirst == null || asDayFirst == asMonthFirst
        Found(best, clear, m.range.first)
    }

    private fun relative(text: String, past: Boolean): Found? {
        if (past) return null
        val m = RELATIVE.find(text) ?: return null
        val word = m.value.lowercase()
        val date = when {
            word == "today" || word == "tonight" -> taken
            word == "tomorrow" -> taken.plusDays(1)
            else -> taken.with(TemporalAdjusters.next(weekday(word.substringAfterLast(' '))!!))
                .let { if (word.startsWith("next ") && ChronoUnit.DAYS.between(taken, it) < 7 && it.dayOfWeek > taken.dayOfWeek) it.plusWeeks(1) else it }
        }
        // "Next Friday" means different days to different people.
        return Found(date, !word.startsWith("next "), m.range.first)
    }

    private fun date(year: Int, month: Int, day: Int): LocalDate? =
        try {
            LocalDate.of(year, month, day).takeIf { it.year in 1990..2100 }
        } catch (_: DateTimeException) {
            null
        }

    private fun weekday(text: String): DayOfWeek? =
        if (text.isEmpty()) null else DayOfWeek.entries.firstOrNull { it.name.startsWith(text.take(3).uppercase()) }

    companion object {
        private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")
        private const val MONTH =
            "(jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|june?|july?|aug(?:ust)?|sept?(?:ember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?)"
        private const val WEEKDAY = "(mon|tues?|wed(?:nes)?|thu(?:rs)?|fri|sat(?:ur)?|sun)(?:day)?"
        private const val YEAR = "(?:,?\\s+(20\\d\\d)\\b)?"
        private val ISO = Regex("""\b(20\d\d)-(\d{1,2})-(\d{1,2})\b""")
        private val DAY_MONTH = Regex("""(?:\b$WEEKDAY[,.]?\s+)?\b(\d{1,2})(?:st|nd|rd|th)?(?:\s+of)?[\s-]+$MONTH\b\.?$YEAR""", RegexOption.IGNORE_CASE)
        private val MONTH_DAY = Regex("""(?:\b$WEEKDAY[,.]?\s+)?\b$MONTH\.?\s+(\d{1,2})(?:st|nd|rd|th)?\b(?!:)$YEAR""", RegexOption.IGNORE_CASE)
        private val NUMBERS = Regex("""\b(\d{1,2})([/.-])(\d{1,2})\2(\d{4}|\d{2})\b""")
        private val RELATIVE = Regex(
            """\b(?:today|tonight|tomorrow|(?:(?:this|next)\s)?(?:mon|tues|wednes|thurs|fri|satur|sun)day)\b""", RegexOption.IGNORE_CASE,
        )
        private val CLOCK = Regex("""\b(\d{1,2})(?:[:.](\d{2}))?\s?([ap])\.?m\b\.?|\b([01]?\d|2[0-3]):([0-5]\d)\b""", RegexOption.IGNORE_CASE)

        /** Every time of day in [text], in order. */
        fun times(text: String): List<LocalTime> = CLOCK.findAll(text).mapNotNull { m ->
            val (hour, minute, half, hour24, minute24) = m.destructured
            if (half.isEmpty()) {
                LocalTime.of(hour24.toInt(), minute24.toInt())
            } else {
                val h = hour.toInt()
                val min = minute.ifEmpty { "0" }.toInt()
                if (h !in 1..12 || min > 59) null else LocalTime.of(h % 12 + if (half.lowercase() == "p") 12 else 0, min)
            }
        }.toList()
    }
}
