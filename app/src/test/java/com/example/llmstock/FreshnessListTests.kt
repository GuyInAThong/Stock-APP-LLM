package com.example.llmstock

import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.DateType
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.effectiveWarnDays
import com.example.llmstock.ui.viewmodel.ExpiryFilter
import com.example.llmstock.ui.viewmodel.groupItemsForFreshness
import com.example.llmstock.ui.viewmodel.isExpired
import com.example.llmstock.ui.viewmodel.toggledExpiryFilter
import com.example.llmstock.ui.viewmodel.needsAttention
import com.example.llmstock.ui.viewmodel.parseFreshDaysInput
import com.example.llmstock.ui.viewmodel.sortedBySoonestExpiry
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshnessListTests {

    private val today = "2026-12-17"

    private fun item(
        name: String = "Item",
        category: String? = null,
        freshDays: Int? = null,
        batches: List<Batch>? = null,
        warnDays: Int? = null
    ) = Item(
        id = name, name = name, barcode = null, quantity = batches?.sumOf { it.quantity } ?: 1, minQuantity = 0,
        location = "FRIDGE", imageUrl = null, category = category, freshDays = freshDays, batches = batches,
        warnDays = warnDays
    )

    private fun printed(date: String) = Batch(id = "p$date", quantity = 1, expiryDate = date)

    @Test
    fun needsAttention_coversExpiredTodaySoonOnly() {
        assertTrue(item(batches = listOf(printed("2026-12-01"))).needsAttention(today, 3))
        assertTrue(item(batches = listOf(printed(today))).needsAttention(today, 3))
        assertTrue(item(batches = listOf(printed("2026-12-20"))).needsAttention(today, 3))
        assertFalse(item(batches = listOf(printed("2026-12-21"))).needsAttention(today, 3))
        assertFalse(item().needsAttention(today, 3))
    }

    @Test
    fun isExpired_isNarrowerThanNeedsAttention() {
        // "Expires today" is still usable, so the expired-only filter must leave it out.
        assertTrue(item(batches = listOf(printed("2026-12-16"))).isExpired(today))
        assertFalse(item(batches = listOf(printed(today))).isExpired(today))
        assertFalse(item(batches = listOf(printed("2026-12-20"))).isExpired(today))
        assertFalse(item().isExpired(today))
    }

    @Test
    fun expiryFilter_isMutuallyExclusiveAndTogglesOff() {
        // The two chips cannot both be on, and tapping the active one clears it.
        assertEquals(ExpiryFilter.USE_SOON, toggledExpiryFilter(ExpiryFilter.NONE, ExpiryFilter.USE_SOON))
        assertEquals(ExpiryFilter.NONE, toggledExpiryFilter(ExpiryFilter.USE_SOON, ExpiryFilter.USE_SOON))
        assertEquals(ExpiryFilter.EXPIRED, toggledExpiryFilter(ExpiryFilter.USE_SOON, ExpiryFilter.EXPIRED))
        assertEquals(ExpiryFilter.USE_SOON, toggledExpiryFilter(ExpiryFilter.EXPIRED, ExpiryFilter.USE_SOON))
        assertEquals(ExpiryFilter.NONE, toggledExpiryFilter(ExpiryFilter.EXPIRED, ExpiryFilter.EXPIRED))
    }

    @Test
    fun perItemWarnDays_overridesTheGlobalWindow() {
        val soon = printed("2026-12-25") // 8 days away
        // The global window is 3 days, so this item would normally stay quiet.
        assertFalse(item(batches = listOf(soon)).needsAttention(today, 3))
        // Its own 10-day window brings it forward.
        assertTrue(item(batches = listOf(soon), warnDays = 10).needsAttention(today, 3))
        // And a 0-day window silences an item the global setting would have flagged.
        val nearby = printed("2026-12-19")
        assertTrue(item(batches = listOf(nearby)).needsAttention(today, 3))
        assertFalse(item(batches = listOf(nearby), warnDays = 0).needsAttention(today, 3))
    }

    @Test
    fun perItemWarnDays_outOfRangeFallsBackToTheGlobalWindow() {
        val nearby = listOf(printed("2026-12-19"))
        assertEquals(3, item(batches = nearby).effectiveWarnDays(3))
        assertEquals(10, item(batches = nearby, warnDays = 10).effectiveWarnDays(3))
        // Junk must not silence a warning.
        assertEquals(3, item(batches = nearby, warnDays = -5).effectiveWarnDays(3))
        assertEquals(3, item(batches = nearby, warnDays = 9999).effectiveWarnDays(3))
    }

    @Test
    fun perItemWarnDays_neverHidesExpiredStock() {
        // Even with warnings off, something already past its date must still show as expired.
        val stale = item(batches = listOf(printed("2026-12-01")), warnDays = 0)
        assertTrue(stale.needsAttention(today, 3))
        assertTrue(stale.isExpired(today))
    }

    @Test
    fun isExpired_ignoresTheLeadTime() {
        // A long warning window must not start calling future stock expired.
        val soon = item(batches = listOf(printed("2026-12-20")))
        assertTrue(soon.needsAttention(today, 30))
        assertFalse(soon.isExpired(today))
    }

    @Test
    fun sort_datedFirstByDate_thenUndatedKeepingNameOrder() {
        val a = item("A")
        val b = item("B", batches = listOf(printed("2027-01-05")))
        val c = item("C", batches = listOf(printed("2026-12-18")))
        val d = item("D")

        assertEquals(listOf("C", "B", "A", "D"), listOf(a, b, c, d).sortedBySoonestExpiry().map { it.name })
    }

    @Test
    fun grouping_followsCategoryOrder_dropsEmptyGroups_sortsNames() {
        val items = listOf(
            item("zucchini", category = "fresh_food"),
            item("Apple", category = "fresh_food"),
            item("rice", category = "pantry"),
            item("mystery", category = null)
        )

        val groups = groupItemsForFreshness(items)

        assertEquals(listOf("pantry", "fresh_food", "other"), groups.map { it.category.key })
        assertEquals(listOf("Apple", "zucchini"), groups[1].items.map { it.name })
    }

    @Test
    fun parseDays_blankOrZeroClears_otherwiseClamped() {
        assertNull(parseFreshDaysInput(""))
        assertNull(parseFreshDaysInput("0"))
        assertNull(parseFreshDaysInput("abc"))
        assertEquals(14, parseFreshDaysInput("14"))
        assertEquals(14, parseFreshDaysInput("1a4"))
        assertEquals(FreshnessDefaults.MAX_DAYS, parseFreshDaysInput("9999"))
    }

    @Test
    fun syncPayload_roundTripsFreshDaysAndEstimatedBatches() {
        val estimated = Batch(
            id = "e", quantity = 1, expiryDate = "2026-12-23", dateType = DateType.ESTIMATED, startDate = today
        )
        val original = item("Milk", freshDays = 6, batches = listOf(estimated))

        val restored = Gson().fromJson(Gson().toJson(listOf(original)), Array<Item>::class.java).single()

        assertEquals(6, restored.freshDays)
        assertEquals(DateType.ESTIMATED, restored.batchList.single().dateType)
        assertEquals(today, restored.batchList.single().startDate)
    }

    @Test
    fun oldPayloadWithoutFreshDays_loadsAsNull() {
        val json = """[{"id":"1","name":"Milk","quantity":2,"minQuantity":0,"location":"FRIDGE"}]"""

        val restored = Gson().fromJson(json, Array<Item>::class.java).single()

        assertNull(restored.freshDays)
        assertEquals(2, restored.quantity)
    }
}
