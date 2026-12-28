package app.snapvault.core

import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NewsAndSearchTest {
    private val monday = LocalDate.of(2026, 12, 28)
    private fun details(vararg fields: Pair<Field, String>) = fields.associate { it.first to Detail(it.second) }

    @Test
    fun speaksUpOnlyForADateAPriceOrATask() {
        fun found(kind: ShotKind, title: String, vararg fields: Pair<Field, String>) = News.found(kind, title, details(*fields), monday, Locale.UK)
        assertEquals("Open Air, 14 June" to "Add to calendar?", found(ShotKind.EVENT, "Open Air", Field.DATE to "2027-06-14"))
        assertEquals("Arc lamp, $89" to "Add to shopping list?", found(ShotKind.PRODUCT, "Arc lamp", Field.PRICE to "$89"))
        assertEquals("Send the lease" to "Set reminder?", found(ShotKind.TASK, "Send the lease"))
        assertNull(found(ShotKind.EVENT, "Old concert", Field.DATE to "2026-06-14"))
        assertNull(found(ShotKind.PLACE, "Nori House"))
        assertEquals("Open Air, June 14", News.found(ShotKind.EVENT, "Open Air", details(Field.DATE to "2027-06-14"), monday, Locale.US)?.first)
    }

    @Test
    fun theWeekInOneLine() {
        val saturday = monday.plusDays(5)
        assertEquals("5 new screenshots sorted, 1 event this weekend.", News.week(5, listOf(saturday, monday), monday))
        assertEquals("1 new screenshot sorted.", News.week(1, listOf(saturday.plusDays(7)), monday))
        assertEquals("2 new screenshots sorted, 1 event this weekend.", News.week(2, listOf(saturday.plusDays(1)), saturday.plusDays(1)))
        assertNull(News.week(0, listOf(saturday), monday))
    }

    @Test
    fun addsUpReceiptsByCurrency() {
        assertEquals("$61.40 and £12.00", Money.total(listOf("$42.10", "£12", "$19.30", "none")))
        assertEquals("$1234.50", Money.total(listOf("$1,234.50")))
        assertNull(Money.total(emptyList()))
    }

    @Test
    fun searchesTheBeginningOfEveryWord() {
        assertEquals("\"ramen*\" \"mill*\"", WordSearch.strict("the Ramen on Mill"))
        assertEquals("\"restauran*\" OR \"mill*\"", WordSearch.wide("restaurants Mill"))
        assertNull(WordSearch.strict(" \"* "))
    }
}
