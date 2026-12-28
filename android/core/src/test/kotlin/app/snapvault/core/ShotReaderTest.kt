package app.snapvault.core

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShotReaderTest {
    private val taken = LocalDate.of(2026, 12, 28)
    private fun read(text: String) = ShotReader.read(text.trimIndent(), taken, dayFirst = false)
    private fun check(reading: Reading, kind: ShotKind, vararg fields: Pair<Field, String?>) {
        assertEquals(kind, reading.kind)
        fields.forEach { (field, value) -> assertEquals(value, reading.details.text(field), field.name) }
    }

    @Test
    fun place() = check(
        read("9:41\nNori House\n4.6 (812 reviews)\nRamen restaurant\n12 Mill Street, Brooklyn\nOpen until 10 PM\nDirections"),
        ShotKind.PLACE, Field.NAME to "Nori House", Field.ADDRESS to "12 Mill Street, Brooklyn", Field.HOURS to "Open until 10 PM",
    )

    @Test
    fun product() = check(
        read("Arc floor lamp\n$89.00\nFree shipping\nSold by Halden Home\nAdd to cart"),
        ShotKind.PRODUCT, Field.NAME to "Arc floor lamp", Field.PRICE to "$89.00", Field.SHOP to "Halden Home",
    )

    @Test
    fun eventIgnoresTheClockOfThePhone() = check(
        read("12:05\n85%\nOpen Air\nSaturday, June 14, 2027\n7:30 PM\nRiver Park\nGet tickets"),
        ShotKind.EVENT, Field.NAME to "Open Air", Field.DATE to "2027-06-14", Field.TIME to "19:30", Field.PLACE to "River Park",
    )

    @Test
    fun flight() = check(
        read("Boarding pass\nAMS → LIS\nFlight TP 671\n20 June\nDeparts 9:40 AM\nGate B12\nSeat 14C"),
        ShotKind.FLIGHT, Field.ROUTE to "AMS to LIS", Field.DATE to "2027-06-20", Field.TIME to "09:40", Field.GATE to "B12", Field.SEAT to "14C",
    )

    @Test
    fun task() = check(
        read("Sam\nCan you send the lease by Friday?\nThanks!"),
        ShotKind.TASK, Field.NAME to "Can you send the lease by Friday?", Field.DATE to "2027-01-01",
    )

    @Test
    fun receipt() {
        val receipt = read("Greenleaf Market\nReceipt\nMay 2\nMilk $3.10\nSubtotal $39.00\nTax $3.10\nTotal $42.10\nVisa")
        check(receipt, ShotKind.RECEIPT, Field.SHOP to "Greenleaf Market", Field.TOTAL to "$42.10", Field.DATE to "2026-05-02")
        assertTrue(receipt.details.getValue(Field.TOTAL).sure)
        // The words and the amounts in two columns
        val columns = read("Greenleaf Market\nReceipt\nSubtotal\nTax\nTotal\n$39.00\n$3.10\n$42.10")
        assertEquals("$42.10", columns.details.text(Field.TOTAL))
        assertFalse(columns.details.getValue(Field.TOTAL).sure)
    }

    @Test
    fun otherKeepsLinksAndContacts() = check(
        read("Wifi help\nhttps://example.com/help.\nMail us: help@example.com\n(555) 010-0199"),
        ShotKind.OTHER, Field.LINK to "https://example.com/help", Field.EMAIL to "help@example.com", Field.PHONE to "(555) 010-0199",
    )

    @Test
    fun aPictureWithoutTextIsOther() = assertEquals(Reading(ShotKind.OTHER, emptyMap()), read(""))

    @Test
    fun theAiCannotOverwriteWhatThePersonTypedOrInventNumbers() {
        val known = mapOf(Field.NAME to Detail("My lamp", byHand = true), Field.SHOP to Detail("Halden"))
        val merged = FieldRules.merge(
            ShotKind.PRODUCT, known, mapOf(Field.NAME to "Arc lamp", Field.PRICE to "$98", Field.DATE to "2027-01-01"), emptySet(), "Arc lamp $89",
        )
        assertEquals("My lamp", merged.text(Field.NAME))
        assertFalse(merged.getValue(Field.PRICE).sure)
        assertEquals(Detail("Halden", sure = false), merged[Field.SHOP])
        assertNull(merged[Field.DATE], "a product has no date")
        assertNull(FieldRules.clean(Field.DATE, "14 June"))
        assertNull(FieldRules.clean(Field.TIME, "25:00"))
    }
}
