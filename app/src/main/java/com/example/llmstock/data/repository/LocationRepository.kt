package com.example.llmstock.data.repository

import com.example.llmstock.data.local.LocationDao
import com.example.llmstock.data.local.LocationEntity
import com.example.llmstock.data.local.SubLocationEntity
import com.example.llmstock.data.model.LocationImport
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationRepository @Inject constructor(
    private val dao: LocationDao
) {
    fun getLocations(): Flow<List<LocationEntity>> = dao.getLocations()

    fun getSubLocations(): Flow<List<SubLocationEntity>> = dao.getSubLocations()

    suspend fun addLocation(name: String): LocationEntity? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val existing = dao.getLocationsSync()
        if (existing.any { it.name.equals(trimmed, ignoreCase = true) }) return null
        val entity = LocationEntity(name = trimmed, sortOrder = existing.size)
        dao.insertLocation(entity)
        return entity
    }

    suspend fun renameLocation(id: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val rooms = dao.getLocationsSync()
        if (rooms.any { it.id != id && it.name.equals(trimmed, ignoreCase = true) }) return false
        val current = rooms.firstOrNull { it.id == id } ?: return false
        dao.updateLocation(current.copy(name = trimmed, updatedAt = System.currentTimeMillis()))
        return true
    }

    /** Deletes the room and its spots. Items that pointed at it are unassigned, never deleted. */
    suspend fun deleteLocation(id: String) {
        dao.clearLocationOnItems(id)
        dao.deleteSubLocationsOf(id)
        dao.deleteLocation(id)
    }

    suspend fun addSubLocation(locationId: String, name: String): SubLocationEntity? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val existing = dao.getSubLocationsSync().filter { it.locationId == locationId }
        if (existing.any { it.name.equals(trimmed, ignoreCase = true) }) return null
        val entity = SubLocationEntity(locationId = locationId, name = trimmed, sortOrder = existing.size)
        dao.insertSubLocation(entity)
        return entity
    }

    suspend fun renameSubLocation(id: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val spots = dao.getSubLocationsSync()
        val current = spots.firstOrNull { it.id == id } ?: return false
        if (spots.any { it.id != id && it.locationId == current.locationId && it.name.equals(trimmed, ignoreCase = true) }) return false
        dao.updateSubLocation(current.copy(name = trimmed, updatedAt = System.currentTimeMillis()))
        return true
    }

    /** Deletes the spot. Items pointing at it lose only the spot, keeping their room. */
    suspend fun deleteSubLocation(id: String) {
        dao.clearSubLocationOnItems(id)
        dao.deleteSubLocation(id)
    }

    /**
     * Imports rooms and spots from a text file (see [LocationImport.parse] for the format).
     * Rooms whose name already exists (case-insensitive) are skipped; their spots are merged in
     * the same way. Returns how many new rooms and spots were added.
     */
    suspend fun importFromText(text: String): ImportResult {
        val parsed = LocationImport.parse(text)
        if (parsed.isEmpty()) return ImportResult(0, 0)

        val existingLocations = dao.getLocationsSync()
        var addedLocations = 0
        var addedSubLocations = 0

        for (room in parsed) {
            val existingRoom = existingLocations.firstOrNull { it.name.equals(room.name, ignoreCase = true) }
            val locationId: String
            if (existingRoom != null) {
                locationId = existingRoom.id
            } else {
                val entity = LocationEntity(name = room.name, sortOrder = existingLocations.size + addedLocations)
                dao.insertLocation(entity)
                locationId = entity.id
                addedLocations++
            }
            val existingSpots = dao.getSubLocationsSync().filter { it.locationId == locationId }
            room.subLocations.forEach { spotName ->
                if (existingSpots.none { it.name.equals(spotName, ignoreCase = true) }) {
                    dao.insertSubLocation(
                        SubLocationEntity(
                            locationId = locationId,
                            name = spotName,
                            sortOrder = existingSpots.size + addedSubLocations
                        )
                    )
                    addedSubLocations++
                }
            }
        }
        return ImportResult(addedLocations, addedSubLocations)
    }

    data class ImportResult(val locationsAdded: Int, val subLocationsAdded: Int)
}
