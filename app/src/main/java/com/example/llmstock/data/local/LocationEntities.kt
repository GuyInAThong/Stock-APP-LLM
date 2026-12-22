package com.example.llmstock.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

/**
 * A user-defined room (Fridge, Pantry, Garage, …).  Stored as free-form text so the user is never
 * constrained to a hard-coded list.  [sortOrder] controls the display sequence; defaults to
 * insertion order via the integer primary key alternative we emulate with the UUID + explicit column.
 */
@Entity(tableName = "locations")
data class LocationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = System.currentTimeMillis(),
    /** Deleted rows stay in the table so the deletion can be synced. */
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    /** Set when this row was folded into another one with the same name. */
    val replacedBy: String? = null
)

/**
 * An exact spot inside a [LocationEntity], e.g. "Top shelf" inside "Fridge".
 * Cascades delete so removing a room also removes its sub-locations.
 */
@Entity(
    tableName = "sub_locations",
    foreignKeys = [ForeignKey(
        entity = LocationEntity::class,
        parentColumns = ["id"],
        childColumns = ["locationId"],
        onDelete = ForeignKey.CASCADE
    )],
    indices = [Index("locationId")]
)
data class SubLocationEntity(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val locationId: String,
    val name: String,
    val sortOrder: Int = 0,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    val replacedBy: String? = null
)
