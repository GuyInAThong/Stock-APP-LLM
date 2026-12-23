package com.example.llmstock.data.model

import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import java.util.UUID

/**
 * Built-in virtual location for items that do not have a valid main room set (empty location,
 * deleted room, or legacy pre-v8 string such as "FRIDGE"). Never stored in the `locations` table
 * or synced as a room; in B2 these items live in `locations/unassigned.json`.
 */
object DefaultLocations {
    const val UNDETERMINED_ID = "UNDETERMINED"

    fun isUndetermined(itemLocation: String, activeLocationIds: Set<String>): Boolean =
        itemLocation.isBlank() || itemLocation !in activeLocationIds
}

/**
 * Locations and sub-locations are now user data, stored in the `locations` / `sub_locations` tables
 * (see [LocationEntity], [SubLocationEntity]). There is no hard-coded list: a fresh install starts
 * empty, and the user adds rooms in Settings or imports them from a text file.
 *
 * This object only holds the plain-text import parser so it can be unit-tested without Room.
 */
object LocationImport {

    /** One parsed room plus the spots indented under it. */
    data class ParsedLocation(val name: String, val subLocations: List<String>)

    /**
     * Parses a locations text file. Rules:
     *  - A non-indented, non-blank line starts a new room.
     *  - A line indented with spaces or a tab is a sub-location of the room above it.
     *  - Blank lines and lines starting with `#` are ignored.
     *  - Duplicate room names (case-insensitive) merge their sub-locations; duplicate spots are dropped.
     *
     * Example:
     * ```
     * Fridge
     *   Top shelf
     *   Bottom shelf
     * Pantry
     *   Shelf 1
     * ```
     */
    fun parse(text: String): List<ParsedLocation> {
        val rooms = LinkedHashMap<String, MutableList<String>>()  // lowercase name -> spots
        val displayNames = LinkedHashMap<String, String>()        // lowercase name -> original case
        var currentKey: String? = null

        // Some Windows editors save a byte order mark, which would otherwise hide a leading `#`.
        text.removePrefix("\uFEFF").lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            val content = line.trim()
            if (content.isEmpty() || content.startsWith("#")) return@forEach

            val isIndented = rawLine.firstOrNull()?.let { it == ' ' || it == '\t' } == true
            if (isIndented && currentKey != null) {
                val spots = rooms.getValue(currentKey!!)
                if (spots.none { it.equals(content, ignoreCase = true) }) spots.add(content)
            } else {
                val key = content.lowercase()
                if (!rooms.containsKey(key)) {
                    rooms[key] = mutableListOf()
                    displayNames[key] = content
                }
                currentKey = key
            }
        }
        return rooms.map { (key, spots) -> ParsedLocation(displayNames.getValue(key), spots) }
    }

    /**
     * Turns parsed rooms into entities with stable ids and sequential sort order.
     * Returns the locations and their sub-locations ready to insert.
     */
    fun toEntities(parsed: List<ParsedLocation>): Pair<List<LocationEntity>, List<SubLocationEntity>> {
        val locations = mutableListOf<LocationEntity>()
        val subs = mutableListOf<SubLocationEntity>()
        parsed.forEachIndexed { locIndex, room ->
            val locId = UUID.randomUUID().toString()
            locations += LocationEntity(id = locId, name = room.name, sortOrder = locIndex)
            room.subLocations.forEachIndexed { subIndex, spot ->
                subs += SubLocationEntity(
                    id = UUID.randomUUID().toString(),
                    locationId = locId,
                    name = spot,
                    sortOrder = subIndex
                )
            }
        }
        return locations to subs
    }
}

