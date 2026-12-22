package com.example.llmstock

import com.example.llmstock.data.model.Item
import com.example.llmstock.data.sync.SyncConflictResolver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncConflictResolverTest {

    private fun sampleItem(
        id: String,
        name: String = "Milk",
        quantity: Int = 2,
        lastUpdated: Long = 1000L,
        imageUrl: String? = null,
        subLocation: String? = null,
        warnDays: Int? = null
    ) = Item(
        id = id,
        name = name,
        barcode = "123456",
        quantity = quantity,
        minQuantity = 1,
        location = "room-fridge",
        subLocation = subLocation,
        imageUrl = imageUrl,
        lastUpdated = lastUpdated,
        warnDays = warnDays
    )

    @Test
    fun merge_prefersNewerRemoteItemAndSchedulesLocalSave() {
        val local = listOf(sampleItem(id = "1", quantity = 2, lastUpdated = 100L))
        val remote = listOf(sampleItem(id = "1", quantity = 5, lastUpdated = 200L))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals(1, result.mergedItems.size)
        assertEquals(5, result.mergedItems.first().quantity)
        assertEquals(1, result.itemsToSaveLocally.size)
        assertFalse(result.needsRemoteUpload)
    }

    @Test
    fun merge_prefersNewerLocalItemAndMarksRemoteUploadNeeded() {
        val local = listOf(sampleItem(id = "1", quantity = 4, lastUpdated = 300L))
        val remote = listOf(sampleItem(id = "1", quantity = 1, lastUpdated = 200L))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals(1, result.mergedItems.size)
        assertEquals(4, result.mergedItems.first().quantity)
        assertTrue(result.itemsToSaveLocally.isEmpty())
        assertTrue(result.needsRemoteUpload)
    }

    @Test
    fun merge_combinesDisjointLocalAndRemoteItems() {
        val local = listOf(sampleItem(id = "1", name = "Apples", lastUpdated = 100L))
        val remote = listOf(sampleItem(id = "2", name = "Bread", lastUpdated = 150L))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals(listOf("Apples", "Bread"), result.mergedItems.map { it.name })
        assertEquals(listOf("2"), result.itemsToSaveLocally.map { it.id })
        assertTrue(result.needsRemoteUpload)
    }

    @Test
    fun merge_preservesLocalImageWhenNewerRemoteHasBlankImage() {
        val local = listOf(sampleItem(id = "1", quantity = 2, lastUpdated = 100L, imageUrl = "/local/img.jpg"))
        val remote = listOf(sampleItem(id = "1", quantity = 3, lastUpdated = 200L, imageUrl = null))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals("/local/img.jpg", result.mergedItems.first().imageUrl)
        assertEquals(3, result.mergedItems.first().quantity)
    }

    @Test
    fun merge_keepsLocalSpotWhenAnOlderAppUploadedWithout() {
        // An older version does not know the column, so its payload has no spot. Winning on
        // timestamp must not wipe one the user set here.
        val local = listOf(sampleItem(id = "1", lastUpdated = 100L, subLocation = "fridge_shelf_1"))
        val remote = listOf(sampleItem(id = "1", quantity = 9, lastUpdated = 200L, subLocation = null))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals("fridge_shelf_1", result.mergedItems.first().subLocation)
        assertEquals(9, result.mergedItems.first().quantity)
    }

    @Test
    fun merge_clearsSpotWhenNewerRemoteSendsAnEmptyOne() {
        // "" means the user removed the spot; only an absent field (null) keeps the local one.
        val local = listOf(sampleItem(id = "1", lastUpdated = 100L, subLocation = "spot"))
        val remote = listOf(sampleItem(id = "1", lastUpdated = 200L, subLocation = ""))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals("", result.mergedItems.first().subLocation)
    }

    @Test
    fun merge_keepsLocalWarnDaysWhenAnOlderAppUploadedWithout() {
        val local = listOf(sampleItem(id = "1", lastUpdated = 100L, warnDays = 10))
        val remote = listOf(sampleItem(id = "1", lastUpdated = 200L, warnDays = null))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals(10, result.mergedItems.first().warnDays)
    }

    @Test
    fun merge_zeroWarnDaysIsAValueNotAnAbsence() {
        // 0 means "warn only on the day"; it must survive a merge instead of reading as unset.
        val local = listOf(sampleItem(id = "1", lastUpdated = 300L, warnDays = 0))
        val remote = listOf(sampleItem(id = "1", lastUpdated = 200L, warnDays = 7))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals(0, result.mergedItems.first().warnDays)
    }

    @Test
    fun merge_takesRemoteSpotWhenNewerRemoteHasOne() {
        val local = listOf(sampleItem(id = "1", lastUpdated = 100L, subLocation = "fridge_shelf_1"))
        val remote = listOf(sampleItem(id = "1", lastUpdated = 200L, subLocation = "fridge_drawer_left"))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals("fridge_drawer_left", result.mergedItems.first().subLocation)
    }

    @Test
    fun merge_equalTimestampsFillsInASpotLocalDoesNotHave() {
        val local = listOf(sampleItem(id = "1", lastUpdated = 500L, subLocation = null))
        val remote = listOf(sampleItem(id = "1", lastUpdated = 500L, subLocation = "pantry_floor"))

        val result = SyncConflictResolver.merge(local, remote)

        assertEquals("pantry_floor", result.mergedItems.first().subLocation)
        assertEquals(listOf("1"), result.itemsToSaveLocally.map { it.id })
    }
}
