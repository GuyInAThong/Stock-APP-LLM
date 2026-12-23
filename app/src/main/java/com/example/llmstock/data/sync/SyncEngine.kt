package com.example.llmstock.data.sync

import com.example.llmstock.data.local.SyncBaseline
import com.example.llmstock.data.model.Item
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import java.util.UUID
import kotlin.math.abs

sealed class EngineResult {
    data class Done(val itemCount: Int, val uploaded: Int, val downloaded: Int, val clockSkewed: Boolean) : EngineResult()
    data object Busy : EngineResult()
    data object UpdateRequired : EngineResult()
}

private class NewerFormatException : Exception()

private data class CloudState(
    val changelogId: String?,
    val changelog: Changelog?,
    val items: List<Item>,
    val rooms: LocationsPayload,
    /** True when [items] come from the single-file layout. */
    val legacy: Boolean
)

private data class Applied(val merged: List<Item>, val rooms: LocationsPayload, val saved: Int)

/** One locked sync between [local] and [cloud]. Pictures are transferred outside of it. */
class SyncEngine(
    private val cloud: CloudStore,
    private val local: LocalStore,
    private val gson: Gson,
    private val lock: SyncLock = SyncLock(cloud),
    private val now: () -> Long = { System.currentTimeMillis() }
) {
    suspend fun run(deviceId: String): EngineResult {
        val held = lock.acquire(deviceId) ?: return EngineResult.Busy
        val clockSkewed = abs(now() - held.serverTime) > MAX_SKEW_MILLIS
        return try {
            syncLocked(deviceId, held, clockSkewed)
        } catch (e: NewerFormatException) {
            EngineResult.UpdateRequired
        } finally {
            held.release()
        }
    }

    private suspend fun syncLocked(deviceId: String, held: SyncLock.Held, clockSkewed: Boolean): EngineResult {
        val state = readCloud()
        settlePending(state.changelog)
        val applied = apply(state, held.serverTime)
        val changelog = state.changelog ?: Changelog()

        val latest = cloud.list(CloudFormat.LOCATIONS_PREFIX).associate { it.name to it.fileId }
        val refs = changelog.databases.toMutableMap()
        val changes = mutableListOf<DatabaseChange>()
        for ((name, database) in split(applied, changelog.databases.keys)) {
            val bytes = gson.toJson(database).toByteArray(Charsets.UTF_8)
            val sha1 = sha1Hex(bytes)
            val old = changelog.databases[name]
            // Also re-upload when an interrupted sync left a newer, uncommitted version on top.
            if (old != null && old.sha1 == sha1 && latest[name] == old.fileId) continue
            val file = cloud.upload(name, bytes)
            local.cache(sha1, bytes)
            refs[name] = DatabaseRef(file.fileId, sha1, held.serverTime)
            changes += DatabaseChange(name, old?.sha1, sha1)
        }

        val referenced = applied.merged.filter { !it.deleted }.mapNotNull { it.imageKey }.toSet()
        val unused = cloud.list(CloudFormat.IMAGES_PREFIX).map { it.name }.filter { it !in referenced }
            .associateWith { changelog.unusedImages[it] ?: held.serverTime }
        val (expired, waiting) = unused.entries.partition { held.serverTime - it.value >= IMAGE_GRACE_MILLIS }
        val unusedImages = waiting.associate { it.key to it.value }

        val dirty = state.changelog == null || changes.isNotEmpty() || unusedImages != changelog.unusedImages
        if (dirty) {
            val currentId = cloud.list(CloudFormat.CHANGELOG).firstOrNull { it.name == CloudFormat.CHANGELOG }?.fileId
            if (currentId != state.changelogId || !held.stillHeld()) return EngineResult.Busy

            val entry = ChangeEntry(
                id = UUID.randomUUID().toString(),
                revision = (changelog.entries.lastOrNull()?.revision ?: 0L) + 1,
                timestamp = held.serverTime,
                deviceId = deviceId,
                changes = changes
            )
            val next = Changelog(
                databases = refs.toSortedMap(),
                entries = if (changes.isEmpty()) changelog.entries
                else (changelog.entries + entry).takeLast(CloudFormat.MAX_ENTRIES),
                unusedImages = unusedImages
            )
            markPending(applied.merged, entry.id)
            cloud.upload(CloudFormat.CHANGELOG, gson.toJson(next).toByteArray(Charsets.UTF_8))
        }

        local.transaction {
            local.replaceBaseline(applied.merged.map { SyncBaseline(it.id, gson.toJson(it)) })
            local.setPendingRevision("")
            local.setLastSuccess(now())
        }
        local.trimCache(refs.values.map { it.sha1 }.toSet())
        if (expired.isNotEmpty()) {
            val names = expired.map { it.key }.toSet()
            cloud.versions(CloudFormat.IMAGES_PREFIX).filter { it.name in names }.forEach { cloud.delete(it) }
        }
        return EngineResult.Done(applied.merged.count { !it.deleted }, changes.size, applied.saved, clockSkewed)
    }

    private suspend fun readCloud(): CloudState {
        val head = cloud.list(CloudFormat.CHANGELOG).firstOrNull { it.name == CloudFormat.CHANGELOG }
            ?: return readLegacy()
        val changelog = gson.fromJson(text(cloud.download(head.fileId)), Changelog::class.java)
        if (changelog.schemaVersion > CloudFormat.SCHEMA_VERSION) throw NewerFormatException()

        val databases = changelog.databases.map { (name, ref) ->
            val bytes = local.cached(ref.sha1)
                ?: downloadCommitted(name, ref).also { local.cache(ref.sha1, it) }
            gson.fromJson(text(bytes), LocationDatabase::class.java)
                .also { if (it.schemaVersion > CloudFormat.SCHEMA_VERSION) throw NewerFormatException() }
        }
        val items = databases.flatMap { it.items }.groupBy { it.id }
            .map { (_, copies) -> copies.maxBy { it.lastUpdated } }
        val rooms = LocationsPayload(databases.mapNotNull { it.location }, databases.flatMap { it.subLocations })
        return CloudState(head.fileId, changelog, items, rooms, legacy = false)
    }

    /**
     * The version the changelog names. If bucket cleanup removed it (an interrupted sync had left a newer
     * one on top), the newest version is used so sync does not stay stuck.
     */
    private suspend fun downloadCommitted(name: String, ref: DatabaseRef): ByteArray = try {
        cloud.download(ref.fileId)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val versions = cloud.versions(name).filter { it.name == name }
        if (versions.isEmpty() || versions.any { it.fileId == ref.fileId }) throw e
        cloud.download(versions.maxBy { it.timestamp }.fileId)
    }

    private suspend fun readLegacy(): CloudState {
        val files = cloud.list("llmstock_").associateBy { it.name }
        val rooms = files[CloudFormat.LEGACY_LOCATIONS]
            ?.let { gson.fromJson(text(cloud.download(it.fileId)), LocationsPayload::class.java) }
        val itemList = object : TypeToken<List<Item>>() {}.type
        val items: List<Item>? = files[CloudFormat.LEGACY_ITEMS]
            ?.let { gson.fromJson(text(cloud.download(it.fileId)), itemList) }
        return CloudState(null, null, items.orEmpty(), rooms ?: LocationsPayload(), legacy = true)
    }

    /** An earlier upload whose reply was lost: if the changelog has it, those changes must not count twice. */
    private suspend fun settlePending(changelog: Changelog?) {
        val pending = local.pendingRevision()
        if (pending.isEmpty()) return
        if (changelog?.entries.orEmpty().any { it.id == pending }) {
            val rows = local.baseline().mapNotNull { row -> row.pendingJson?.let { SyncBaseline(row.itemId, it) } }
            local.replaceBaseline(rows)
        }
        local.setPendingRevision("")
    }

    private suspend fun markPending(merged: List<Item>, revisionId: String) = local.transaction {
        val old = local.baseline().associate { it.itemId to it.json }
        val new = merged.associate { it.id to gson.toJson(it) }
        local.replaceBaseline((old.keys + new.keys).map { SyncBaseline(it, old[it], new[it]) })
        local.setPendingRevision(revisionId)
    }

    /** Merges the cloud into the device in one transaction, so an edit made meanwhile cannot be overwritten. */
    private suspend fun apply(state: CloudState, serverTime: Long): Applied = local.transaction {
        val localRooms = local.rooms()
        val rooms = LocationMerger.merge(localRooms, state.rooms)
        local.saveRooms(
            LocationsPayload(
                rooms.locations - localRooms.locations.toSet(),
                rooms.subLocations - localRooms.subLocations.toSet()
            )
        )

        val rows = local.items()
        val base = local.baseline()
            .mapNotNull { row -> row.json?.let { row.itemId to gson.fromJson(it, Item::class.java) } }
            .toMap()
        val cloudItems = state.items.map { it.toCloud() }
        val merged = if (state.legacy) {
            val legacy = state.items.map { it.withLegacyImageKey() }
            val keys = (legacy + rows.map { it.withLegacyImageKey() })
                .mapNotNull { item -> item.imageKey?.let { item.id to it } }.toMap()
            SyncConflictResolver.merge(rows, legacy).mergedItems
                .map { it.copy(imageKey = it.imageKey ?: keys[it.id]).toCloud() }
        } else {
            val lastSuccess = local.lastSuccess()
            val longAway = lastSuccess > 0 && serverTime - lastSuccess > TOMBSTONE_MILLIS
            ItemMerger.merge(base, rows.map { it.toCloud() }, cloudItems, longAway)
        }
        val result = LocationMerger.repairItems(merged, rooms)
            .filterNot { it.deleted && serverTime - it.lastUpdated > TOMBSTONE_MILLIS }
            .map { it.toCloud() }
            .sortedBy { it.id }

        val rowsById = rows.associateBy { it.id }
        val changed = result.map { it.toLocal(rowsById[it.id]) }.filter { it != rowsById[it.id] }
        if (changed.isNotEmpty()) local.saveItems(changed)
        val removed = (rowsById.keys - result.map { it.id }.toSet()).toList()
        if (removed.isNotEmpty()) local.removeItems(removed)
        // Until the upload is committed, this device's changes are still measured against the cloud.
        local.replaceBaseline(cloudItems.map { SyncBaseline(it.id, gson.toJson(it)) })
        Applied(result, rooms, changed.size)
    }

    private fun split(applied: Applied, existing: Set<String>): Map<String, LocationDatabase> {
        val roomIds = applied.rooms.locations.map { it.id }.toSet()
        val items = applied.merged.groupBy { if (it.location in roomIds) it.location else "" }
        val spots = applied.rooms.subLocations.groupBy { it.locationId }
        val files = applied.rooms.locations.associate { room ->
            CloudFormat.locationFile(room.id) to LocationDatabase(
                location = room,
                subLocations = spots[room.id].orEmpty().sortedBy { it.id },
                items = items[room.id].orEmpty()
            )
        }.toMutableMap()
        val unassigned = items[""].orEmpty()
        if (unassigned.isNotEmpty() || CloudFormat.UNASSIGNED in existing) {
            files[CloudFormat.UNASSIGNED] = LocationDatabase(items = unassigned)
        }
        return files.toSortedMap()
    }

    private fun text(bytes: ByteArray) = String(bytes, Charsets.UTF_8)

    companion object {
        private const val DAY_MILLIS = 24 * 60 * 60 * 1000L
        const val TOMBSTONE_MILLIS = 180 * DAY_MILLIS
        const val IMAGE_GRACE_MILLIS = 30 * DAY_MILLIS
        private const val MAX_SKEW_MILLIS = 2 * 60 * 1000L
    }
}
