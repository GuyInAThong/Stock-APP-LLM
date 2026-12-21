package com.example.llmstock.util

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

object ImageStorageUtil {

    fun getImageDir(context: Context): File {
        return File(context.filesDir, "item_images").apply {
            if (!exists()) mkdirs()
        }
    }

    fun createCameraCaptureUri(context: Context): Pair<Uri, File> {
        val file = File(getImageDir(context), "item_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        return uri to file
    }

    fun copyUriToInternalStorage(context: Context, sourceUri: Uri): String? {
        return try {
            val destFile = File(getImageDir(context), "item_${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            destFile.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}
