package com.example.llmstock.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * Advisory lock made of versions of one file. B2 has no atomic "create if absent", so every contender
 * uploads a version and the oldest live one wins. This narrows the race; it cannot remove it.
 */
class SyncLock(
    private val cloud: CloudStore,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val monotonicMillis: () -> Long = { System.nanoTime() / 1_000_000 }
) {
    inner class Held(private val file: CloudFile, private val since: Long) {
        /** Server time when the lock was taken. */
        val serverTime: Long get() = file.timestamp

        /** False once the lock is old enough for another device to have broken it. */
        suspend fun stillHeld(): Boolean =
            monotonicMillis() - since < STALE_MILLIS - MARGIN_MILLIS && winner(file) == file.fileId

        suspend fun release() = withContext(NonCancellable) { remove(file) }
    }

    /** Null when another device holds the lock. */
    suspend fun acquire(deviceId: String): Held? {
        val since = monotonicMillis()
        val mine = cloud.upload(CloudFormat.LOCK, deviceId.toByteArray(), "text/plain")
        var won = false
        try {
            if (winner(mine) == mine.fileId) {
                pause(SETTLE_MILLIS)
                won = winner(mine) == mine.fileId
            }
        } finally {
            if (!won) withContext(NonCancellable) { remove(mine) }
        }
        return if (won) Held(mine, since) else null
    }

    /** Id of the oldest live lock version; removes stale ones on the way. Age compares two server times. */
    private suspend fun winner(mine: CloudFile): String? {
        val (stale, live) = cloud.versions(CloudFormat.LOCK)
            .filter { it.name == CloudFormat.LOCK }
            .partition { mine.timestamp - it.timestamp > STALE_MILLIS }
        stale.forEach { remove(it) }
        return live.minWithOrNull(compareBy<CloudFile>({ it.timestamp }, { it.fileId }))?.fileId
    }

    /** A lock that cannot be removed expires on its own, so a failure here must not hide the sync result. */
    private suspend fun remove(file: CloudFile) {
        try {
            cloud.delete(file)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Already gone, or offline.
        }
    }

    companion object {
        const val STALE_MILLIS = 10 * 60 * 1000L
        private const val MARGIN_MILLIS = 2 * 60 * 1000L
        private const val SETTLE_MILLIS = 2000L
    }
}
