package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.assignDatedUnits
import com.example.llmstock.data.model.trimBatchesToTotal
import com.example.llmstock.ui.viewmodel.ItemEditUiState
import com.example.llmstock.ui.viewmodel.hasUnacceptableUndatedUnits
import com.example.llmstock.ui.viewmodel.untrackedQuantity
import com.example.llmstock.ui.viewmodel.withAutoEstimatedDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchEditTests {

    private fun b(id: String, qty: Int, date: String?) = Batch(id = id, quantity = qty, expiryDate = date)

    @Test
    fun trim_dropsEmptyAndTrimsSoonestFirst() {
        val result = trimBatchesToTotal(listOf(b("late", 2, "2027-03-01"), b("soon", 2, "2027-01-10"), b("zero", 0, "2027-02-01")), 3)

        assertEquals(listOf("late", "soon"), result!!.map { it.id })
        assertEquals(2, result.first { it.id == "late" }.quantity)
        assertEquals(1, result.first { it.id == "soon" }.quantity)
    }

    @Test
    fun trim_nullAndZeroTotalGiveNull() {
        assertNull(trimBatchesToTotal(null, 5))
        assertNull(trimBatchesToTotal(emptyList(), 5))
        assertNull(trimBatchesToTotal(listOf(b("a", 2, "2027-01-10")), 0))
        assertNull(trimBatchesToTotal(listOf(b("a", 2, "2027-01-10")), -3))
    }

    @Test
    fun trim_keepsListWhenTotalIsLargeEnough() {
        val batches = listOf(b("a", 2, "2027-01-10"))
        assertEquals(batches, trimBatchesToTotal(batches, 2))
        assertEquals(batches, trimBatchesToTotal(batches, 9))
    }

    @Test
    fun assign_usesUndatedUnitsFirstWithoutGrowingTotal() {
        val result = assignDatedUnits(total = 3, batches = null, units = 2, expiryDate = "2027-01-10")

        assertEquals(3, result.total)
        assertEquals(2, result.batches.single().quantity)
    }

    @Test
    fun assign_growsTotalWhenMoreUnitsThanUndated() {
        val start = listOf(b("a", 2, "2027-01-10"))
        val result = assignDatedUnits(total = 3, batches = start, units = 4, expiryDate = "2027-02-01")

        assertEquals(6, result.total) // 1 undated used, 3 new units
        assertEquals(6, result.batches.sumOf { it.quantity })
    }

    @Test
    fun assign_sameDateMergesIntoExistingBatch() {
        val start = listOf(b("a", 2, "2027-01-10"))
        val result = assignDatedUnits(total = 3, batches = start, units = 1, expiryDate = "2027-01-10")

        assertEquals(1, result.batches.size)
        assertEquals(3, result.batches.single().quantity)
        assertEquals("a", result.batches.single().id)
        assertEquals(3, result.total)
    }

    @Test
    fun assign_zeroUnitsChangesNothing() {
        val start = listOf(b("a", 2, "2027-01-10"))
        val result = assignDatedUnits(total = 3, batches = start, units = 0, expiryDate = "2027-02-01")

        assertEquals(3, result.total)
        assertEquals(start, result.batches)
    }

    @Test
    fun assign_resultNeverHasMoreTrackedThanTotal() {
        for (units in 1..6) {
            val result = assignDatedUnits(total = 4, batches = listOf(b("a", 1, "2027-01-10")), units = units, expiryDate = "2027-05-05")
            assertTrue(result.batches.sumOf { it.quantity } <= result.total)
        }
    }

    @Test
    fun newItem_withUndatedUnits_isBlockedFromSaving() {
        val form = ItemEditUiState(quantity = 2, originalUntracked = 0)

        assertEquals(2, form.untrackedQuantity)
        assertTrue(form.hasUnacceptableUndatedUnits)
    }

    @Test
    fun newItem_fullyDated_canSave() {
        val form = ItemEditUiState(quantity = 2, batches = listOf(b("a", 2, "2027-01-10")), originalUntracked = 0)

        assertFalse(form.hasUnacceptableUndatedUnits)
    }

    @Test
    fun legacyItem_isGrandfathered_butCannotGainMoreUndatedUnits() {
        val untouched = ItemEditUiState(quantity = 3, originalUntracked = 3)
        assertFalse(untouched.hasUnacceptableUndatedUnits)

        val loweredToTwo = untouched.copy(quantity = 2)
        assertFalse(loweredToTwo.hasUnacceptableUndatedUnits)

        val raisedToFour = untouched.copy(quantity = 4)
        assertTrue(raisedToFour.hasUnacceptableUndatedUnits)
    }

    @Test
    fun freshDaysFilled_datesOnlyNewUndatedUnits() {
        val form = ItemEditUiState(quantity = 3, originalUntracked = 1, freshDays = 4)

        val result = form.withAutoEstimatedDates("2027-01-10")

        assertEquals(1, result.untrackedQuantity)
        assertEquals("2027-01-14", result.batches?.single()?.expiryDate)
        assertFalse(result.hasUnacceptableUndatedUnits)
    }

    @Test
    fun freshDaysBlank_stillRequiresADate() {
        val form = ItemEditUiState(quantity = 2, originalUntracked = 0, category = "fresh_food")

        assertTrue(form.withAutoEstimatedDates("2027-01-10").hasUnacceptableUndatedUnits)
    }

    @Test
    fun zeroQuantityItem_canAlwaysSave() {
        assertFalse(ItemEditUiState(quantity = 0, originalUntracked = 0).hasUnacceptableUndatedUnits)
    }
}
