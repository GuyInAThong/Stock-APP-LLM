package com.example.llmstock.data.sync

import android.util.Base64
import com.example.llmstock.api.B2ApiService
import com.example.llmstock.data.SettingsManager
import com.google.gson.Gson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

sealed class SyncResult {
    data class Success(val syncedCount: Int, val clockSkewed: Boolean = false) : SyncResult()
    data object MissingCredentials : SyncResult()
    /** Another device holds the cloud lock. */
    data object Busy : SyncResult()
    /** The bucket was written by a newer app version. */
    data object UpdateRequired : SyncResult()
    data class Error(val message: String) : SyncResult()
}

@Singleton
class B2SyncManager @Inject constructor(
    private val b2ApiService: B2ApiService,
    private val localStore: RoomLocalStore,
    private val imageSync: ImageSync,
    private val settingsManager: SettingsManager,
    private val gson: Gson
) {
    /** Manual, periodic and after-edit syncs can overlap. */
    private val mutex = Mutex()

    suspend fun sync(): SyncResult = withContext(Dispatchers.IO) { mutex.withLock { runSync() } }

    private suspend fun runSync(): SyncResult {
        val settings = settingsManager.appSettingsFlow.first()
        if (!settings.hasB2Credentials) return SyncResult.MissingCredentials

        return try {
            val credentials = "${settings.b2KeyId}:${settings.b2ApplicationKey}"
            val basicAuth = "Basic " + Base64.encodeToString(credentials.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val auth = b2ApiService.authorizeAccount(basicAuth)
            val missing = auth.allowed?.capabilities?.let { granted -> REQUIRED_CAPABILITIES - granted.toSet() }
            check(missing.isNullOrEmpty()) { "B2 key is missing: ${missing?.joinToString()}" }

            val cloud = B2CloudStore(
                b2ApiService, auth.apiUrl, auth.downloadUrl, auth.authorizationToken, settings.b2BucketId
            )
            localStore.useBucket(settings.b2BucketId)
            imageSync.upload(cloud)
            when (val result = SyncEngine(cloud, localStore, gson).run(settingsManager.deviceId())) {
                is EngineResult.Done -> {
                    imageSync.download(cloud)
                    settingsManager.updateSyncStatus(System.currentTimeMillis(), "OK:${result.itemCount}")
                    SyncResult.Success(result.itemCount, result.clockSkewed)
                }
                EngineResult.Busy -> SyncResult.Busy
                EngineResult.UpdateRequired -> SyncResult.UpdateRequired
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val errorMsg = e.localizedMessage ?: "Sync failed"
            settingsManager.updateSyncStatus(System.currentTimeMillis(), "ERR:$errorMsg")
            SyncResult.Error(errorMsg)
        }
    }

    private companion object {
        val REQUIRED_CAPABILITIES = setOf("listFiles", "readFiles", "writeFiles", "deleteFiles")
    }
}
