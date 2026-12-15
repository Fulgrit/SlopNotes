package com.slopnotes.app.domain.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class StoredMedia(
    val localPath: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
)

/**
 * Compresses picked/shared images into `filesDir/media/` as JPEGs (max 1600px on the longest side,
 * quality 85%) with EXIF orientation baked in, and manages media file lookup and deletion.
 */
class MediaStorageManager(private val context: Context) {

    suspend fun importImage(uri: Uri): StoredMedia? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val orientation = resolver.openInputStream(uri)?.use { stream ->
            ExifInterface(stream).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL,
            )
        } ?: ExifInterface.ORIENTATION_NORMAL

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, MAX_DIMENSION)
        }
        val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, decodeOptions) }
            ?: return@withContext null

        val oriented = applyExifOrientation(decoded, orientation)
        if (oriented !== decoded) decoded.recycle()

        val finalBitmap = scaleToMaxDimension(oriented, MAX_DIMENSION)
        if (finalBitmap !== oriented) oriented.recycle()

        try {
            val mediaDir = File(context.filesDir, MEDIA_DIR).apply { mkdirs() }
            val fileName = "att_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
            val outFile = File(mediaDir, fileName)
            FileOutputStream(outFile).use { out ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                    outFile.delete()
                    return@withContext null
                }
            }
            StoredMedia(
                localPath = "$MEDIA_DIR/$fileName",
                mimeType = MIME_JPEG,
                width = finalBitmap.width,
                height = finalBitmap.height,
            )
        } finally {
            finalBitmap.recycle()
        }
    }

    fun resolveFile(localPath: String): File = File(context.filesDir, localPath)

    fun deleteFile(localPath: String) {
        resolveFile(localPath).delete()
    }

    fun deleteFiles(paths: Collection<String>) {
        paths.forEach { deleteFile(it) }
    }

    fun deleteAllMedia() {
        val mediaDir = File(context.filesDir, MEDIA_DIR)
        if (mediaDir.exists()) {
            mediaDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    private fun computeInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        var longest = max(width, height)
        while (longest / 2 >= maxDim) {
            sample *= 2
            longest /= 2
        }
        return sample
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleToMaxDimension(bitmap: Bitmap, maxDim: Int): Bitmap {
        val longest = max(bitmap.width, bitmap.height)
        if (longest <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / longest.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }

    companion object {
        const val MEDIA_DIR = "media"
        const val MAX_DIMENSION = 1600
        const val JPEG_QUALITY = 85
        const val MAX_ATTACHMENTS_PER_NOTE = 10
        private const val MIME_JPEG = "image/jpeg"
    }
}
