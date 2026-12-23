package com.example.llmstock.data.sync

import com.example.llmstock.data.local.SyncBaseline
import com.example.llmstock.data.model.Item

data class CloudFile(val fileId: String, val name: String, val sha1: String?, val timestamp: Long)

/** The few bucket operations sync needs. Timestamps are the server's. */
interface CloudStore {
    /** Latest version of every file starting with [prefix]. */
    suspend fun list(prefix: String): List<CloudFile>

    /** Every stored version of every file starting with [prefix]. */
    suspend fun versions(prefix: String): List<CloudFile>

    suspend fun upload(name: String, bytes: ByteArray, contentType: String = "application/json"): CloudFile

    suspend fun download(fileId: String): ByteArray

    suspend fun delete(file: CloudFile)
}

/** What sync reads and writes on the device. */
interface LocalStore {
    suspend fun <T> transaction(block: suspend () -> T): T

    /** Every row, deleted ones included. */
    suspend fun items(): List<Item>
    suspend fun saveItems(items: List<Item>)
    suspend fun removeItems(ids: List<String>)

    suspend fun rooms(): LocationsPayload
    suspend fun saveRooms(changed: LocationsPayload)

    suspend fun baseline(): List<SyncBaseline>
    suspend fun replaceBaseline(rows: List<SyncBaseline>)

    /** Id of a changelog entry whose upload was started but not confirmed; "" = none. */
    suspend fun pendingRevision(): String
    suspend fun setPendingRevision(id: String)

    suspend fun lastSuccess(): Long
    suspend fun setLastSuccess(time: Long)

    /** Copy of a downloaded database, so unchanged ones are not fetched again. */
    suspend fun cached(sha1: String): ByteArray?
    suspend fun cache(sha1: String, bytes: ByteArray)
    suspend fun trimCache(keep: Set<String>)
}
