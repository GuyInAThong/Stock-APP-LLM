package com.example.llmstock

import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.Location
import com.example.llmstock.data.model.SubLocation
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubLocationTests {

    @Test
    fun eachRoomHasTheSpotsTheUserDescribed() {
        // Pantry: 6 shelves on one wall plus the floor.
        assertEquals(7, SubLocation.forLocation(Location.PANTRY).size)
        // Fridge: 3 shelves plus 2 drawers.
        assertEquals(5, SubLocation.forLocation(Location.FRIDGE).size)
        // Freezer: 3 drawers on the left and 3 on the right.
        assertEquals(6, SubLocation.forLocation(Location.FREEZER).size)
        // Office: 2 boxes.
        assertEquals(2, SubLocation.forLocation(Location.OFFICE).size)
    }

    @Test
    fun forLocation_onlyReturnsSpotsOfThatRoom() {
        Location.entries.forEach { location ->
            assertTrue(SubLocation.forLocation(location).all { it.location == location })
        }
    }

    @Test
    fun keysAreUniqueSoStoredValuesNeverCollide() {
        val keys = SubLocation.entries.map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun fromKey_readsStoredKeysAndEnumNames_andIgnoresJunk() {
        assertEquals(SubLocation.PANTRY_FLOOR, SubLocation.fromKey("pantry_floor"))
        assertEquals(SubLocation.PANTRY_FLOOR, SubLocation.fromKey("PANTRY_FLOOR"))
        assertEquals(SubLocation.FRIDGE_DRAWER_LEFT, SubLocation.fromKey(" fridge_drawer_left "))
        assertNull(SubLocation.fromKey(null))
        assertNull(SubLocation.fromKey(""))
        assertNull(SubLocation.fromKey("garage_shelf_9"))
    }

    @Test
    fun validFor_dropsSpotsThatBelongToAnotherRoom() {
        assertEquals(
            SubLocation.FRIDGE_SHELF_1,
            SubLocation.validFor(Location.FRIDGE, SubLocation.FRIDGE_SHELF_1)
        )
        // Moving an item from the pantry to the fridge must not keep a pantry shelf.
        assertNull(SubLocation.validFor(Location.FRIDGE, SubLocation.PANTRY_SHELF_1))
        assertNull(SubLocation.validFor(Location.FRIDGE, null))
    }

    @Test
    fun everyRoundTripThroughTheStoredKeyReturnsTheSameSpot() {
        SubLocation.entries.forEach { spot ->
            assertEquals(spot, SubLocation.fromKey(spot.key))
        }
    }

    @Test
    fun subLocation_survivesTheB2JsonRoundTrip() {
        val original = Item(
            id = "1", name = "Peas", barcode = null, quantity = 1, minQuantity = 0,
            location = Location.FREEZER.name, subLocation = SubLocation.FREEZER_LEFT_2.key, imageUrl = null
        )

        val restored = Gson().fromJson(Gson().toJson(listOf(original)), Array<Item>::class.java).single()

        assertEquals(SubLocation.FREEZER_LEFT_2.key, restored.subLocation)
        assertEquals(SubLocation.FREEZER_LEFT_2, SubLocation.fromKey(restored.subLocation))
    }

    @Test
    fun payloadWrittenByAnOlderAppHasNoSubLocation() {
        val json = """[{"id":"1","name":"Milk","quantity":2,"minQuantity":0,"location":"FRIDGE"}]"""

        val restored = Gson().fromJson(json, Array<Item>::class.java).single()

        assertNull(restored.subLocation)
        assertNull(SubLocation.fromKey(restored.subLocation))
    }
}
