package com.example.llmstock.data.model

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.example.llmstock.data.local.StoreListConverter
import java.util.UUID

/**
 * [quantity] is always the total number of units. [batches] optionally splits part of that total by expiry date.
 * Units not covered by a batch ([untrackedQuantity]) are legacy or undated stock, so existing items need no
 * data migration. Gson may leave [batches] null when reading older payloads, hence [batchList].
 */
@Entity(tableName = "items")
data class Item(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val name: String,
    val barcode: String?,
    val quantity: Int,
    val minQuantity: Int,
    val location: String,
    /** Exact spot inside the location (a [SubLocation] key); null = not set. Older rows and payloads stay null. */
    val subLocation: String? = null,
    val imageUrl: String?,
    val category: String? = null,
    val stores: String? = null,
    val onlineImageUrl: String? = null,
    val lastUpdated: Long = System.currentTimeMillis(),
    val batches: List<Batch>? = null,
    /** "Good for N days after opening/buying" for products without a printed date; null = use the category default. */
    val freshDays: Int? = null,
    /** How many days before expiry this item starts warning; null = use the global `expiryLeadDays`. */
    val warnDays: Int? = null,
    /** Deleted items stay as rows so the deletion reaches other devices. */
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
    /** Name of the picture in the bucket; null = not uploaded yet, or no picture. */
    val imageKey: String? = null,
    /**
     * When true (the default) this item appears on the shopping list whenever quantity <= minQuantity.
     * Set to false for sporadically-bought items that should never trigger an automatic restock alert.
     */
    @ColumnInfo(defaultValue = "1") val autoRestock: Boolean = true
) {
    /** True when the item is at or below its minimum AND [autoRestock] is enabled. */
    val isOutOfStock: Boolean
        get() = quantity <= minQuantity && autoRestock

    val storeList: List<Store>
        get() = StoreListConverter.stringToStores(stores)

    val batchList: List<Batch>
        get() = batches.orEmpty()

    /** Units that belong to a batch. */
    val trackedQuantity: Int
        get() = batchList.sumOf { it.quantity }

    /** Units with no batch (stock that predates batches, or has no date). */
    val untrackedQuantity: Int
        get() = (quantity - trackedQuantity).coerceAtLeast(0)

    /** True when a removal must ask which source (batch or untracked units) to take from. */
    val needsBatchChoice: Boolean
        get() = batchList.count { it.quantity > 0 } + (if (untrackedQuantity > 0) 1 else 0) > 1

    /**
     * Returns a copy with quantity changed by [delta], never below zero. Batches stay consistent:
     * a decrease uses untracked units first, then the soonest-expiring batch. UI that asks the user
     * which batch to use calls [withBatchRemoved] instead.
     */
    fun withQuantityDelta(delta: Int): Item =
        copy(quantity = (quantity + delta).coerceAtLeast(0), lastUpdated = System.currentTimeMillis()).reconciled()

    /** Makes batches consistent with [quantity]: drops empty batches and trims batches if they exceed the total. */
    fun reconciled(): Item {
        val trimmed = trimBatchesToTotal(batches, quantity)
        return if (trimmed == batches) this else copy(batches = trimmed)
    }

    /** Adds [amount] units to the batch with the same dates, creating it if needed. */
    fun withBatchAdded(
        amount: Int,
        expiryDate: String?,
        dateType: DateType = DateType.PRINTED,
        startDate: String? = null
    ): Item {
        if (amount <= 0) return this
        val base = reconciled()
        val current = base.batchList
        // New units are sealed, so they never join an opened batch even when the dates match.
        val index = current.indexOfFirst {
            it.expiryDate == expiryDate && it.dateType == dateType && it.startDate == startDate && it.openedDate == null
        }
        val updated = if (index >= 0) {
            current.mapIndexed { i, b -> if (i == index) b.copy(quantity = b.quantity + amount) else b }
        } else {
            current + Batch(quantity = amount, expiryDate = expiryDate, dateType = dateType, startDate = startDate)
        }
        return base.copy(
            quantity = base.quantity + amount,
            batches = updated,
            lastUpdated = System.currentTimeMillis()
        )
    }

    /**
     * Removes up to [amount] units from the batch [batchId], or from the untracked units when [batchId] is null.
     * Never removes more than that source holds; returns this item unchanged if nothing can be removed.
     */
    fun withBatchRemoved(batchId: String?, amount: Int = 1): Item {
        if (amount <= 0) return this
        val base = reconciled()
        if (batchId == null) {
            val take = minOf(amount, base.untrackedQuantity)
            if (take == 0) return this
            return base.copy(quantity = base.quantity - take, lastUpdated = System.currentTimeMillis())
        }
        val target = base.batchList.firstOrNull { it.id == batchId } ?: return this
        val take = minOf(amount, target.quantity)
        val updated = base.batchList
            .map { if (it.id == batchId) it.copy(quantity = it.quantity - take) else it }
            .filter { it.quantity > 0 }
        return base.copy(
            quantity = base.quantity - take,
            batches = updated.ifEmpty { null },
            lastUpdated = System.currentTimeMillis()
        )
    }
}
