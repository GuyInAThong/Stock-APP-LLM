package com.example.llmstock.data.sync

import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.model.Item

/** Contents of the rooms file in the bucket. Deleted rows are included so deletions reach other devices. */
data class LocationsPayload(
    val locations: List<LocationEntity> = emptyList(),
    val subLocations: List<SubLocationEntity> = emptyList()
)

/** Pure merge rules for rooms and spots: last write wins per row, then equal names are folded together. */
object LocationMerger {

    fun merge(local: LocationsPayload, remote: LocationsPayload): LocationsPayload {
        var rooms = (local.locations + remote.locations).groupBy { it.id }.values.map { versions ->
            versions.maxWith(compareBy<LocationEntity>({ it.updatedAt }, { it.deleted }, { it.name }))
        }
        var spots = (local.subLocations + remote.subLocations).groupBy { it.id }.values.map { versions ->
            versions.maxWith(compareBy<SubLocationEntity>({ it.updatedAt }, { it.deleted }, { it.name }))
        }

        // The same room created on two devices has two ids. The smallest one survives on every device.
        val keptRooms = rooms.filter { !it.deleted }.groupBy { it.name.trim().lowercase() }
            .values.flatMap { same -> same.minOf { it.id }.let { kept -> same.map { it.id to kept } } }.toMap()
        rooms = rooms.map { room ->
            val kept = keptRooms[room.id]
            if (kept == null || kept == room.id) room
            else room.copy(deleted = true, replacedBy = kept, updatedAt = room.updatedAt + 1)
        }

        // Spots follow a folded room; spots added to a room that was deleted elsewhere are deleted too.
        val roomsById = rooms.associateBy { it.id }
        spots = spots.map { spot ->
            if (spot.deleted) return@map spot
            var room = roomsById[spot.locationId]
            while (room?.replacedBy != null) room = roomsById[room.replacedBy]
            when {
                room == null -> spot.copy(deleted = true)
                room.deleted -> spot.copy(deleted = true, updatedAt = room.updatedAt)
                else -> spot.copy(locationId = room.id)
            }
        }
        val keptSpots = spots.filter { !it.deleted }.groupBy { it.locationId to it.name.trim().lowercase() }
            .values.flatMap { same -> same.minOf { it.id }.let { kept -> same.map { it.id to kept } } }.toMap()
        spots = spots.map { spot ->
            val kept = keptSpots[spot.id]
            if (kept == null || kept == spot.id) spot
            else spot.copy(deleted = true, replacedBy = kept, updatedAt = spot.updatedAt + 1)
        }

        // A spot without its room cannot be stored (foreign key).
        return LocationsPayload(rooms.sortedBy { it.id }, spots.filter { it.locationId in roomsById }.sortedBy { it.id })
    }

    /**
     * Re-points items away from folded or deleted rooms and spots. Ids that are not in [payload] at all are left
     * alone. `lastUpdated` is not bumped: every device derives the same result from the same rooms file.
     */
    fun repairItems(items: List<Item>, payload: LocationsPayload): List<Item> {
        val rooms = payload.locations.associateBy { it.id }
        val spots = payload.subLocations.associateBy { it.id }
        return items.map { item ->
            var room = rooms[item.location]
            while (room?.replacedBy != null) room = rooms[room.replacedBy]
            var spot = item.subLocation?.let { spots[it] }
            while (spot?.replacedBy != null) spot = spots[spot.replacedBy]

            when {
                room?.deleted == true -> item.copy(location = "", subLocation = null)
                else -> item.copy(
                    location = room?.id ?: item.location,
                    subLocation = if (spot == null) item.subLocation else spot.id.takeUnless { spot.deleted }
                )
            }
        }
    }
}
