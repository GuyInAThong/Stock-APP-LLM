package com.example.llmstock

import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.model.Batch
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.sync.CloudFormat
import com.example.llmstock.data.sync.EngineResult
import com.example.llmstock.data.sync.LocationsPayload
import com.example.llmstock.data.sync.SyncLock
import com.google.gson.Gson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncEngineTests {
    private val cloud = FakeCloud()
    private val a = FakeDevice(cloud, "a")
    private val b = FakeDevice(cloud, "b")

    private fun room(id: String) = LocationEntity(id = id, name = id, updatedAt = 1L)

    private fun milk(quantity: Int = 5, location: String = "fridge", batches: List<Batch>? = null) = Item(
        id = "milk", name = "Milk", barcode = null, quantity = quantity, minQuantity = 0,
        location = location, imageUrl = null, lastUpdated = 10L, batches = batches
    )

    /** Both devices hold the same synced milk. */
    private fun shared(item: Item = milk()) = runBlocking {
        a.roomData = LocationsPayload(listOf(room("fridge"), room("pantry")))
        a.put(item)
        a.sync()
        b.sync()
    }

    private fun uploaded(result: EngineResult) = (result as EngineResult.Done).uploaded

    @Test
    fun writesOneDatabasePerRoomAndAChangelog() = runBlocking {
        shared()

        val names = cloud.list("").map { it.name }.sorted()
        assertEquals(listOf("changelog.json", "locations/fridge.json", "locations/pantry.json"), names)
        assertTrue(cloud.text(CloudFormat.locationFile("fridge")).contains("Milk"))
        assertEquals(5, b.rows.getValue("milk").quantity)
    }

    @Test
    fun unchangedDataUploadsNothing() = runBlocking {
        shared()
        val versions = cloud.versions("").size

        assertEquals(0, uploaded(a.sync()))
        assertEquals(0, uploaded(b.sync()))
        assertEquals(versions, cloud.versions("").size)
    }

    @Test
    fun stockChangesFromBothDevicesAreAdded() = runBlocking {
        shared()
        a.edit("milk") { it.copy(quantity = 4, lastUpdated = 20L) }
        b.edit("milk") { it.copy(quantity = 4, lastUpdated = 30L) }

        a.sync()
        b.sync()
        a.sync()

        assertEquals(3, a.rows.getValue("milk").quantity)
        assertEquals(3, b.rows.getValue("milk").quantity)
    }

    @Test
    fun removalsFromTheSameBatchAreAdded() = runBlocking {
        shared(milk(batches = listOf(Batch("x", quantity = 5, expiryDate = "2027-01-01"))))
        a.edit("milk") { it.withBatchRemoved("x", 1) }
        b.edit("milk") { it.withBatchRemoved("x", 2) }

        a.sync()
        b.sync()

        assertEquals(2, b.rows.getValue("milk").quantity)
        assertEquals(listOf(2), b.rows.getValue("milk").batchList.map { it.quantity })
    }

    @Test
    fun movedItemEditedElsewhereStaysSingle() = runBlocking {
        shared()
        a.edit("milk") { it.copy(location = "pantry", lastUpdated = 30L) }
        b.edit("milk") { it.copy(quantity = 4, lastUpdated = 20L) }

        a.sync()
        b.sync()

        assertFalse(cloud.text(CloudFormat.locationFile("fridge")).contains("Milk"))
        assertTrue(cloud.text(CloudFormat.locationFile("pantry")).contains("Milk"))
        assertEquals("pantry", b.rows.getValue("milk").location)
        assertEquals(4, b.rows.getValue("milk").quantity)
    }

    @Test
    fun deletionReachesTheOtherDevice() = runBlocking {
        shared()
        a.edit("milk") { it.copy(deleted = true, lastUpdated = 20L) }

        a.sync()
        b.sync()
        a.sync()

        assertTrue(b.rows.getValue("milk").deleted)
        assertTrue(a.rows.getValue("milk").deleted)
    }

    @Test
    fun lostReplyDoesNotCountAChangeTwice() = runBlocking {
        shared()
        a.edit("milk") { it.copy(quantity = 4, lastUpdated = 20L) }
        cloud.failAfter = CloudFormat.CHANGELOG
        assertNotNull(runCatching { a.sync() }.exceptionOrNull())
        cloud.failAfter = null

        b.sync()
        b.edit("milk") { it.copy(quantity = 3, lastUpdated = 30L) }
        b.sync()
        a.sync()

        assertEquals(3, a.rows.getValue("milk").quantity)
    }

    @Test
    fun interruptedUploadIsRetriedWithoutLosingTheChange() = runBlocking {
        shared()
        a.edit("milk") { it.copy(quantity = 4, lastUpdated = 20L) }
        cloud.failBefore = CloudFormat.CHANGELOG
        assertNotNull(runCatching { a.sync() }.exceptionOrNull())
        cloud.failBefore = null
        assertTrue(cloud.versions(CloudFormat.LOCK).isEmpty())

        b.sync()
        assertEquals(5, b.rows.getValue("milk").quantity)
        a.sync()
        b.sync()

        assertEquals(4, a.rows.getValue("milk").quantity)
        assertEquals(4, b.rows.getValue("milk").quantity)
    }

    @Test
    fun cleanedUpCommittedVersionDoesNotBlockSync() = runBlocking {
        shared()
        val committed = cloud.list(CloudFormat.locationFile("fridge")).single()
        a.edit("milk") { it.copy(quantity = 4, lastUpdated = 20L) }
        cloud.failBefore = CloudFormat.CHANGELOG
        assertNotNull(runCatching { a.sync() }.exceptionOrNull())
        cloud.failBefore = null
        cloud.delete(committed)

        val fresh = FakeDevice(cloud, "c")
        assertTrue(fresh.sync() is EngineResult.Done)
        assertEquals(4, fresh.rows.getValue("milk").quantity)
    }

    @Test
    fun anotherDevicesLockBlocksUntilItIsStale() = runBlocking {
        cloud.upload(CloudFormat.LOCK, "other".toByteArray(), "text/plain")

        assertEquals(EngineResult.Busy, a.sync())
        assertEquals(1, cloud.versions(CloudFormat.LOCK).size)

        cloud.time += SyncLock.STALE_MILLIS + 1
        assertTrue(a.sync() is EngineResult.Done)
        assertTrue(cloud.versions(CloudFormat.LOCK).isEmpty())
    }

    @Test
    fun newerCloudFormatIsNeverOverwritten() = runBlocking {
        cloud.upload(CloudFormat.CHANGELOG, """{"schemaVersion":99}""".toByteArray())
        a.put(milk())

        assertEquals(EngineResult.UpdateRequired, a.sync())
        assertEquals(listOf(CloudFormat.CHANGELOG), cloud.versions("").map { it.name })
    }

    @Test
    fun oldSingleFilesAreMigratedAndKept() = runBlocking {
        val old = milk(location = "FRIDGE").copy(imageUrl = "b2://images/milk.jpg")
        cloud.upload(CloudFormat.LEGACY_ITEMS, Gson().toJson(listOf(old)).toByteArray())

        a.sync()

        assertEquals("images/milk.jpg", a.rows.getValue("milk").imageKey)
        assertNull(a.rows.getValue("milk").imageUrl)
        assertTrue(cloud.text(CloudFormat.UNASSIGNED).contains("FRIDGE"))
        assertEquals(1, cloud.list(CloudFormat.LEGACY_ITEMS).size)
    }

    @Test
    fun unusedPictureIsDeletedAfterThirtyDays() = runBlocking {
        cloud.upload("images/old.jpg", byteArrayOf(1), "image/jpeg")
        a.sync()
        assertEquals(1, cloud.list(CloudFormat.IMAGES_PREFIX).size)

        cloud.time += 31L * 24 * 60 * 60 * 1000
        a.sync()

        assertTrue(cloud.list(CloudFormat.IMAGES_PREFIX).isEmpty())
    }
}
