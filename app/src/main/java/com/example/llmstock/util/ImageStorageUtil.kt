package com.example.llmstock.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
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

    private const val MAX_SIDE = 1024
    private const val JPEG_QUALITY = 85

    /**
     * [bytes] as an upright JPEG no larger than [MAX_SIDE]. A JPEG that already qualifies is returned
     * unchanged, so a picture is never re-encoded twice. Null when the bytes are not a picture.
     */
    fun asJpeg(context: Context, bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val longest = maxOf(bounds.outWidth, bounds.outHeight)
        if (longest <= 0) return null

        val rotation = rotationOf(context, bytes)
        if (bounds.outMimeType == "image/jpeg" && longest <= MAX_SIDE && rotation == 0) return bytes

        var sample = 1
        while (longest / (sample * 2) >= MAX_SIDE) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null

        val scale = minOf(1f, MAX_SIDE.toFloat() / maxOf(decoded.width, decoded.height))
        val matrix = Matrix().apply {
            postScale(scale, scale)
            postRotate(rotation.toFloat())
        }
        val upright = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        // JPEG has no transparency: put transparent pictures on white instead of black.
        val flat = Bitmap.createBitmap(upright.width, upright.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply {
            drawColor(Color.WHITE)
            drawBitmap(upright, 0f, 0f, null)
        }
        return ByteArrayOutputStream().use { out ->
            flat.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }

    /** Applies [asJpeg] to a newly added picture. The file is left as it is when it cannot be read. */
    fun compressInPlace(context: Context, file: File) {
        try {
            val original = file.readBytes()
            val jpeg = asJpeg(context, original) ?: return
            if (jpeg !== original) file.writeBytes(jpeg)
        } catch (e: Exception) {
            android.util.Log.w("ImageStorageUtil", "Picture not compressed: ${e.message}")
        }
    }

    /** Degrees from the EXIF tag. Goes through a file because the stream API needs Android 7. */
    private fun rotationOf(context: Context, bytes: ByteArray): Int {
        val temp = File.createTempFile("exif", ".jpg", context.cacheDir)
        return try {
            temp.writeBytes(bytes)
            when (ExifInterface(temp.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } catch (e: Exception) {
            0
        } finally {
            temp.delete()
        }
    }

    fun copyUriToInternalStorage(context: Context, sourceUri: Uri): String? {
        return try {
            val destFile = File(getImageDir(context), "item_${UUID.randomUUID()}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(destFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return null
            compressInPlace(context, destFile)
            destFile.absolutePath
        } catch (e: Exception) {
            null
        }
    }
}
