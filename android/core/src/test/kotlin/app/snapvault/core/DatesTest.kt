package app.snapvault.core

import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DatesTest {
    private val taken = LocalDate.of(2026, 12, 28) // a Monday
    private val uk = Dates(taken, dayFirst = true)
    private val us = Dates(taken, dayFirst = false)
    private fun day(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d)

    @Test
    fun aDateWithoutAYearIsTheNextOne() {
        assertEquals(day(2027, 6, 14), uk.find("Open Air, 14 June")?.date)
        assertEquals(day(2027, 6, 14), us.find("June 14 at 7:30 PM")?.date)
        assertEquals(day(2026, 12, 20), uk.find("20 Dec")?.date, "a few days ago stays in this year")
        assertEquals(day(2028, 2, 29), uk.find("29 February")?.date)
    }

    @Test
    fun theWeekdayPicksTheYear() = assertEquals(day(2025, 6, 14), uk.find("Sat 14 June")?.date)

    @Test
    fun readsTheUsualWaysToWriteADate() {
        listOf("14 June 2027", "14th of June 2027", "June 14, 2027", "Jun 14th 2027", "2027-06-14", "14/06/2027", "14.06.27", "Mon, 14 Jun 2027")
            .forEach { assertEquals(day(2027, 6, 14), uk.find("See you $it!")?.date, it) }
        assertNull(uk.find("Call 555 0142 or pay 12.50"))
        assertNull(uk.find("31 June"))
    }

    @Test
    fun numbersFollowTheCountryAndSayWhenTheyAreUnclear() {
        assertEquals(day(2027, 3, 4), us.find("03/04/2027")?.date)
        assertEquals(day(2027, 4, 3), uk.find("03/04/2027")?.date)
        assertFalse(uk.find("03/04/2027")!!.sure)
        assertTrue(us.find("14/06/2027")!!.sure)
    }

    @Test
    fun relativeDaysCountFromTheScreenshot() {
        assertEquals(day(2026, 12, 29), uk.find("Dinner tomorrow?")?.date)
        assertEquals(day(2027, 1, 1), uk.find("Can you send the lease by Friday?")?.date)
        assertEquals(day(2027, 1, 4), uk.find("See you Monday")?.date)
    }

    @Test
    fun aReceiptIsNeverFromTheFuture() = assertEquals(day(2026, 5, 2), uk.find("2 May", past = true)?.date)

    @Test
    fun readsTimes() {
        assertEquals(listOf(LocalTime.of(19, 30), LocalTime.of(18, 0)), Dates.times("7:30 PM, doors 6pm"))
        assertEquals(listOf(LocalTime.of(0, 15), LocalTime.of(12, 0)), Dates.times("12:15 a.m. to 12 PM"))
        assertEquals(listOf(LocalTime.of(19, 30)), Dates.times("Starts 19:30"))
        assertEquals(emptyList(), Dates.times("Room 14, 25:99"))
    }
}
