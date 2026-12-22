package com.example.llmstock

import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.sync.LocationMerger
import com.example.llmstock.data.sync.LocationsPayload
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationMergerTests {

    private fun room(id: String, name: String = "Fridge", at: Long = 1, deleted: Boolean = false) =
        LocationEntity(id = id, name = name, updatedAt = at, deleted = deleted)

    private fun spot(id: String, roomId: String, name: String = "Top", at: Long = 1) =
        SubLocationEntity(id = id, locationId = roomId, name = name, updatedAt = at)

    private fun item(location: String, subLocation: String?) = Item(
        id = "i", name = "Milk", barcode = null, quantity = 1, minQuantity = 0,
        location = location, subLocation = subLocation, imageUrl = null, lastUpdated = 5
    )

    private fun payload(vararg rooms: LocationEntity, spots: List<SubLocationEntity> = emptyList()) =
        LocationsPayload(rooms.toList(), spots)

    @Test
    fun merge_keepsRoomsFromBothSides() {
        val merged = LocationMerger.merge(payload(room("a", "Fridge")), payload(room("b", "Garage")))

        assertEquals(listOf("a", "b"), merged.locations.map { it.id })
    }

    @Test
    fun merge_newerRenameWins() {
        val merged = LocationMerger.merge(payload(room("a", "Old", at = 1)), payload(room("a", "New", at = 2)))

        assertEquals("New", merged.locations.single().name)
    }

    @Test
    fun merge_deletionIsNotUndoneByAnOlderCopy_andTakesItsSpotsAlong() {
        val local = payload(room("a", at = 2, deleted = true))
        val remote = payload(room("a", at = 1), spots = listOf(spot("s", "a")))

        val merged = LocationMerger.merge(local, remote)

        assertTrue(merged.locations.single().deleted)
        assertTrue(merged.subLocations.single().deleted)
        val repaired = LocationMerger.repairItems(listOf(item("a", "s")), merged).single()
        assertEquals("", repaired.location)
        assertNull(repaired.subLocation)
    }

    @Test
    fun merge_foldsSameNamedRoomsAndSpots_andItemsFollow() {
        val local = payload(room("b", "fridge"), spots = listOf(spot("t", "b", "top")))
        val remote = payload(room("a", "Fridge"), spots = listOf(spot("s", "a", "Top")))

        val merged = LocationMerger.merge(local, remote)

        assertEquals(listOf("a"), merged.locations.filter { !it.deleted }.map { it.id })
        assertEquals(listOf("s"), merged.subLocations.filter { !it.deleted }.map { it.id })
        val repaired = LocationMerger.repairItems(listOf(item("b", "t")), merged).single()
        assertEquals("a", repaired.location)
        assertEquals("s", repaired.subLocation)
        assertEquals(5L, repaired.lastUpdated)
    }

    @Test
    fun merge_isStableWhenRepeated_andSurvivesJson() {
        val merged = LocationMerger.merge(payload(room("b")), payload(room("a")))
        val restored = Gson().fromJson(Gson().toJson(merged), LocationsPayload::class.java)

        assertEquals(merged, LocationMerger.merge(merged, restored))
    }

    @Test
    fun repairItems_leavesUnknownIdsAlone() {
        val legacy = item("FRIDGE", "fridge_shelf_1")

        assertEquals(legacy, LocationMerger.repairItems(listOf(legacy), LocationsPayload()).single())
    }
}
