package com.ironanchor.landsome.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

data class PendingCameraCapture(
    val file: File,
    val contentUri: Uri,
)

object LocalPhotoManager {
    private const val MAX_DIMENSION_PX = 1600
    private const val JPEG_QUALITY = 85

    fun createCameraCapture(context: Context): PendingCameraCapture {
        val dir = File(context.cacheDir, "camera_captures").apply { mkdirs() }
        val file = File(dir, "capture_${UUID.randomUUID()}.jpg")
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        return PendingCameraCapture(file = file, contentUri = uri)
    }

    suspend fun importGalleryUris(context: Context, uris: List<Uri>): List<String> =
        withContext(Dispatchers.IO) {
            uris.mapNotNull { uri -> copyAndCompressUri(context, uri) }
        }

    suspend fun finalizeCameraCapture(context: Context, captureFile: File): String? =
        withContext(Dispatchers.IO) {
            if (!captureFile.exists() || captureFile.length() == 0L) return@withContext null
            val savedPath = copyAndCompressFile(context, captureFile)
            captureFile.delete()
            savedPath
        }

    fun deletePhotoFile(path: String) {
        runCatching { File(path).delete() }
    }

    private fun copyAndCompressUri(context: Context, uri: Uri): String? {
        val outDir = File(context.filesDir, "listing_photos").apply { mkdirs() }
        val target = File(outDir, "land_${UUID.randomUUID()}.jpg")
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            val sampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            } ?: return null
            saveBitmapAsJpeg(bitmap, target)
            target.absolutePath
        }.getOrNull()
    }

    private fun copyAndCompressFile(context: Context, source: File): String? {
        val outDir = File(context.filesDir, "listing_photos").apply { mkdirs() }
        val target = File(outDir, "land_${UUID.randomUUID()}.jpg")
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(source.absolutePath, bounds)
            val sampleSize = computeSampleSize(bounds.outWidth, bounds.outHeight)
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bitmap = BitmapFactory.decodeFile(source.absolutePath, decodeOpts) ?: return null
            saveBitmapAsJpeg(bitmap, target)
            target.absolutePath
        }.getOrNull()
    }

    private fun saveBitmapAsJpeg(bitmap: Bitmap, target: File) {
        val scaled = scaleDownIfNeeded(bitmap)
        try {
            FileOutputStream(target).use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }
        } finally {
            if (scaled !== bitmap) scaled.recycle()
            bitmap.recycle()
        }
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap): Bitmap {
        val largest = max(bitmap.width, bitmap.height)
        if (largest <= MAX_DIMENSION_PX || largest <= 0) return bitmap
        val ratio = MAX_DIMENSION_PX.toFloat() / largest.toFloat()
        val w = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val h = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, w, h, true)
    }

    private fun computeSampleSize(width: Int, height: Int): Int {
        var sample = 1
        var w = width
        var h = height
        while (w > MAX_DIMENSION_PX * 2 || h > MAX_DIMENSION_PX * 2) {
            sample *= 2
            w /= 2
            h /= 2
        }
        return sample
    }
}
