package com.example.llmstock.data.sync

import android.content.Context
import com.example.llmstock.data.local.ItemDao
import com.example.llmstock.util.ImageStorageUtil
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import com.example.llmstock.di.ApiModule
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject

/** Picture transfer. Runs outside the lock; a picture that fails is retried on the next sync. */
class ImageSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val itemDao: ItemDao
) {
    suspend fun upload(cloud: CloudStore) {
        val remote = cloud.list(CloudFormat.IMAGES_PREFIX).associateBy { it.name }
        itemDao.getAllItemsSync().filter { !it.deleted }.forEach { item ->
            val key = item.imageKey
            if (key != null && key in remote) return@forEach
            // Not onlineImageUrl: it stays set after the user removes the picture, which would bring it back.
            val source = item.imageUrl ?: return@forEach
            skippingFailures {
                val original = when {
                    isWebUrl(source) -> readWebBytes(source)
                    isLocalPath(source) -> localFile(source).takeIf { it.exists() }?.readBytes()
                    else -> null
                } ?: return@skippingFailures
                // Uploaded by the single-file version and unchanged since: keep that file.
                val legacy = "${CloudFormat.IMAGES_PREFIX}${item.id}.jpg"
                if (key == null && remote[legacy]?.sha1 == sha1Hex(original)) {
                    itemDao.setImageKey(item.id, item.imageUrl, legacy)
                    return@skippingFailures
                }
                val bytes = ImageStorageUtil.asJpeg(context, original) ?: return@skippingFailures
                val name = key ?: "${CloudFormat.IMAGES_PREFIX}${item.id}-${sha1Hex(bytes).take(8)}.jpg"
                if (name !in remote) cloud.upload(name, bytes, "image/jpeg")
                if (key == null) itemDao.setImageKey(item.id, item.imageUrl, name)
            }
        }
    }

    suspend fun download(cloud: CloudStore) {
        val remote = cloud.list(CloudFormat.IMAGES_PREFIX).associateBy { it.name }
        itemDao.getAllItemsSync().filter { !it.deleted }.forEach { item ->
            val key = item.imageKey ?: return@forEach
            val current = item.imageUrl
            if (current != null && (isWebUrl(current) || localFile(current).exists())) return@forEach
            val target = File(ImageStorageUtil.getImageDir(context), key.substringAfterLast('/'))
            skippingFailures {
                if (!target.exists()) {
                    val file = remote[key] ?: return@skippingFailures
                    val partial = File(target.path + ".part")
                    partial.writeBytes(cloud.download(file.fileId))
                    if (!partial.renameTo(target)) return@skippingFailures
                }
                itemDao.setImagePath(item.id, key, target.absolutePath)
            }
        }
    }

    private fun localFile(path: String) = File(path.removePrefix("file://"))

    /** Wikimedia answers 403 to downloads that do not identify the app, so the User-Agent is required. */
    private fun readWebBytes(source: String): ByteArray =
        (URL(source).openConnection() as HttpURLConnection).run {
            setRequestProperty("User-Agent", ApiModule.USER_AGENT)
            connectTimeout = 30_000
            readTimeout = 60_000
            try {
                inputStream.use { it.readBytes() }
            } finally {
                disconnect()
            }
        }

    private suspend fun skippingFailures(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("ImageSync", "Picture skipped: ${e.message}")
        }
    }
}
