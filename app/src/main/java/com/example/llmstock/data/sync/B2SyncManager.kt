package com.example.llmstock.data.sync

import android.content.Context
import android.util.Base64
import com.example.llmstock.api.B2ApiService
import com.example.llmstock.api.B2FileInfo
import com.example.llmstock.api.B2GetUploadUrlRequest
import com.example.llmstock.api.B2ListBucketsRequest
import com.example.llmstock.api.B2ListFilesRequest
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.local.ItemDao
import com.example.llmstock.data.local.LocationDao
import com.example.llmstock.data.model.Item
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.net.URLEncoder
import java.net.URL
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

sealed class SyncResult {
    data class Success(val syncedCount: Int, val uploadedCount: Int, val downloadedCount: Int) : SyncResult()
    data object MissingCredentials : SyncResult()
    data class Error(val message: String) : SyncResult()
}

@Singleton
class B2SyncManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val b2ApiService: B2ApiService,
    private val itemDao: ItemDao,
    private val locationDao: LocationDao,
    private val settingsManager: SettingsManager,
    private val gson: Gson
) {

    companion object {
        private const val INVENTORY_FILE_NAME = "llmstock_items.json"
        private const val IMAGES_PREFIX = "images/"
        private const val LOCATIONS_FILE_NAME = "llmstock_locations.json"
        private const val DATA_PREFIX = "llmstock_"
    }

    suspend fun sync(): SyncResult = withContext(Dispatchers.IO) {
        val settings = settingsManager.appSettingsFlow.first()
        if (!settings.hasB2Credentials) {
            return@withContext SyncResult.MissingCredentials
        }

        try {
            val credentials = "${settings.b2KeyId}:${settings.b2ApplicationKey}"
            val basicAuth = "Basic " + Base64.encodeToString(
                credentials.toByteArray(Charsets.UTF_8),
                Base64.NO_WRAP
            )
            val auth = b2ApiService.authorizeAccount(basicAuth)

            val bucketName = resolveBucketName(
                auth.apiUrl,
                auth.authorizationToken,
                auth.accountId,
                settings.b2BucketId,
                auth.allowed?.bucketName
            )

            val filesResponse = b2ApiService.listFileNames(
                url = "${auth.apiUrl}/b2api/v2/b2_list_file_names",
                authToken = auth.authorizationToken,
                request = B2ListFilesRequest(bucketId = settings.b2BucketId, maxFileCount = 1000)
            )
            // Listed again by prefix: with many images the data files can fall outside the first page.
            val dataFiles = b2ApiService.listFileNames(
                url = "${auth.apiUrl}/b2api/v2/b2_list_file_names",
                authToken = auth.authorizationToken,
                request = B2ListFilesRequest(bucketId = settings.b2BucketId, prefix = DATA_PREFIX)
            )
            val remoteFilesByName = (filesResponse.files + dataFiles.files).associateBy { it.fileName }

            // Rooms go first so items can be repaired against the merged list.
            val remoteRooms = if (remoteFilesByName.containsKey(LOCATIONS_FILE_NAME)) {
                val url = "${auth.downloadUrl}/file/$bucketName/$LOCATIONS_FILE_NAME"
                val json = b2ApiService.downloadFile(url, auth.authorizationToken).string()
                gson.fromJson(json, LocationsPayload::class.java) ?: LocationsPayload()
            } else {
                null
            }
            val localRooms = LocationsPayload(locationDao.getAllLocationRows(), locationDao.getAllSubLocationRows())
            val rooms = LocationMerger.merge(localRooms, remoteRooms ?: LocationsPayload())
            (rooms.locations - localRooms.locations.toSet()).forEach { locationDao.insertLocation(it) }
            (rooms.subLocations - localRooms.subLocations.toSet()).forEach { locationDao.insertSubLocation(it) }
            val hasRooms = rooms.locations.isNotEmpty()
            if (hasRooms && rooms != remoteRooms) {
                uploadJson(LOCATIONS_FILE_NAME, gson.toJson(rooms), auth.apiUrl, auth.authorizationToken, settings.b2BucketId)
            }

            val remoteItems: List<Item> = if (remoteFilesByName.containsKey(INVENTORY_FILE_NAME)) {
                val downloadUrl = "${auth.downloadUrl}/file/$bucketName/$INVENTORY_FILE_NAME"
                val json = b2ApiService.downloadFile(downloadUrl, auth.authorizationToken).string()
                if (json.isBlank()) emptyList() else {
                    val listType = object : TypeToken<List<Item>>() {}.type
                    gson.fromJson<List<Item>>(json, listType) ?: emptyList()
                }
            } else {
                emptyList()
            }

            val localItems = itemDao.getAllItemsSync().map { item ->
                val uploaded = uploadLocalImageIfNeeded(
                    item, auth.apiUrl, auth.authorizationToken, settings.b2BucketId, remoteFilesByName
                )
                // If upload changed onlineImageUrl, persist the update locally now so the inventory
                // JSON written below reflects the b2:// key and subsequent syncs skip re-upload.
                if (uploaded.onlineImageUrl != item.onlineImageUrl) {
                    itemDao.updateItem(uploaded)
                }
                uploaded
            }

            val resolved = SyncConflictResolver.merge(localItems, remoteItems)
            val repaired = LocationMerger.repairItems(resolved.mergedItems, rooms)
            val changed = repaired - resolved.mergedItems.toSet()
            val mergeResult = SyncMergeResult(
                mergedItems = repaired,
                itemsToSaveLocally = (resolved.itemsToSaveLocally.map { it.id } + changed.map { it.id }).toSet()
                    .let { ids -> repaired.filter { it.id in ids } },
                needsRemoteUpload = resolved.needsRemoteUpload || changed.isNotEmpty()
            )

            val finalizedLocalSaves = mergeResult.itemsToSaveLocally.map { item ->
                downloadRemoteImageIfNeeded(
                    item, auth.downloadUrl, bucketName, auth.authorizationToken, remoteFilesByName
                )
            }

            if (finalizedLocalSaves.isNotEmpty()) {
                itemDao.insertItems(finalizedLocalSaves)
            }

            // Only upload inventory JSON if there are real changes or the remote file is missing.
            // This prevents creating duplicate file versions on every sync when nothing changed.
            val remoteInventoryExists = remoteFilesByName.containsKey(INVENTORY_FILE_NAME)
            val shouldUploadInventory = mergeResult.needsRemoteUpload || !remoteInventoryExists

            if (shouldUploadInventory) {
                // Avoid re-uploading identical content (prevents duplicate B2 file versions)
                val newInventoryJson = gson.toJson(mergeResult.mergedItems)
                val lastUploadedHash = settings.lastInventoryUploadHash
                val newHash = sha1Hex(newInventoryJson.toByteArray(Charsets.UTF_8))

                if (lastUploadedHash != newHash || !remoteInventoryExists) {
                    uploadInventoryJson(
                        items = mergeResult.mergedItems,
                        apiUrl = auth.apiUrl,
                        authToken = auth.authorizationToken,
                        bucketId = settings.b2BucketId,
                        remoteFileNames = remoteFilesByName.keys
                    )
                    settingsManager.updateLastInventoryUploadHash(newHash)
                }
            }

            settingsManager.updateSyncStatus(
                System.currentTimeMillis(),
                "OK:${mergeResult.mergedItems.size}"
            )

            SyncResult.Success(
                syncedCount = mergeResult.mergedItems.size,
                uploadedCount = if (shouldUploadInventory) mergeResult.mergedItems.size else 0,
                downloadedCount = finalizedLocalSaves.size
            )
        } catch (e: Exception) {
            val errorMsg = e.localizedMessage ?: "Sync failed"
            settingsManager.updateSyncStatus(System.currentTimeMillis(), "ERR:$errorMsg")
            SyncResult.Error(errorMsg)
        }
    }

    private suspend fun resolveBucketName(
        apiUrl: String,
        authToken: String,
        accountId: String,
        bucketId: String,
        allowedBucketName: String?
    ): String {
        if (!allowedBucketName.isNullOrBlank()) return allowedBucketName
        val buckets = b2ApiService.listBuckets(
            url = "$apiUrl/b2api/v2/b2_list_buckets",
            authToken = authToken,
            request = B2ListBucketsRequest(accountId = accountId, bucketId = bucketId)
        )
        return buckets.buckets.firstOrNull { it.bucketId == bucketId }?.bucketName
            ?: throw IllegalStateException("Bucket not found for ID: $bucketId")
    }

    private suspend fun uploadInventoryJson(
        items: List<Item>,
        apiUrl: String,
        authToken: String,
        bucketId: String,
        remoteFileNames: Set<String>
    ) {
        val itemsForRemote = items.map { item ->
            val remoteImageKey = "$IMAGES_PREFIX${item.id}.jpg"
            if (remoteFileNames.contains(remoteImageKey) || isLocalImageFile(item.imageUrl) || item.onlineImageUrl?.startsWith("b2://") == true) {
                item.copy(imageUrl = "b2://$remoteImageKey")
            } else {
                item
            }
        }
        // "" (not null) tells other devices the spot was cleared; older app versions omit the field.
        val json = gson.toJson(itemsForRemote.map { it.copy(subLocation = it.subLocation.orEmpty()) })
        uploadJson(INVENTORY_FILE_NAME, json, apiUrl, authToken, bucketId)
    }

    private suspend fun uploadJson(fileName: String, json: String, apiUrl: String, authToken: String, bucketId: String) {
        val jsonBytes = json.toByteArray(Charsets.UTF_8)
        val uploadUrlResp = b2ApiService.getUploadUrl(
            url = "$apiUrl/b2api/v2/b2_get_upload_url",
            authToken = authToken,
            request = B2GetUploadUrlRequest(bucketId = bucketId)
        )
        b2ApiService.uploadFile(
            uploadUrl = uploadUrlResp.uploadUrl,
            uploadAuthToken = uploadUrlResp.authorizationToken,
            encodedFileName = encodeB2FileName(fileName),
            contentType = "application/json",
            sha1Hex = sha1Hex(jsonBytes),
            body = jsonBytes.toRequestBody("application/json".toMediaType())
        )
    }

    private suspend fun uploadLocalImageIfNeeded(
        item: Item,
        apiUrl: String,
        authToken: String,
        bucketId: String,
        remoteFiles: Map<String, B2FileInfo>
    ): Item {
        val path = item.imageUrl ?: item.onlineImageUrl ?: return item
        val bytes = when {
            isLocalImageFile(path) -> File(path.removePrefix("file://")).takeIf { it.exists() }?.readBytes()
            path.startsWith("http://") || path.startsWith("https://") -> URL(path).openStream().use { it.readBytes() }
            else -> null
        } ?: return item

        val remoteKey = "$IMAGES_PREFIX${item.id}.jpg"
        val localSha1 = sha1Hex(bytes)

        // Always upload: B2 is an append-only store, each upload creates a new version.
        // We compare SHA-1 against the last-known upload hash stored in item metadata to avoid
        // re-uploading unchanged bytes, but we do NOT skip based on remote key existence alone
        // (old key existing does not mean the bytes match the current local file).
        val remoteInfo = remoteFiles[remoteKey]
        val uploadNeeded = remoteInfo?.contentSha1 != localSha1
        if (uploadNeeded) {
            val uploadUrlResp = b2ApiService.getUploadUrl(
                url = "$apiUrl/b2api/v2/b2_get_upload_url",
                authToken = authToken,
                request = B2GetUploadUrlRequest(bucketId = bucketId)
            )
            b2ApiService.uploadFile(
                uploadUrl = uploadUrlResp.uploadUrl,
                uploadAuthToken = uploadUrlResp.authorizationToken,
                encodedFileName = encodeB2FileName(remoteKey),
                contentType = "image/jpeg",
                sha1Hex = localSha1,
                body = bytes.toRequestBody("image/jpeg".toMediaType())
            )
            // Mark the imageUrl with the b2:// reference so subsequent syncs know it is on B2
            return item.copy(onlineImageUrl = "b2://$remoteKey")
        }
        return item
    }

    private suspend fun downloadRemoteImageIfNeeded(
        item: Item,
        downloadUrlBase: String,
        bucketName: String,
        authToken: String,
        remoteFileNames: Map<String, B2FileInfo>
    ): Item {
        val imageUrl = item.imageUrl ?: return item
        val remoteKey = when {
            imageUrl.startsWith("b2://") -> imageUrl.removePrefix("b2://")
            remoteFileNames.containsKey("$IMAGES_PREFIX${item.id}.jpg") -> "$IMAGES_PREFIX${item.id}.jpg"
            else -> return item
        }
        if (!remoteFileNames.containsKey(remoteKey)) return item

        val imageDir = File(context.filesDir, "item_images").apply { mkdirs() }
        val localFile = File(imageDir, "${item.id}.jpg")
        if (!localFile.exists()) {
            val url = "$downloadUrlBase/file/$bucketName/$remoteKey"
            val body = b2ApiService.downloadFile(url, authToken)
            localFile.writeBytes(body.bytes())
        }
        return item.copy(imageUrl = localFile.absolutePath)
    }

    private fun isLocalImageFile(imageUrl: String?): Boolean {
        if (imageUrl.isNullOrBlank()) return false
        if (imageUrl.startsWith("http://") || imageUrl.startsWith("https://") || imageUrl.startsWith("b2://")) {
            return false
        }
        return File(imageUrl.removePrefix("file://")).exists()
    }

    private fun encodeB2FileName(name: String): String {
        return URLEncoder.encode(name, "UTF-8").replace("+", "%20").replace("%2F", "/")
    }

    private fun sha1Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

}
