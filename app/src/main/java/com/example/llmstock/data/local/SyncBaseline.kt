package com.example.llmstock.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/**
 * [json] is the item as this device last saw it in the cloud; quantity changes are measured against it.
 * [pendingJson] replaces it once an upload whose outcome is unknown turns out to have been committed.
 */
@Entity(tableName = "sync_baseline")
data class SyncBaseline(
    @PrimaryKey val itemId: String,
    val json: String?,
    val pendingJson: String? = null
)

@Dao
interface SyncBaselineDao {
    @Query("SELECT * FROM sync_baseline")
    suspend fun getAll(): List<SyncBaseline>

    @Query("DELETE FROM sync_baseline")
    suspend fun clear()

    /** Changes with every edit, deletions included. A sum, because one fast clock would hide edits from a maximum. */
    @Query(
        "SELECT TOTAL(t) FROM (SELECT lastUpdated AS t FROM items UNION ALL " +
            "SELECT updatedAt FROM locations UNION ALL SELECT updatedAt FROM sub_locations)"
    )
    fun changeStamp(): Flow<Double>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<SyncBaseline>)
}
