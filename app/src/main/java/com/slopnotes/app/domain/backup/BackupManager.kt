package com.slopnotes.app.domain.backup

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import com.slopnotes.app.data.db.SlopNotesDatabase
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.domain.export.ExportShareManager
import com.slopnotes.app.domain.media.MediaStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Creates and restores complete local `.zip` backups containing Room tables, DataStore preferences
 * (excluding app lock state), and `filesDir/media/` attachments via Storage Access Framework.
 */
class BackupManager(
    private val context: Context,
    private val db: SlopNotesDatabase,
    private val preferences: UserPreferences,
    private val mediaManager: MediaStorageManager,
    private val exportShareManager: ExportShareManager,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    suspend fun createBackup(outputUri: Uri) = withContext(Dispatchers.IO) {
        val data = db.withTransaction {
            BackupData(
                notes = db.noteDao().getAll(),
                attachments = db.attachmentDao().getAll(),
                exports = db.exportDao().getAll(),
                draftSnapshots = db.draftSnapshotDao().getAll(),
                linkPreviews = db.linkPreviewDao().getAll(),
                preferences = preferences.readBackupPreferences(),
            )
        }
        val mediaDir = File(context.filesDir, MediaStorageManager.MEDIA_DIR)
        val mediaFiles = mediaDir.listFiles()?.filter { it.isFile }.orEmpty()
        val manifest = BackupManifest(
            formatVersion = BackupSerializer.FORMAT_VERSION,
            dbSchemaVersion = BackupSerializer.DB_SCHEMA_VERSION,
            createdAt = clock(),
            notesCount = data.notes.size,
            attachmentsCount = data.attachments.size,
            exportsCount = data.exports.size,
            draftsCount = data.draftSnapshots.size,
        )

        val outStream = context.contentResolver.openOutputStream(outputUri)
            ?: throw IllegalStateException("Cannot open backup output stream")
        ZipOutputStream(outStream).use { zos ->
            zos.putNextEntry(ZipEntry(BackupSerializer.MANIFEST_ENTRY))
            zos.write(BackupSerializer.encodeManifest(manifest).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry(BackupSerializer.DATA_ENTRY))
            zos.write(BackupSerializer.encodeData(data).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            for (file in mediaFiles) {
                zos.putNextEntry(ZipEntry("${BackupSerializer.MEDIA_PREFIX}${file.name}"))
                file.inputStream().use { input -> input.copyTo(zos) }
                zos.closeEntry()
            }
        }
    }

    /** Reads and validates `backup_manifest.json` and checks every zip entry against Zip Slip. */
    suspend fun inspectBackup(inputUri: Uri): BackupManifest = withContext(Dispatchers.IO) {
        val validationRoot = File(context.cacheDir, "backup_validate")
        var manifestJson: String? = null
        var hasDataEntry = false

        val inStream = context.contentResolver.openInputStream(inputUri)
            ?: throw IllegalArgumentException("Cannot open backup input stream")
        ZipInputStream(inStream).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                val name = entry.name
                if (!entry.isDirectory) {
                    BackupSerializer.validateZipEntryPath(name, validationRoot)
                    when (name) {
                        BackupSerializer.MANIFEST_ENTRY -> manifestJson = readEntryUtf8(zis)
                        BackupSerializer.DATA_ENTRY -> hasDataEntry = true
                    }
                }
                zis.closeEntry()
            }
        }
        val rawManifest = manifestJson ?: throw IllegalArgumentException("Missing backup manifest")
        if (!hasDataEntry) throw IllegalArgumentException("Missing backup data")
        BackupSerializer.decodeManifest(rawManifest)
    }

    /**
     * Safely restores all tables, preferences, and media files from [inputUri]:
     * 1. Extracts media into a staging directory with Zip Slip validation.
     * 2. Replaces all Room tables inside a single transaction (preserving IDs and `sqlite_sequence`).
     * 3. Replaces `filesDir/media/` and applies backed-up preferences (excluding app lock).
     */
    suspend fun restoreBackup(inputUri: Uri) = withContext(Dispatchers.IO) {
        val stagingDir = File(context.cacheDir, "restore_stage_${clock()}").apply { mkdirs() }
        try {
            var manifestJson: String? = null
            var dataJson: String? = null

            val inStream = context.contentResolver.openInputStream(inputUri)
                ?: throw IllegalArgumentException("Cannot open backup input stream")
            ZipInputStream(inStream).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name
                    if (!entry.isDirectory) {
                        val safeTarget = BackupSerializer.validateZipEntryPath(name, stagingDir)
                        when {
                            name == BackupSerializer.MANIFEST_ENTRY -> manifestJson = readEntryUtf8(zis)
                            name == BackupSerializer.DATA_ENTRY -> dataJson = readEntryUtf8(zis)
                            BackupSerializer.isSafeMediaEntry(name) -> {
                                safeTarget.parentFile?.mkdirs()
                                FileOutputStream(safeTarget).use { out -> zis.copyTo(out) }
                            }
                        }
                    }
                    zis.closeEntry()
                }
            }

            val rawManifest = manifestJson ?: throw IllegalArgumentException("Missing backup manifest")
            val rawData = dataJson ?: throw IllegalArgumentException("Missing backup data")
            BackupSerializer.decodeManifest(rawManifest)
            val data = BackupSerializer.decodeData(rawData)

            db.withTransaction {
                db.attachmentDao().deleteAll()
                db.noteDao().deleteAll()
                db.exportDao().deleteAll()
                db.draftSnapshotDao().deleteAll()
                db.linkPreviewDao().deleteAll()
                runCatching {
                    db.openHelper.writableDatabase.execSQL(
                        "DELETE FROM sqlite_sequence WHERE name IN ('notes', 'exports', 'attachments', 'draft_snapshots')",
                    )
                }

                if (data.notes.isNotEmpty()) db.noteDao().insertAll(data.notes)
                val noteIds = data.notes.mapTo(HashSet()) { it.id }
                val validAttachments = data.attachments.filter { it.noteId in noteIds }
                if (validAttachments.isNotEmpty()) db.attachmentDao().insertAll(validAttachments)
                if (data.exports.isNotEmpty()) db.exportDao().insertAll(data.exports)
                if (data.draftSnapshots.isNotEmpty()) db.draftSnapshotDao().insertAll(data.draftSnapshots)
                if (data.linkPreviews.isNotEmpty()) db.linkPreviewDao().insertAll(data.linkPreviews)
            }

            mediaManager.deleteAllMedia()
            val stagedMediaDir = File(stagingDir, MediaStorageManager.MEDIA_DIR)
            if (stagedMediaDir.exists()) {
                val targetMediaDir = File(context.filesDir, MediaStorageManager.MEDIA_DIR).apply { mkdirs() }
                stagedMediaDir.listFiles()?.filter { it.isFile }?.forEach { src ->
                    src.copyTo(File(targetMediaDir, src.name), overwrite = true)
                }
            }

            exportShareManager.cleanExportsDir()
            preferences.applyBackupPreferences(data.preferences)
        } finally {
            stagingDir.deleteRecursively()
        }
    }

    private fun readEntryUtf8(zis: ZipInputStream): String {
        val baos = ByteArrayOutputStream()
        zis.copyTo(baos)
        return baos.toString(Charsets.UTF_8.name())
    }
}
