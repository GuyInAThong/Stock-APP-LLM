package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.ExpiryLevel
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.assignDatedUnits
import com.example.llmstock.data.model.effectiveFreshDays
import com.example.llmstock.data.model.expiryStatus
import com.example.llmstock.data.model.soonestBatch
import com.example.llmstock.data.model.withEstimatedUnitAdded
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessModelTests {

    private val today = "2026-12-17"

    private fun item(
        category: String? = null,
        freshDays: Int? = null,
        quantity: Int = 1,
        batches: List<Batch>? = null
    ) = Item(
        id = "x", name = "Item", barcode = null, quantity = quantity, minQuantity = 0,
        location = "FRIDGE", imageUrl = null, category = category, freshDays = freshDays, batches = batches
    )

    private fun printed(date: String, qty: Int = 1) = Batch(id = "p$date", quantity = qty, expiryDate = date)
    private fun estimated(date: String, qty: Int = 1) =
        Batch(id = "e$date", quantity = qty, expiryDate = date, dateType = DateType.ESTIMATED, startDate = today)

    @Test
    fun effectiveDays_prefersItemOverCategory_andIgnoresInvalid() {
        assertEquals(5, item(category = "fresh_food").effectiveFreshDays)
        assertEquals(10, item(category = "fresh_food", freshDays = 10).effectiveFreshDays)
        assertEquals(5, item(category = "fresh_food", freshDays = 0).effectiveFreshDays)
        assertEquals(5, item(category = "fresh_food", freshDays = -4).effectiveFreshDays)
        assertEquals(5, item(category = "fresh_food", freshDays = FreshnessDefaults.MAX_DAYS + 1).effectiveFreshDays)
        assertNull(item(category = "pantry").effectiveFreshDays)
        assertNull(item(category = null).effectiveFreshDays)
    }

    @Test
    fun categoryDefault_understandsLegacyAndLocalizedValues() {
        assertEquals(7, FreshnessDefaults.forCategory("Dairy & chilled"))
        assertEquals(7, FreshnessDefaults.forCategory("dairy"))
        assertNull(FreshnessDefaults.forCategory(""))
        assertNull(FreshnessDefaults.forCategory(null))
    }

    @Test
    fun estimatedUnit_startsTodayAndEndsAfterPeriod() {
        val result = item(category = "fresh_food", quantity = 0).withEstimatedUnitAdded(today)!!

        val batch = result.batchList.single()
        assertEquals(1, result.quantity)
        assertEquals(DateType.ESTIMATED, batch.dateType)
        assertEquals(today, batch.startDate)
        assertEquals("2026-12-22", batch.expiryDate)
    }

    @Test
    fun estimatedUnit_withoutAnyPeriod_isRefused() {
        assertNull(item(category = "pantry").withEstimatedUnitAdded(today))
    }

    @Test
    fun estimatedUnit_sameDayMergesButPrintedDateStaysSeparate() {
        val base = item(category = "fresh_food", quantity = 0)
        val twice = base.withEstimatedUnitAdded(today)!!.withEstimatedUnitAdded(today)!!
        assertEquals(1, twice.batchList.size)
        assertEquals(2, twice.batchList.single().quantity)

        val mixed = twice.withBatchAdded(1, "2026-12-22")
        assertEquals(2, mixed.batchList.size)
        assertEquals(3, mixed.quantity)
    }

    @Test
    fun estimatedUnit_crossesYearBoundary() {
        val result = item(freshDays = 20, quantity = 0).withEstimatedUnitAdded("2026-12-20")!!
        assertEquals("2027-01-09", result.batchList.single().expiryDate)
    }

    @Test
    fun assignEstimated_usesUndatedUnitsFirst() {
        val result = assignDatedUnits(3, null, 2, "2026-12-22", DateType.ESTIMATED, today)

        assertEquals(3, result.total)
        assertEquals(DateType.ESTIMATED, result.batches.single().dateType)
        assertEquals(today, result.batches.single().startDate)
    }

    @Test
    fun status_marksEstimatedSoonestBatch() {
        val status = item(batches = listOf(estimated("2026-12-18"))).expiryStatus(today, leadDays = 3)

        assertEquals(ExpiryLevel.SOON, status.level)
        assertTrue(status.estimated)
    }

    @Test
    fun status_printedWinsATie() {
        val tie = item(quantity = 2, batches = listOf(estimated("2026-12-20"), printed("2026-12-20")))

        assertEquals(DateType.PRINTED, tie.soonestBatch!!.dateType)
        assertFalse(tie.expiryStatus(today).estimated)
    }

    @Test
    fun status_earlierEstimateBeatsLaterPrinted() {
        val mixed = item(quantity = 2, batches = listOf(printed("2027-02-01"), estimated("2026-12-18")))

        assertEquals("2026-12-18", mixed.soonestBatch!!.expiryDate)
        assertTrue(mixed.expiryStatus(today).estimated)
    }

    @Test
    fun status_leadTimeIsConfigurable() {
        val item = item(batches = listOf(printed("2026-12-24")))

        assertEquals(ExpiryLevel.OK, item.expiryStatus(today, leadDays = 3).level)
        assertEquals(ExpiryLevel.SOON, item.expiryStatus(today, leadDays = 7).level)
        assertEquals(ExpiryLevel.OK, item.expiryStatus(today, leadDays = 0).level)
    }

    @Test
    fun leadZero_stillFlagsTodayAndExpired() {
        assertEquals(ExpiryLevel.TODAY, item(batches = listOf(printed(today))).expiryStatus(today, 0).level)
        assertEquals(ExpiryLevel.EXPIRED, item(batches = listOf(printed("2026-12-16"))).expiryStatus(today, 0).level)
    }
}
