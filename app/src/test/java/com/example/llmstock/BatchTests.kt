package com.example.llmstock

import com.example.llmstock.data.local.BatchListConverter
import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.Item
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatchTests {

    private fun item(quantity: Int, batches: List<Batch>? = null) = Item(
        id = "1", name = "Yogurt", barcode = "999", quantity = quantity, minQuantity = 0,
        location = "FRIDGE", imageUrl = null, batches = batches
    )

    private fun batch(id: String, qty: Int, date: String?) = Batch(id = id, quantity = qty, expiryDate = date)

    @Test
    fun legacyItem_hasNoBatches_andAllStockIsUntracked() {
        val legacy = item(quantity = 3)

        assertTrue(legacy.batchList.isEmpty())
        assertEquals(0, legacy.trackedQuantity)
        assertEquals(3, legacy.untrackedQuantity)
        assertFalse(legacy.needsBatchChoice)
    }

    @Test
    fun withBatchAdded_createsBatchAndRaisesTotal() {
        val result = item(2).withBatchAdded(amount = 3, expiryDate = "2027-01-10")

        assertEquals(5, result.quantity)
        assertEquals(1, result.batchList.size)
        assertEquals(3, result.batchList.first().quantity)
        assertEquals(2, result.untrackedQuantity)
    }

    @Test
    fun withBatchAdded_sameDateIncrementsExistingBatch() {
        val once = item(0).withBatchAdded(1, "2027-01-10")
        val twice = once.withBatchAdded(2, "2027-01-10")

        assertEquals(1, twice.batchList.size)
        assertEquals(3, twice.batchList.first().quantity)
        assertEquals(3, twice.quantity)
    }

    @Test
    fun withBatchAdded_differentDateOrTypeMakesNewBatch() {
        val result = item(0)
            .withBatchAdded(1, "2027-01-10")
            .withBatchAdded(1, "2027-02-01")
            .withBatchAdded(1, "2027-01-10", DateType.ESTIMATED, "2026-12-20")

        assertEquals(3, result.batchList.size)
        assertEquals(3, result.quantity)
    }

    @Test
    fun withBatchAdded_ignoresNonPositiveAmount() {
        val start = item(2)
        assertEquals(start, start.withBatchAdded(0, "2027-01-10"))
        assertEquals(start, start.withBatchAdded(-1, "2027-01-10"))
    }

    @Test
    fun needsBatchChoice_trueOnlyWithMoreThanOneSource() {
        val one = item(2, listOf(batch("a", 2, "2027-01-10")))
        val two = item(3, listOf(batch("a", 2, "2027-01-10"), batch("b", 1, "2027-02-01")))
        val batchPlusUntracked = item(3, listOf(batch("a", 2, "2027-01-10")))

        assertFalse(one.needsBatchChoice)
        assertTrue(two.needsBatchChoice)
        assertTrue(batchPlusUntracked.needsBatchChoice)
    }

    @Test
    fun withBatchRemoved_takesFromChosenBatchOnly() {
        val start = item(3, listOf(batch("a", 2, "2027-01-10"), batch("b", 1, "2027-02-01")))

        val result = start.withBatchRemoved("b")

        assertEquals(2, result.quantity)
        assertEquals(listOf("a"), result.batchList.map { it.id })
        assertEquals(2, result.batchList.first().quantity)
    }

    @Test
    fun withBatchRemoved_nullBatchUsesUntrackedUnitsAndRefusesWhenNone() {
        val mixed = item(3, listOf(batch("a", 2, "2027-01-10")))
        val removed = mixed.withBatchRemoved(null)
        assertEquals(2, removed.quantity)
        assertEquals(2, removed.trackedQuantity)

        val noUntracked = item(2, listOf(batch("a", 2, "2027-01-10")))
        assertEquals(noUntracked, noUntracked.withBatchRemoved(null))
    }

    @Test
    fun withBatchRemoved_unknownBatchChangesNothing() {
        val start = item(2, listOf(batch("a", 2, "2027-01-10")))
        assertEquals(start, start.withBatchRemoved("missing"))
    }

    @Test
    fun withQuantityDelta_decreaseTrimsSoonestBatchFirst() {
        // 1 untracked + 2 late + 2 soon. A plain decrease lowers the total; reconcile then trims
        // batches only once they no longer fit, soonest first.
        val start = item(5, listOf(batch("late", 2, "2027-03-01"), batch("soon", 2, "2027-01-10")))

        val afterOne = start.withQuantityDelta(-1)
        assertEquals(4, afterOne.quantity)
        assertEquals(4, afterOne.trackedQuantity)

        val afterTwo = afterOne.withQuantityDelta(-1)
        assertEquals(3, afterTwo.quantity)
        assertEquals(2, afterTwo.batchList.single { it.id == "late" }.quantity)
        assertEquals(1, afterTwo.batchList.single { it.id == "soon" }.quantity)
    }

    @Test
    fun withQuantityDelta_undatedBatchIsTrimmedLast() {
        val start = item(2, listOf(batch("none", 1, null), batch("dated", 1, "2027-01-10")))

        val result = start.withQuantityDelta(-1)

        assertEquals(listOf("none"), result.batchList.map { it.id })
    }

    @Test
    fun withQuantityDelta_toZeroClearsBatches() {
        val result = item(2, listOf(batch("a", 2, "2027-01-10"))).withQuantityDelta(-5)

        assertEquals(0, result.quantity)
        assertNull(result.batches)
    }

    @Test
    fun withQuantityDelta_increaseLeavesBatchesAlone() {
        val start = item(2, listOf(batch("a", 2, "2027-01-10")))
        val result = start.withQuantityDelta(1)

        assertEquals(3, result.quantity)
        assertEquals(2, result.trackedQuantity)
        assertEquals(1, result.untrackedQuantity)
    }

    @Test
    fun reconciled_trimsBatchesWhenManualQuantityIsLowered() {
        // The item editor lets the user type a smaller total.
        val start = item(1, listOf(batch("late", 2, "2027-03-01"), batch("soon", 2, "2027-01-10")))

        val result = start.reconciled()

        assertEquals(1, result.trackedQuantity)
        assertEquals("late", result.batchList.single().id)
    }

    @Test
    fun reconciled_dropsEmptyBatchesAndIsStableWhenConsistent() {
        val withEmpty = item(2, listOf(batch("a", 2, "2027-01-10"), batch("zero", 0, "2027-02-01")))
        assertEquals(listOf("a"), withEmpty.reconciled().batchList.map { it.id })

        val consistent = item(2, listOf(batch("a", 2, "2027-01-10")))
        assertEquals(consistent, consistent.reconciled())
    }

    @Test
    fun totalQuantityEqualsUntrackedPlusTrackedAfterAnyOperation() {
        var current = item(4)
        current = current.withBatchAdded(2, "2027-01-10")
        current = current.withBatchAdded(1, "2027-02-01")
        current = current.withQuantityDelta(-2)
        current = current.withBatchRemoved(current.batchList.first().id)

        assertEquals(current.quantity, current.trackedQuantity + current.untrackedQuantity)
        assertTrue(current.trackedQuantity <= current.quantity)
    }

    @Test
    fun converter_roundTripsBatchesIncludingDateType() {
        val batches = listOf(
            Batch(id = "a", quantity = 2, expiryDate = "2027-01-10", dateType = DateType.PRINTED),
            Batch(id = "b", quantity = 1, expiryDate = "2027-02-01", dateType = DateType.ESTIMATED, startDate = "2026-12-20")
        )

        val json = BatchListConverter.batchesToString(batches)
        val back = BatchListConverter.stringToBatches(json)

        assertEquals(batches, back)
    }

    @Test
    fun converter_treatsNullEmptyAndBrokenJsonAsNoBatches() {
        assertNull(BatchListConverter.batchesToString(null))
        assertNull(BatchListConverter.batchesToString(emptyList()))
        assertNull(BatchListConverter.stringToBatches(null))
        assertNull(BatchListConverter.stringToBatches(""))
        assertNull(BatchListConverter.stringToBatches("not json"))
        assertNull(BatchListConverter.stringToBatches("[]"))
    }

    @Test
    fun oldB2Payload_withoutBatches_stillLoads() {
        // Shape written by app versions before batches existed: no "batches" key at all.
        val oldJson = """
            [{"id":"x1","name":"Milk","barcode":"123","quantity":3,"minQuantity":1,
              "location":"FRIDGE","imageUrl":null,"category":"dairy","stores":null,
              "onlineImageUrl":null,"lastUpdated":1700000000000}]
        """.trimIndent()

        val items: List<Item> = Gson().fromJson(oldJson, object : TypeToken<List<Item>>() {}.type)

        assertEquals(1, items.size)
        assertEquals(3, items.first().quantity)
        assertTrue(items.first().batchList.isEmpty())
        assertEquals(3, items.first().untrackedQuantity)
    }

    @Test
    fun newB2Payload_roundTripsBatches() {
        val original = item(3, listOf(Batch("a", 2, "2027-01-10", DateType.PRINTED, null)))

        val json = Gson().toJson(listOf(original))
        val back: List<Item> = Gson().fromJson(json, object : TypeToken<List<Item>>() {}.type)

        assertEquals(original.batchList, back.first().batchList)
    }

    @Test
    fun partialBatchPayload_getsDefaultsInsteadOfCrashing() {
        val json = """[{"id":"x1","name":"Milk","barcode":null,"quantity":2,"minQuantity":0,
            "location":"FRIDGE","imageUrl":null,"lastUpdated":1,
            "batches":[{"quantity":2,"expiryDate":"2027-01-10"}]}]"""

        val items: List<Item> = Gson().fromJson(json, object : TypeToken<List<Item>>() {}.type)
        val parsed = items.first().batchList.first()

        assertEquals(2, parsed.quantity)
        assertEquals("2027-01-10", parsed.expiryDate)
        // Batch has all-default parameters, so Kotlin generates a no-arg constructor and Gson fills the gaps.
        assertNotNull(parsed.id)
        assertEquals(DateType.PRINTED, parsed.dateType)
    }
}
