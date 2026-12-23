package com.example.llmstock.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {
    @Query("SELECT * FROM locations WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    fun getLocations(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM locations WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    suspend fun getLocationsSync(): List<LocationEntity>

    @Query("SELECT * FROM sub_locations WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    fun getSubLocations(): Flow<List<SubLocationEntity>>

    @Query("SELECT * FROM sub_locations WHERE deleted = 0 ORDER BY sortOrder ASC, name ASC")
    suspend fun getSubLocationsSync(): List<SubLocationEntity>

    // Upsert, not REPLACE: replacing a room row would cascade-delete its spots.
    @Upsert
    suspend fun insertLocation(location: LocationEntity)

    @Update
    suspend fun updateLocation(location: LocationEntity)

    @Query("UPDATE locations SET deleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun deleteLocation(id: String, now: Long = System.currentTimeMillis())

    @Query("UPDATE sub_locations SET deleted = 1, updatedAt = :now WHERE locationId = :locationId AND deleted = 0")
    suspend fun deleteSubLocationsOf(locationId: String, now: Long = System.currentTimeMillis())

    /** Every row including deleted ones, for sync. */
    @Query("SELECT * FROM locations")
    suspend fun getAllLocationRows(): List<LocationEntity>

    @Query("SELECT * FROM sub_locations")
    suspend fun getAllSubLocationRows(): List<SubLocationEntity>

    @Upsert
    suspend fun insertSubLocation(subLocation: SubLocationEntity)

    @Update
    suspend fun updateSubLocation(subLocation: SubLocationEntity)

    @Query("UPDATE sub_locations SET deleted = 1, updatedAt = :now WHERE id = :id")
    suspend fun deleteSubLocation(id: String, now: Long = System.currentTimeMillis())

    /** Clears an item's spot when that spot is deleted, so no item points at a missing row. */
    @Query("UPDATE items SET subLocation = NULL, lastUpdated = :now WHERE subLocation = :subLocationId AND deleted = 0")
    suspend fun clearSubLocationOnItems(subLocationId: String, now: Long = System.currentTimeMillis())

    /** Unassigns items from a deleted room (and its spots). Items are kept, never deleted. */
    @Query("UPDATE items SET location = '', subLocation = NULL, lastUpdated = :now WHERE location = :locationId AND deleted = 0")
    suspend fun clearLocationOnItems(locationId: String, now: Long = System.currentTimeMillis())
}
