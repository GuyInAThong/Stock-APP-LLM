package com.example.llmstock.data.repository

import com.example.llmstock.data.local.ItemDao
import com.example.llmstock.data.model.ExpiryStatus
import com.example.llmstock.data.model.FreshnessDefaults
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.model.withEstimatedUnitAdded
import com.example.llmstock.util.IsoDate
import com.example.llmstock.data.sync.B2SyncManager
import com.example.llmstock.data.sync.SyncResult
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StockRepository @Inject constructor(
    private val itemDao: ItemDao,
    private val b2SyncManager: B2SyncManager
) {
    fun getAllItems(): Flow<List<Item>> = itemDao.getAllItems()

    fun getItemsByLocation(location: String): Flow<List<Item>> = itemDao.getItemsByLocation(location)

    fun getOutOfStockItems(): Flow<List<Item>> = itemDao.getOutOfStockItems()

    suspend fun getItemById(id: String): Item? = itemDao.getItemById(id)

    suspend fun getItemByBarcode(barcode: String): Item? = itemDao.getItemByBarcode(barcode)

    /**
     * Adjusts stock for a barcode that already exists.
     * Returns the updated item, or null when the barcode is unknown.
     * Quantity never goes below zero.
     */
    suspend fun adjustQuantityByBarcode(barcode: String, delta: Int): Item? {
        val existing = itemDao.getItemByBarcode(barcode.trim()) ?: return null
        val updated = existing.withQuantityDelta(delta)
        itemDao.updateItem(updated)
        return updated
    }

    /** Adds one unit with [expiryDate] to the item with this barcode. Returns the updated item, or null if unknown. */
    suspend fun addDatedUnitByBarcode(barcode: String, expiryDate: String): Item? {
        val existing = itemDao.getItemByBarcode(barcode.trim()) ?: return null
        // Scanned stock was bought today; record it so the batch shows a bought date.
        val updated = existing.withBatchAdded(1, expiryDate, startDate = IsoDate.today())
        itemDao.updateItem(updated)
        return updated
    }

    /**
     * Adds one unit with an estimated expiry (today + the item's freshness period). Returns null if the barcode is
     * unknown; returns the item unchanged if it has no freshness period, so callers should check first.
     */
    suspend fun addEstimatedUnitByBarcode(barcode: String): Item? {
        val existing = itemDao.getItemByBarcode(barcode.trim()) ?: return null
        val updated = existing.withEstimatedUnitAdded(IsoDate.today()) ?: return existing
        itemDao.updateItem(updated)
        return updated
    }

    /** Sets the freshness period of one item (null = back to the category default). */
    suspend fun setFreshDays(itemId: String, days: Int?) {
        val existing = itemDao.getItemById(itemId) ?: return
        val clean = days?.takeIf { it in 1..FreshnessDefaults.MAX_DAYS }
        if (existing.freshDays == clean) return
        itemDao.updateItem(existing.copy(freshDays = clean, lastUpdated = System.currentTimeMillis()))
    }

    /** Toggles whether this item appears on the shopping list when it runs low or out. */
    suspend fun setAutoRestock(itemId: String, enabled: Boolean) {
        val existing = itemDao.getItemById(itemId) ?: return
        if (existing.autoRestock == enabled) return
        itemDao.updateItem(existing.copy(autoRestock = enabled, lastUpdated = System.currentTimeMillis()))
    }

    /** Sets the per-item warning window (null = back to the global setting). */
    suspend fun setWarnDays(itemId: String, days: Int?) {
        val existing = itemDao.getItemById(itemId) ?: return
        val clean = days?.takeIf { it in 0..ExpiryStatus.MAX_LEAD_DAYS }
        if (existing.warnDays == clean) return
        itemDao.updateItem(existing.copy(warnDays = clean, lastUpdated = System.currentTimeMillis()))
    }

    /** Removes one unit from [batchId] (or from the undated units when null). Null if the item is gone. */
    suspend fun removeUnitFromBatch(itemId: String, batchId: String?): Item? {
        val existing = itemDao.getItemById(itemId) ?: return null
        val updated = existing.withBatchRemoved(batchId, 1)
        if (updated != existing) itemDao.updateItem(updated)
        return updated
    }

    suspend fun insertItem(item: Item) {
        itemDao.insertItem(item.copy(lastUpdated = System.currentTimeMillis()).reconciled())
    }

    suspend fun updateItem(item: Item) {
        // The edit screen builds a fresh Item: keep the cloud picture name unless the picture changed.
        val existing = itemDao.getItemById(item.id)
        val imageKey = existing?.takeIf { it.imageUrl == item.imageUrl }?.imageKey
        itemDao.updateItem(item.copy(imageKey = imageKey, warnDays = item.warnDays ?: existing?.warnDays, lastUpdated = System.currentTimeMillis()).reconciled())
    }

    /** Removes one unit from an item with a single source (see [Item.needsBatchChoice]). Null if the item is gone. */
    suspend fun removeOneUnit(itemId: String): Item? {
        val existing = itemDao.getItemById(itemId) ?: return null
        val updated = existing.withQuantityDelta(-1)
        if (updated.quantity != existing.quantity) itemDao.updateItem(updated)
        return updated
    }

    suspend fun deleteItemById(id: String) = itemDao.deleteItemById(id)

    // Backblaze B2 synchronization
    suspend fun syncWithBackblaze(): SyncResult = b2SyncManager.sync()
}
