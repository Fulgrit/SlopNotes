package com.slopnotes.app.domain.media

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.AttachmentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

data class StoredMedia(
    val localPath: String,
    val mimeType: String,
    val width: Int = 0,
    val height: Int = 0,
    val type: AttachmentType = AttachmentType.IMAGE,
    val displayName: String = "",
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val thumbnailPath: String? = null,
)

/**
 * Manages internal storage for images (`filesDir/media/`), audio, video, thumbnails, and arbitrary files
 * (`filesDir/attachments/...`), plus safe `FileProvider` launching and cleanup.
 */
class MediaStorageManager(private val context: Context) {

    suspend fun importImage(uri: Uri): StoredMedia? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val originalName = queryDisplayName(uri)
        val orientation = runCatching {
            resolver.openInputStream(uri)?.use { stream ->
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL,
                )
            }
        }.getOrNull() ?: ExifInterface.ORIENTATION_NORMAL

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
                type = AttachmentType.IMAGE,
                displayName = originalName ?: fileName,
                fileSizeBytes = outFile.length(),
            )
        } finally {
            finalBitmap.recycle()
        }
    }

    suspend fun importVideo(uri: Uri): StoredMedia? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val originalName = queryDisplayName(uri)
        val mimeType = resolveMimeType(uri, originalName, "video/mp4")
        val ext = resolveExtension(originalName, mimeType, "mp4")
        val videoDir = File(context.filesDir, VIDEO_DIR).apply { mkdirs() }
        val fileName = "vid_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
        val outFile = File(videoDir, fileName)

        if (!copyUriToFile(resolver, uri, outFile)) {
            outFile.delete()
            return@withContext null
        }

        var durationMs = 0L
        var width = 0
        var height = 0
        var thumbnailPath: String? = null

        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(outFile.absolutePath)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0
            height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull()?.coerceAtLeast(0) ?: 0

            val frame: Bitmap? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching {
                    retriever.getScaledFrameAtTime(
                        0L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                        THUMB_MAX_DIMENSION,
                        THUMB_MAX_DIMENSION,
                    )
                }.getOrNull() ?: runCatching { retriever.getFrameAtTime(0L) }.getOrNull()
            } else {
                runCatching { retriever.getFrameAtTime(0L) }.getOrNull()
            }
            if (frame != null) {
                val scaled = scaleToMaxDimension(frame, THUMB_MAX_DIMENSION)
                if (scaled !== frame) frame.recycle()
                try {
                    val thumbsDir = File(context.filesDir, THUMBS_DIR).apply { mkdirs() }
                    val thumbName = "thumb_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.jpg"
                    val thumbFile = File(thumbsDir, thumbName)
                    FileOutputStream(thumbFile).use { out ->
                        if (scaled.compress(Bitmap.CompressFormat.JPEG, THUMB_JPEG_QUALITY, out)) {
                            thumbnailPath = "$THUMBS_DIR/$thumbName"
                        } else {
                            thumbFile.delete()
                        }
                    }
                } finally {
                    scaled.recycle()
                }
            }
        } catch (_: Exception) {
            // Keep copied video even if thumbnail/metadata extraction fails.
        } finally {
            runCatching { retriever.release() }
        }

        StoredMedia(
            localPath = "$VIDEO_DIR/$fileName",
            mimeType = mimeType,
            width = width,
            height = height,
            type = AttachmentType.VIDEO,
            displayName = originalName ?: fileName,
            fileSizeBytes = outFile.length(),
            durationMs = durationMs,
            thumbnailPath = thumbnailPath,
        )
    }

    suspend fun importAudio(uri: Uri): StoredMedia? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val originalName = queryDisplayName(uri)
        val mimeType = resolveMimeType(uri, originalName, "audio/mp4")
        val ext = resolveExtension(originalName, mimeType, "m4a")
        val audioDir = File(context.filesDir, AUDIO_DIR).apply { mkdirs() }
        val fileName = "aud_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
        val outFile = File(audioDir, fileName)

        if (!copyUriToFile(resolver, uri, outFile)) {
            outFile.delete()
            return@withContext null
        }

        val durationMs = extractDurationMs(outFile)
        StoredMedia(
            localPath = "$AUDIO_DIR/$fileName",
            mimeType = mimeType,
            type = AttachmentType.AUDIO,
            displayName = originalName ?: fileName,
            fileSizeBytes = outFile.length(),
            durationMs = durationMs,
        )
    }

    suspend fun importFile(uri: Uri): StoredMedia? = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val originalName = queryDisplayName(uri)
        val mimeType = resolveMimeType(uri, originalName, "application/octet-stream")
        val ext = resolveExtension(originalName, mimeType, "bin")
        val filesDir = File(context.filesDir, FILES_DIR).apply { mkdirs() }
        val fileName = "file_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.$ext"
        val outFile = File(filesDir, fileName)

        if (!copyUriToFile(resolver, uri, outFile)) {
            outFile.delete()
            return@withContext null
        }

        StoredMedia(
            localPath = "$FILES_DIR/$fileName",
            mimeType = mimeType,
            type = AttachmentType.FILE,
            displayName = originalName ?: fileName,
            fileSizeBytes = outFile.length(),
        )
    }

    suspend fun importByUri(uri: Uri, hintMimeType: String? = null): StoredMedia? {
        val detectedMime = context.contentResolver.getType(uri)
            ?.takeIf { it.isNotBlank() }
            ?: hintMimeType?.takeIf { it.isNotBlank() && it != "*/*" }
            ?: run {
                val name = withContext(Dispatchers.IO) { queryDisplayName(uri) }
                guessMimeFromName(name)
            }
            ?: ""
        val lower = detectedMime.lowercase(Locale.ROOT)
        return when {
            lower.startsWith("image/") -> importImage(uri) ?: importFile(uri)
            lower.startsWith("video/") -> importVideo(uri)
            lower.startsWith("audio/") -> importAudio(uri)
            else -> importFile(uri)
        }
    }

    fun createVoiceRecordingFile(): File {
        val audioDir = File(context.filesDir, AUDIO_DIR).apply { mkdirs() }
        val fileName = "voice_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}.m4a"
        return File(audioDir, fileName)
    }

    fun relativePathFor(file: File): String {
        val rootPath = context.filesDir.canonicalPath.trimEnd(File.separatorChar) + File.separatorChar
        val filePath = file.canonicalPath
        return if (filePath.startsWith(rootPath)) {
            filePath.removePrefix(rootPath).replace(File.separatorChar, '/')
        } else {
            "$AUDIO_DIR/${file.name}"
        }
    }

    fun extractDurationMs(file: File): Long {
        if (!file.exists() || file.length() <= 0L) return 0L
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
        } catch (_: Exception) {
            0L
        } finally {
            runCatching { retriever.release() }
        }
    }

    fun resolveFile(localPath: String): File = File(context.filesDir, localPath)

    fun deleteFile(localPath: String) {
        if (localPath.isNotBlank()) resolveFile(localPath).delete()
    }

    fun deleteFiles(paths: Collection<String>) {
        paths.forEach { deleteFile(it) }
    }

    fun deleteAttachmentFiles(attachments: Collection<AttachmentEntity>) {
        attachments.forEach { att ->
            deleteFile(att.localPath)
            att.thumbnailPath?.let(::deleteFile)
        }
    }

    fun deletePendingFiles(items: Collection<StoredMedia>) {
        items.forEach { item ->
            deleteFile(item.localPath)
            item.thumbnailPath?.let(::deleteFile)
        }
    }

    fun deleteAllMedia() {
        val mediaDir = File(context.filesDir, MEDIA_DIR)
        if (mediaDir.exists()) {
            mediaDir.listFiles()?.forEach { it.deleteRecursively() }
        }
        val attachmentsDir = File(context.filesDir, ATTACHMENTS_DIR)
        if (attachmentsDir.exists()) {
            attachmentsDir.listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    /** Opens a stored attachment via `FileProvider` and `ACTION_VIEW`. Returns `false` if no app handles it. */
    fun openAttachmentExternally(context: Context, attachment: AttachmentEntity): Boolean {
        val file = resolveFile(attachment.localPath)
        if (!file.exists()) return false
        return try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            val mime = attachment.mimeType.ifBlank { "*/*" }
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, mime)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                if (context !is android.app.Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    private fun copyUriToFile(
        resolver: android.content.ContentResolver,
        uri: Uri,
        destination: File,
    ): Boolean = try {
        val input = resolver.openInputStream(uri) ?: return false
        input.use { stream ->
            FileOutputStream(destination).use { out ->
                stream.copyTo(out)
            }
        }
        destination.exists() && destination.length() > 0L
    } catch (_: Exception) {
        false
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) cursor.getString(idx)?.trim()?.takeIf { it.isNotEmpty() } else null
            } else {
                null
            }
        }
    }.getOrNull()

    private fun resolveMimeType(uri: Uri, displayName: String?, fallback: String): String {
        val fromResolver = context.contentResolver.getType(uri)?.takeIf { it.isNotBlank() && it != "*/*" }
        if (fromResolver != null) return fromResolver
        return guessMimeFromName(displayName) ?: fallback
    }

    private fun guessMimeFromName(name: String?): String? {
        val ext = name?.substringAfterLast('.', "")?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
            ?: return null
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
    }

    private fun resolveExtension(displayName: String?, mimeType: String, fallback: String): String {
        val fromName = displayName?.substringAfterLast('.', "")
            ?.lowercase(Locale.ROOT)
            ?.filter { it.isLetterOrDigit() }
            ?.takeIf { it.isNotEmpty() && it.length <= 10 }
        if (fromName != null) return fromName
        val fromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
            ?.lowercase(Locale.ROOT)
            ?.filter { it.isLetterOrDigit() }
            ?.takeIf { it.isNotEmpty() }
        return fromMime ?: fallback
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
        const val ATTACHMENTS_DIR = "attachments"
        const val AUDIO_DIR = "attachments/audio"
        const val VIDEO_DIR = "attachments/video"
        const val FILES_DIR = "attachments/files"
        const val THUMBS_DIR = "attachments/thumbs"
        val ATTACHMENT_SUBDIRS: Set<String> = setOf("audio", "video", "files", "thumbs")

        const val MAX_DIMENSION = 1600
        const val JPEG_QUALITY = 85
        const val THUMB_MAX_DIMENSION = 480
        const val THUMB_JPEG_QUALITY = 80
        const val MAX_ATTACHMENTS_PER_NOTE = 10
        private const val MIME_JPEG = "image/jpeg"

        /** Formats milliseconds as `M:SS` or `H:MM:SS` (e.g. `0:42`, `1:05:12`). */
        fun formatDuration(durationMs: Long): String {
            val totalSeconds = (durationMs.coerceAtLeast(0L) / 1000L)
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0L) {
                String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
            }
        }

        /** Formats a byte count in human-readable units (B / KB / MB / GB). */
        fun formatFileSize(bytes: Long): String {
            val safe = bytes.coerceAtLeast(0L)
            return when {
                safe < 1024L -> "$safe B"
                safe < 1024L * 1024L -> String.format(Locale.ROOT, "%.1f KB", safe / 1024.0)
                safe < 1024L * 1024L * 1024L -> String.format(Locale.ROOT, "%.1f MB", safe / (1024.0 * 1024.0))
                else -> String.format(Locale.ROOT, "%.2f GB", safe / (1024.0 * 1024.0 * 1024.0))
            }
        }
    }
}
