package com.example.llmstock.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {
    @Query("SELECT * FROM locations ORDER BY sortOrder ASC, name ASC")
    fun getLocations(): Flow<List<LocationEntity>>

    @Query("SELECT * FROM locations ORDER BY sortOrder ASC, name ASC")
    suspend fun getLocationsSync(): List<LocationEntity>

    @Query("SELECT * FROM sub_locations ORDER BY sortOrder ASC, name ASC")
    fun getSubLocations(): Flow<List<SubLocationEntity>>

    @Query("SELECT * FROM sub_locations ORDER BY sortOrder ASC, name ASC")
    suspend fun getSubLocationsSync(): List<SubLocationEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLocation(location: LocationEntity)

    @Update
    suspend fun updateLocation(location: LocationEntity)

    @Query("DELETE FROM locations WHERE id = :id")
    suspend fun deleteLocation(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSubLocation(subLocation: SubLocationEntity)

    @Update
    suspend fun updateSubLocation(subLocation: SubLocationEntity)

    @Query("DELETE FROM sub_locations WHERE id = :id")
    suspend fun deleteSubLocation(id: String)

    /** Clears an item's spot when that spot is deleted, so no item points at a missing row. */
    @Query("UPDATE items SET subLocation = NULL, lastUpdated = :now WHERE subLocation = :subLocationId")
    suspend fun clearSubLocationOnItems(subLocationId: String, now: Long = System.currentTimeMillis())

    /** Unassigns items from a deleted room (and its spots). Items are kept, never deleted. */
    @Query("UPDATE items SET location = '', subLocation = NULL, lastUpdated = :now WHERE location = :locationId")
    suspend fun clearLocationOnItems(locationId: String, now: Long = System.currentTimeMillis())
}
