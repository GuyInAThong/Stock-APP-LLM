package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.expiryStatus
import com.example.llmstock.data.model.soonestExpiryDate
import com.example.llmstock.util.IsoDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.TimeZone

class IsoDateTests {

    @Test
    fun parse_epochAndKnownDates() {
        assertEquals(0L, IsoDate.parse("1970-01-01"))
        assertEquals(1L, IsoDate.parse("1970-01-02"))
        assertEquals(-1L, IsoDate.parse("1969-12-31"))
        assertEquals(20_454L, IsoDate.parse("2026-01-01"))
    }

    @Test
    fun parse_rejectsImpossibleOrMalformedDates() {
        assertNull(IsoDate.parse(null))
        assertNull(IsoDate.parse(""))
        assertNull(IsoDate.parse("2027-02-29"))
        assertNull(IsoDate.parse("2027-13-01"))
        assertNull(IsoDate.parse("2027-00-10"))
        assertNull(IsoDate.parse("2027-04-31"))
        assertNull(IsoDate.parse("27-01-10"))
        assertNull(IsoDate.parse("10/01/2027"))
        assertTrue(IsoDate.isValid("2028-02-29"))
        assertFalse(IsoDate.isValid("2100-02-29"))
        assertTrue(IsoDate.isValid("2000-02-29"))
    }

    @Test
    fun format_roundTripsEveryDayAcrossSeveralYears() {
        val start = IsoDate.parse("1999-12-25")!!
        for (offset in 0..9000) {
            val day = start + offset
            assertEquals(day, IsoDate.parse(IsoDate.format(day)))
        }
    }

    @Test
    fun addDays_crossesMonthYearAndLeapBoundaries() {
        assertEquals("2027-01-01", IsoDate.addDays("2026-12-31", 1))
        assertEquals("2028-02-29", IsoDate.addDays("2028-02-28", 1))
        assertEquals("2028-03-01", IsoDate.addDays("2028-02-29", 1))
        assertEquals("2026-12-17", IsoDate.addDays("2027-01-16", -30))
        assertNull(IsoDate.addDays("garbage", 3))
    }

    @Test
    fun daysBetween_countsSignedWholeDays() {
        assertEquals(0, IsoDate.daysBetween("2026-12-17", "2026-12-17"))
        assertEquals(3, IsoDate.daysBetween("2026-12-17", "2026-12-20"))
        assertEquals(-2, IsoDate.daysBetween("2026-12-17", "2026-12-15"))
        assertEquals(365, IsoDate.daysBetween("2026-12-17", "2027-12-17"))
        assertNull(IsoDate.daysBetween("2026-12-17", null))
    }

    @Test
    fun today_usesTheGivenTimeZone() {
        val instant = IsoDate.parse("2026-12-17")!! * 86_400_000L + 23 * 3_600_000L // 23:00 UTC
        assertEquals("2026-12-17", IsoDate.today(instant, TimeZone.getTimeZone("UTC")))
        assertEquals("2026-12-18", IsoDate.today(instant, TimeZone.getTimeZone("GMT+02:00")))
        assertEquals("2026-12-17", IsoDate.today(instant, TimeZone.getTimeZone("GMT-05:00")))
    }

    @Test
    fun utcMillis_roundTripsForDatePicker() {
        val millis = IsoDate.toUtcMillis("2027-03-09")!!
        assertEquals("2027-03-09", IsoDate.fromUtcMillis(millis))
        assertEquals("2027-03-09", IsoDate.fromUtcMillis(millis + 3_600_000L))
        assertEquals("1969-12-31", IsoDate.fromUtcMillis(-1L))
    }

    @Test
    fun display_usesPortugueseDayMonthYear_andKeepsBadInputVisible() {
        assertEquals("09/03/2027", IsoDate.display("2027-03-09"))
        assertEquals("01/01/1970", IsoDate.display("1970-01-01"))
        assertEquals("29/02/2028", IsoDate.display("2028-02-29"))
        // The locale must not change the order: the app always shows dd/MM/yyyy.
        assertEquals("09/03/2027", IsoDate.display("2027-03-09", java.util.Locale.US))
        assertEquals("", IsoDate.display(null))
        assertEquals("not a date", IsoDate.display("not a date"))
    }

    @Test
    fun status_levelsAroundTheLeadWindow() {
        val today = "2026-12-17"
        assertEquals(ExpiryLevel.EXPIRED, ExpiryStatus.of("2026-12-16", today).level)
        assertEquals(ExpiryLevel.TODAY, ExpiryStatus.of("2026-12-17", today).level)
        assertEquals(ExpiryLevel.SOON, ExpiryStatus.of("2026-12-18", today).level)
        assertEquals(ExpiryLevel.SOON, ExpiryStatus.of("2026-12-20", today).level)
        assertEquals(ExpiryLevel.OK, ExpiryStatus.of("2026-12-21", today).level)
        assertEquals(ExpiryLevel.SOON, ExpiryStatus.of("2026-12-24", today, leadDays = 7).level)
        assertEquals(ExpiryLevel.NONE, ExpiryStatus.of(null, today).level)
        assertEquals(ExpiryLevel.NONE, ExpiryStatus.of("not a date", today).level)
        assertEquals(-1, ExpiryStatus.of("2026-12-16", today).days)
    }

    @Test
    fun itemStatus_usesEarliestDatedBatch_andLegacyItemsAreNeverExpired() {
        val base = Item(id = "1", name = "Milk", barcode = null, quantity = 3, minQuantity = 0, location = "FRIDGE", imageUrl = null)
        val legacy = base
        assertNull(legacy.soonestExpiryDate)
        assertEquals(ExpiryLevel.NONE, legacy.expiryStatus("2026-12-17").level)

        val mixed = base.copy(
            batches = listOf(
                Batch(id = "a", quantity = 1, expiryDate = "2027-01-30"),
                Batch(id = "b", quantity = 1, expiryDate = "2026-12-19"),
                Batch(id = "c", quantity = 1, expiryDate = null)
            )
        )
        assertEquals("2026-12-19", mixed.soonestExpiryDate)
        assertEquals(ExpiryLevel.SOON, mixed.expiryStatus("2026-12-17").level)
    }

    @Test
    fun itemStatus_ignoresEmptyBatches() {
        val item = Item(
            id = "1", name = "Milk", barcode = null, quantity = 1, minQuantity = 0, location = "FRIDGE", imageUrl = null,
            batches = listOf(Batch(id = "x", quantity = 0, expiryDate = "2020-01-01"), Batch(id = "y", quantity = 1, expiryDate = "2027-05-05"))
        )
        assertEquals("2027-05-05", item.soonestExpiryDate)
    }
}
