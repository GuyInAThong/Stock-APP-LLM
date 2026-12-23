package com.example.llmstock

import com.example.llmstock.data.local.SyncBaseline
import com.example.llmstock.data.model.Item
import com.example.llmstock.data.sync.CloudFile
import com.example.llmstock.data.sync.CloudStore
import com.example.llmstock.data.sync.LocalStore
import com.example.llmstock.data.sync.LocationsPayload
import com.example.llmstock.data.sync.SyncEngine
import com.example.llmstock.data.sync.SyncLock
import com.example.llmstock.data.sync.sha1Hex
import com.google.gson.Gson
import java.io.IOException

/** A bucket that keeps every version, like B2. */
class FakeCloud : CloudStore {
    var time = 1_000_000L
    private var nextId = 0
    private val files = mutableListOf<Pair<CloudFile, ByteArray>>()

    /** Upload of this name fails before being stored, or after ("reply lost"). */
    var failBefore: String? = null
    var failAfter: String? = null

    override suspend fun list(prefix: String): List<CloudFile> =
        versions(prefix).groupBy { it.name }.values.map { it.last() }

    override suspend fun versions(prefix: String): List<CloudFile> =
        files.map { it.first }.filter { it.name.startsWith(prefix) }

    override suspend fun upload(name: String, bytes: ByteArray, contentType: String): CloudFile {
        if (name == failBefore) throw IOException("offline")
        val file = CloudFile("id${nextId++}", name, sha1Hex(bytes), ++time)
        files += file to bytes
        if (name == failAfter) throw IOException("reply lost")
        return file
    }

    override suspend fun download(fileId: String) = files.first { it.first.fileId == fileId }.second

    override suspend fun delete(file: CloudFile) {
        files.removeAll { it.first.fileId == file.fileId }
    }

    suspend fun text(name: String) = String(download(list(name).single().fileId))
}

class FakeDevice(private val cloud: FakeCloud, private val name: String) : LocalStore {
    val rows = mutableMapOf<String, Item>()
    var roomData = LocationsPayload()
    private var baselines = listOf<SyncBaseline>()
    private var pending = ""
    private var success = 0L
    private val cache = mutableMapOf<String, ByteArray>()

    suspend fun sync() = SyncEngine(
        cloud, this, Gson(), SyncLock(cloud, pause = {}, monotonicMillis = { 0L }), now = { cloud.time }
    ).run(name)

    fun put(item: Item) {
        rows[item.id] = item
    }

    fun edit(id: String, change: (Item) -> Item) = put(change(rows.getValue(id)))

    override suspend fun <T> transaction(block: suspend () -> T): T = block()
    override suspend fun items() = rows.values.toList()
    override suspend fun saveItems(items: List<Item>) = items.forEach { put(it) }
    override suspend fun removeItems(ids: List<String>) = ids.forEach { rows.remove(it) }
    override suspend fun rooms() = roomData
    override suspend fun saveRooms(changed: LocationsPayload) {
        roomData = LocationsPayload(
            (roomData.locations.associateBy { it.id } + changed.locations.associateBy { it.id }).values.toList(),
            (roomData.subLocations.associateBy { it.id } + changed.subLocations.associateBy { it.id }).values.toList()
        )
    }
    override suspend fun baseline() = baselines
    override suspend fun replaceBaseline(rows: List<SyncBaseline>) {
        baselines = rows
    }
    override suspend fun pendingRevision() = pending
    override suspend fun setPendingRevision(id: String) {
        pending = id
    }
    override suspend fun lastSuccess() = success
    override suspend fun setLastSuccess(time: Long) {
        success = time
    }
    override suspend fun cached(sha1: String) = cache[sha1]
    override suspend fun cache(sha1: String, bytes: ByteArray) {
        cache[sha1] = bytes
    }
    override suspend fun trimCache(keep: Set<String>) {
        cache.keys.retainAll(keep)
    }
}
