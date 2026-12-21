package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.BatchDateError
import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.assignDatedUnits
import com.example.llmstock.data.model.updateBatchDates
import com.example.llmstock.data.model.validateBatchDates
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BatchDatesTests {
    private val today = "2026-12-20"

    private fun estimated(qty: Int, bought: String = "2026-12-10") =
        Batch(id = "e", quantity = qty, expiryDate = "2026-12-15", dateType = DateType.ESTIMATED, startDate = bought)

    @Test
    fun clockStart_isOpenedWhenSetOtherwiseBought() {
        assertEquals("2026-12-10", estimated(1).clockStart)
        assertEquals("2026-12-18", estimated(1).copy(openedDate = "2026-12-18").clockStart)
        assertNull(Batch(quantity = 1).clockStart)
    }

    @Test
    fun opening_recalculatesAnEstimatedExpiryFromTheOpenedDay() {
        val result = updateBatchDates(listOf(estimated(1)), "e", 1, "2026-12-10", "2026-12-18", 5, today)
        val batch = result.single()
        assertEquals("2026-12-18", batch.openedDate)
        assertEquals("2026-12-23", batch.expiryDate)
    }

    @Test
    fun clearingTheOpenedDate_fallsBackToTheBoughtDate() {
        val opened = estimated(1).copy(openedDate = "2026-12-18", expiryDate = "2026-12-23")
        val batch = updateBatchDates(listOf(opened), "e", 1, "2026-12-10", null, 5, today).single()
        assertNull(batch.openedDate)
        assertEquals("2026-12-15", batch.expiryDate)
    }

    @Test
    fun aPrintedDateIsNeverRecalculated() {
        val printed = Batch(id = "p", quantity = 1, expiryDate = "2027-03-01")
        val batch = updateBatchDates(listOf(printed), "p", 1, "2026-12-01", "2026-12-18", 5, today).single()
        assertEquals("2027-03-01", batch.expiryDate)
        assertEquals("2026-12-18", batch.openedDate)
    }

    @Test
    fun openingSomeUnits_splitsThemOffAndKeepsTheTotal() {
        val result = updateBatchDates(listOf(estimated(4)), "e", 1, "2026-12-10", "2026-12-18", 5, today)
        assertEquals(2, result.size)
        assertEquals(4, result.sumOf { it.quantity })
        val sealed = result.first { it.openedDate == null }
        val opened = result.first { it.openedDate != null }
        assertEquals(3, sealed.quantity)
        assertEquals("2026-12-15", sealed.expiryDate)
        assertEquals(1, opened.quantity)
        assertEquals("2026-12-23", opened.expiryDate)
    }

    @Test
    fun invalidDates_leaveTheBatchesUnchanged() {
        val start = listOf(estimated(2))
        assertEquals(start, updateBatchDates(start, "e", 1, "2026-12-10", "2026-12-05", 5, today))
        assertEquals(start, updateBatchDates(start, "e", 1, "2026-12-10", "2026-12-25", 5, today))
        assertEquals(start, updateBatchDates(start, "missing", 1, null, null, 5, today))
    }

    @Test
    fun validate_reportsTheReason() {
        assertEquals(BatchDateError.OPENED_BEFORE_BOUGHT, validateBatchDates("2026-12-10", "2026-12-05", today))
        assertEquals(BatchDateError.DATE_IN_FUTURE, validateBatchDates("2026-12-21", null, today))
        assertNull(validateBatchDates(null, null, today))
        assertNull(validateBatchDates("2026-12-10", "2026-12-10", today))
    }

    @Test
    fun newUnits_neverMergeIntoAnOpenedBatch() {
        val opened = Batch(id = "o", quantity = 1, expiryDate = "2027-01-10", openedDate = "2026-12-18")
        val result = assignDatedUnits(total = 2, batches = listOf(opened), units = 1, expiryDate = "2027-01-10")
        assertEquals(2, result.batches.size)
        assertEquals(1, result.batches.count { it.openedDate == null })
    }

    @Test
    fun olderPayloadWithoutOpenedDate_stillReads() {
        val json = """{"id":"x","quantity":2,"expiryDate":"2027-01-10","dateType":"ESTIMATED","startDate":"2026-12-01"}"""
        val batch = Gson().fromJson(json, Batch::class.java)
        assertNull(batch.openedDate)
        assertEquals("2026-12-01", batch.clockStart)
    }
}
