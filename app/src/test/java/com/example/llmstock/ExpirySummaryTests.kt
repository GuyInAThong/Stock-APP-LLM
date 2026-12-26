package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.expirySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpirySummaryTests {

    private val today = "2027-01-10"

    private fun item(name: String, expiry: String?, quantity: Int = 1, warnDays: Int? = null, deleted: Boolean = false) =
        Item(
            name = name,
            barcode = null,
            quantity = quantity,
            minQuantity = 0,
            location = "",
            imageUrl = null,
            batches = expiry?.let { listOf(Batch(quantity = quantity, expiryDate = it)) },
            warnDays = warnDays,
            deleted = deleted
        )

    @Test
    fun splitsExpiredFromSoon() {
        val summary = expirySummary(
            listOf(item("Milk", "2027-01-09"), item("Eggs", "2027-01-10"), item("Ham", "2027-01-13")),
            today,
            3
        )

        assertEquals(listOf("Milk"), summary.expired)
        assertEquals(listOf("Eggs", "Ham"), summary.soon)
    }

    @Test
    fun ignoresFarUndatedEmptyAndDeletedItems() {
        val summary = expirySummary(
            listOf(
                item("Far", "2027-02-01"),
                item("Undated", null),
                item("Gone", "2027-01-01", quantity = 0),
                item("Deleted", "2027-01-01", deleted = true)
            ),
            today,
            3
        )

        assertTrue(summary.isEmpty)
    }

    @Test
    fun itemWarningWindow_overridesTheShared() {
        val summary = expirySummary(listOf(item("Cream", "2027-01-20", warnDays = 14)), today, 3)

        assertEquals(listOf("Cream"), summary.soon)
    }
}
