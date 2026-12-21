package com.example.llmstock

import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.LocationImport
import com.example.llmstock.data.model.LocationImport.ParsedLocation
import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocationImportTests {

    @Test
    fun parse_readsRoomsWithIndentedSpots_andSkipsCommentsAndBlanks() {
        val text = "# my home\r\n\r\nFridge\r\n  Top shelf\r\n\tDrawer\r\nGarage\r\n"

        assertEquals(
            listOf(ParsedLocation("Fridge", listOf("Top shelf", "Drawer")), ParsedLocation("Garage", emptyList())),
            LocationImport.parse(text)
        )
    }

    @Test
    fun parse_mergesDuplicateRoomsAndSpotsIgnoringCase() {
        val text = "Pantry\n  Floor\npantry\n  floor\n  Top shelf"

        assertEquals(listOf(ParsedLocation("Pantry", listOf("Floor", "Top shelf"))), LocationImport.parse(text))
    }

    @Test
    fun parse_ignoresAByteOrderMark() {
        assertEquals(
            listOf(ParsedLocation("Fridge", emptyList())),
            LocationImport.parse("\uFEFF# comment\nFridge")
        )
    }

    @Test
    fun parse_returnsNothingForAFileWithOnlyComments() {
        assertTrue(LocationImport.parse("# nothing here\n\n").isEmpty())
    }

    @Test
    fun toEntities_linksSpotsToTheirRoomAndKeepsFileOrder() {
        val (rooms, spots) = LocationImport.toEntities(LocationImport.parse("Fridge\n  Top\n  Bottom\nOffice\n  Box"))

        assertEquals(listOf(0, 1), rooms.map { it.sortOrder })
        assertEquals(listOf(rooms[0].id, rooms[0].id, rooms[1].id), spots.map { it.locationId })
        assertEquals(listOf(0, 1, 0), spots.map { it.sortOrder })
    }

    @Test
    fun subLocationId_survivesTheB2JsonRoundTrip() {
        val original = Item(
            id = "1", name = "Peas", barcode = null, quantity = 1, minQuantity = 0,
            location = "room-id", subLocation = "spot-id", imageUrl = null
        )

        val restored = Gson().fromJson(Gson().toJson(listOf(original)), Array<Item>::class.java).single()

        assertEquals("room-id", restored.location)
        assertEquals("spot-id", restored.subLocation)
    }

    @Test
    fun payloadWrittenByAnOlderAppHasNoSubLocation() {
        val json = """[{"id":"1","name":"Milk","quantity":2,"minQuantity":0,"location":"FRIDGE"}]"""

        assertNull(Gson().fromJson(json, Array<Item>::class.java).single().subLocation)
    }
}
