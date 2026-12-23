package com.example.llmstock.data.sync

import android.content.Context
import androidx.room.withTransaction
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.local.AppDatabase
import com.example.llmstock.data.local.SyncBaseline
import com.example.llmstock.data.model.Item
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject

class RoomLocalStore @Inject constructor(
    @ApplicationContext context: Context,
    private val database: AppDatabase,
    private val settings: SettingsManager
) : LocalStore {
    private val cacheDir = File(context.filesDir, "sync_cache")

    override suspend fun <T> transaction(block: suspend () -> T): T = database.withTransaction { block() }

    override suspend fun items(): List<Item> = database.itemDao().getAllItemsSync()

    override suspend fun saveItems(items: List<Item>) = database.itemDao().insertItems(items)

    override suspend fun removeItems(ids: List<String>) =
        ids.chunked(500).forEach { database.itemDao().purgeItems(it) }

    override suspend fun rooms(): LocationsPayload = database.locationDao().let {
        LocationsPayload(it.getAllLocationRows(), it.getAllSubLocationRows())
    }

    override suspend fun saveRooms(changed: LocationsPayload) {
        changed.locations.forEach { database.locationDao().insertLocation(it) }
        changed.subLocations.forEach { database.locationDao().insertSubLocation(it) }
    }

    override suspend fun baseline(): List<SyncBaseline> = database.syncBaselineDao().getAll()

    override suspend fun replaceBaseline(rows: List<SyncBaseline>) = database.withTransaction {
        database.syncBaselineDao().clear()
        database.syncBaselineDao().insertAll(rows)
    }

    override suspend fun pendingRevision(): String = settings.syncState().pendingRevision

    override suspend fun setPendingRevision(id: String) = settings.updatePendingRevision(id)

    override suspend fun lastSuccess(): Long = settings.syncState().lastSuccess

    override suspend fun setLastSuccess(time: Long) = settings.updateLastSuccess(time)

    override suspend fun cached(sha1: String): ByteArray? =
        File(cacheDir, "$sha1.json").takeIf { it.exists() }?.readBytes()?.takeIf { sha1Hex(it) == sha1 }

    override suspend fun cache(sha1: String, bytes: ByteArray) {
        cacheDir.mkdirs()
        File(cacheDir, "$sha1.json").writeBytes(bytes)
    }

    override suspend fun trimCache(keep: Set<String>) {
        cacheDir.listFiles()?.filter { it.nameWithoutExtension !in keep }?.forEach { it.delete() }
    }

    /** The bookkeeping describes one bucket; it must not be applied to another. */
    suspend fun useBucket(bucketId: String) {
        if (settings.syncState().bucketId == bucketId) return
        replaceBaseline(emptyList())
        settings.resetSyncState(bucketId)
    }
}
