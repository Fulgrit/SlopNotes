package com.slopnotes.app.data.repository

import androidx.room.withTransaction
import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.DraftSnapshotEntity
import com.slopnotes.app.data.db.DraftSnapshotReason
import com.slopnotes.app.data.db.ExportEntity
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.db.SlopNotesDatabase
import com.slopnotes.app.data.db.categoryList
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.domain.export.ExportResult
import com.slopnotes.app.domain.export.ExportShareManager
import com.slopnotes.app.domain.export.ExportStrings
import com.slopnotes.app.domain.export.MarkdownExportGenerator
import com.slopnotes.app.domain.export.NoteContentHash
import com.slopnotes.app.domain.media.MediaStorageManager
import com.slopnotes.app.domain.media.StoredMedia
import com.slopnotes.app.domain.reminder.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Result of a committed export: the generated file content plus its metadata. */
data class ExportCommit(
    val result: ExportResult,
    val exportNumber: Int,
    val createdAt: Long,
) {
    val fileName: String get() = MarkdownExportGenerator.fileName(exportNumber, createdAt)
    val zipFileName: String get() = MarkdownExportGenerator.zipFileName(exportNumber, createdAt)
}

class NotesRepository(
    private val db: SlopNotesDatabase,
    private val mediaManager: MediaStorageManager,
    private val preferences: UserPreferences? = null,
    private val exportShareManager: ExportShareManager? = null,
    private val reminderScheduler: ReminderScheduler? = null,
    private val clock: () -> Long = System::currentTimeMillis,
    private val onDataChanged: () -> Unit = {},
) {
    private val noteDao = db.noteDao()
    private val exportDao = db.exportDao()
    private val attachmentDao = db.attachmentDao()
    private val draftSnapshotDao = db.draftSnapshotDao()
    private val linkPreviewDao = db.linkPreviewDao()

    val notes: Flow<List<NoteEntity>> = noteDao.observeActive()
    val deletedNotes: Flow<List<NoteEntity>> = noteDao.observeDeleted()
    val exports: Flow<List<ExportEntity>> = exportDao.observeAll()
    val attachments: Flow<List<AttachmentEntity>> = attachmentDao.observeAll()
    val draftSnapshots: Flow<List<DraftSnapshotEntity>> = draftSnapshotDao.observeAll()

    suspend fun addNote(
        text: String,
        replyToId: Long?,
        attachments: List<StoredMedia> = emptyList(),
        categories: List<String> = emptyList(),
        reminderAt: Long? = null,
    ): Long {
        val now = clock()
        val encodedCategories = if (categories.isEmpty()) "" else CategoryCodec.encode(categories)
        val insertedId = db.withTransaction {
            val noteId = noteDao.insert(
                NoteEntity(
                    text = text.trim(),
                    replyToId = replyToId,
                    createdAt = now,
                    updatedAt = now,
                    categories = encodedCategories,
                    reminderAt = reminderAt,
                    reminderDismissed = false,
                ),
            )
            if (attachments.isNotEmpty()) {
                val entities = attachments.mapIndexed { index, media ->
                    AttachmentEntity(
                        noteId = noteId,
                        localPath = media.localPath,
                        mimeType = media.mimeType,
                        width = media.width,
                        height = media.height,
                        sortOrder = index,
                        createdAt = now,
                        type = media.type,
                        displayName = media.displayName,
                        fileSizeBytes = media.fileSizeBytes,
                        durationMs = media.durationMs,
                        thumbnailPath = media.thumbnailPath,
                    )
                }
                attachmentDao.insertAll(entities)
            }
            noteId
        }
        if (reminderAt != null) {
            reminderScheduler?.schedule(insertedId, reminderAt)
        }
        onDataChanged()
        return insertedId
    }

    /**
     * Edits a note's text and/or attachment set.
     * On an `EXPORTED` note a content change transitions it to `MODIFIED`; on a `MODIFIED` note,
     * reverting back to the last exported content hash automatically restores `EXPORTED`.
     */
    suspend fun editNote(
        id: Long,
        text: String,
        keepAttachmentIds: List<Long>? = null,
        newAttachments: List<StoredMedia> = emptyList(),
    ) {
        val removedAttachments = mutableListOf<AttachmentEntity>()
        db.withTransaction {
            val note = noteDao.getById(id) ?: return@withTransaction
            val now = clock()
            val trimmed = text.trim()

            var attachmentsChanged = false
            val finalAttachmentPaths: List<String>
            if (keepAttachmentIds != null || newAttachments.isNotEmpty()) {
                val existing = attachmentDao.getForNote(id)
                val keepSet = keepAttachmentIds?.toSet() ?: existing.mapTo(HashSet()) { it.id }
                val toDelete = existing.filter { it.id !in keepSet }
                if (toDelete.isNotEmpty()) {
                    attachmentsChanged = true
                    removedAttachments += toDelete
                    attachmentDao.deleteByIds(toDelete.map { it.id })
                }
                val kept = existing.filter { it.id in keepSet }
                kept.forEachIndexed { index, att ->
                    if (att.sortOrder != index) {
                        attachmentDao.updateSortOrder(att.id, index)
                        attachmentsChanged = true
                    }
                }
                if (newAttachments.isNotEmpty()) {
                    attachmentsChanged = true
                    val startOrder = kept.size
                    val entities = newAttachments.mapIndexed { idx, media ->
                        AttachmentEntity(
                            noteId = id,
                            localPath = media.localPath,
                            mimeType = media.mimeType,
                            width = media.width,
                            height = media.height,
                            sortOrder = startOrder + idx,
                            createdAt = now,
                            type = media.type,
                            displayName = media.displayName,
                            fileSizeBytes = media.fileSizeBytes,
                            durationMs = media.durationMs,
                            thumbnailPath = media.thumbnailPath,
                        )
                    }
                    attachmentDao.insertAll(entities)
                }
                finalAttachmentPaths = kept.map { it.localPath } + newAttachments.map { it.localPath }
            } else {
                finalAttachmentPaths = attachmentDao.getForNote(id).map { it.localPath }
            }

            if (trimmed != note.text || attachmentsChanged) {
                val newHash = NoteContentHash.compute(trimmed, note.categories, finalAttachmentPaths)
                val newStatus = NoteContentHash.resolveStatusAfterEdit(note.status, note.exportedHash, newHash)
                noteDao.update(note.copy(text = trimmed, status = newStatus, updatedAt = now))
            }
        }
        if (removedAttachments.isNotEmpty()) {
            mediaManager.deleteAttachmentFiles(removedAttachments)
        }
        onDataChanged()
    }

    /** Updates text directly (used for checklist checkbox toggles), auto-reverting MODIFIED -> EXPORTED when matching. */
    suspend fun toggleChecklistLine(id: Long, updatedText: String) {
        var changed = false
        db.withTransaction {
            val note = noteDao.getById(id) ?: return@withTransaction
            if (updatedText == note.text) return@withTransaction
            val attachmentPaths = attachmentDao.getForNote(id).map { it.localPath }
            val newHash = NoteContentHash.compute(updatedText, note.categories, attachmentPaths)
            val newStatus = NoteContentHash.resolveStatusAfterEdit(note.status, note.exportedHash, newHash)
            noteDao.update(note.copy(text = updatedText, status = newStatus, updatedAt = clock()))
            changed = true
        }
        if (changed) onDataChanged()
    }

    /**
     * Assigns [categories] to a note. A change on an `EXPORTED` note makes it `MODIFIED`;
     * reverting back to the exported content hash restores `EXPORTED`.
     */
    suspend fun setCategories(id: Long, categories: List<String>) {
        setCategoriesForNotes(listOf(id), categories)
    }

    suspend fun setCategoriesForNotes(ids: List<Long>, categories: List<String>) {
        if (ids.isEmpty()) return
        val encoded = CategoryCodec.encode(categories)
        val newSet = CategoryCodec.decode(encoded).toSet()
        var changed = false
        db.withTransaction {
            val now = clock()
            val notes = noteDao.getByIds(ids)
            val attachmentsByNote = attachmentDao.getForNotes(ids).groupBy { it.noteId }
            for (note in notes) {
                if (note.categoryList.toSet() == newSet) continue
                val paths = attachmentsByNote[note.id].orEmpty().map { it.localPath }
                val newHash = NoteContentHash.compute(note.text, encoded, paths)
                val newStatus = NoteContentHash.resolveStatusAfterEdit(note.status, note.exportedHash, newHash)
                noteDao.update(note.copy(categories = encoded, status = newStatus, updatedAt = now))
                changed = true
            }
        }
        if (changed) onDataChanged()
    }

    suspend fun setPinned(id: Long, isPinned: Boolean) {
        noteDao.setPinned(id, isPinned)
    }

    /** Toggles `SKIPPED` <-> `NEW`. */
    suspend fun toggleSkipped(id: Long) {
        val note = noteDao.getById(id) ?: return
        val newStatus = if (note.status == NoteStatus.SKIPPED) NoteStatus.NEW else NoteStatus.SKIPPED
        noteDao.setStatus(id, newStatus)
        onDataChanged()
    }

    suspend fun setSkippedForNotes(ids: List<Long>, skip: Boolean) {
        if (ids.isEmpty()) return
        val targetStatus = if (skip) NoteStatus.SKIPPED else NoteStatus.NEW
        var changed = false
        db.withTransaction {
            for (note in noteDao.getByIds(ids)) {
                if (skip && note.status != NoteStatus.SKIPPED) {
                    noteDao.setStatus(note.id, targetStatus)
                    changed = true
                } else if (!skip && note.status == NoteStatus.SKIPPED) {
                    noteDao.setStatus(note.id, targetStatus)
                    changed = true
                }
            }
        }
        if (changed) onDataChanged()
    }

    suspend fun setReminder(id: Long, reminderAt: Long?) {
        noteDao.setReminder(id, reminderAt, dismissed = false)
        if (reminderAt != null) {
            reminderScheduler?.schedule(id, reminderAt)
        } else {
            reminderScheduler?.cancel(id)
        }
    }

    suspend fun dismissReminder(id: Long) {
        noteDao.setReminder(id, reminderAt = null, dismissed = true)
        reminderScheduler?.cancel(id)
    }

    suspend fun snoozeReminder(id: Long, newTriggerAt: Long) {
        noteDao.setReminder(id, reminderAt = newTriggerAt, dismissed = false)
        reminderScheduler?.cancel(id)
        reminderScheduler?.schedule(id, newTriggerAt)
    }

    /** Soft-deletes a note (moves to Trash and unpins). */
    suspend fun softDeleteNote(id: Long) {
        noteDao.softDelete(id, clock())
        reminderScheduler?.cancel(id)
        onDataChanged()
    }

    suspend fun softDeleteNotes(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            noteDao.softDeleteByIds(ids, clock())
            ids.forEach { reminderScheduler?.cancel(it) }
            onDataChanged()
        }
    }

    suspend fun restoreNotes(ids: List<Long>) {
        if (ids.isNotEmpty()) {
            noteDao.restoreByIds(ids)
            val restored = noteDao.getByIds(ids)
            reminderScheduler?.rescheduleAll(restored, clock())
            onDataChanged()
        }
    }

    suspend fun restoreNote(id: Long) {
        noteDao.restore(id)
        noteDao.getById(id)?.let { reminderScheduler?.rescheduleAll(listOf(it), clock()) }
        onDataChanged()
    }

    suspend fun permanentlyDeleteNote(id: Long) {
        val attachments = db.withTransaction {
            val atts = attachmentDao.getForNote(id)
            noteDao.deleteById(id)
            atts
        }
        reminderScheduler?.cancel(id)
        mediaManager.deleteAttachmentFiles(attachments)
        onDataChanged()
    }

    suspend fun emptyTrash() {
        val (deletedIds, attachments) = db.withTransaction {
            val deleted = noteDao.getDeleted()
            if (deleted.isEmpty()) return@withTransaction emptyList<Long>() to emptyList()
            val ids = deleted.map { it.id }
            val atts = attachmentDao.getForNotes(ids)
            noteDao.deleteByIds(ids)
            ids to atts
        }
        deletedIds.forEach { reminderScheduler?.cancel(it) }
        mediaManager.deleteAttachmentFiles(attachments)
        onDataChanged()
    }

    suspend fun purgeExpiredTrash(retentionDays: Int = TRASH_RETENTION_DAYS) {
        val cutoff = clock() - TimeUnit.DAYS.toMillis(retentionDays.toLong())
        val (expiredIds, attachments) = db.withTransaction {
            val expired = noteDao.getDeletedBefore(cutoff)
            if (expired.isEmpty()) return@withTransaction emptyList<Long>() to emptyList()
            val ids = expired.map { it.id }
            val atts = attachmentDao.getForNotes(ids)
            noteDao.deleteByIds(ids)
            ids to atts
        }
        expiredIds.forEach { reminderScheduler?.cancel(it) }
        mediaManager.deleteAttachmentFiles(attachments)
        if (attachments.isNotEmpty() || expiredIds.isNotEmpty()) onDataChanged()
    }

    suspend fun saveDraftSnapshot(text: String, reason: String) {
        val trimmed = text.trim()
        if (reason == DraftSnapshotReason.MANUAL) {
            if (trimmed.isEmpty()) return
        } else if (trimmed.length < MIN_SNAPSHOT_LENGTH) {
            return
        }
        db.withTransaction {
            val latest = draftSnapshotDao.getLatest()
            if (latest?.text?.trim() == trimmed) return@withTransaction
            draftSnapshotDao.insert(
                DraftSnapshotEntity(
                    text = text,
                    savedAt = clock(),
                    reason = reason,
                ),
            )
            draftSnapshotDao.trimToLimit(MAX_DRAFT_SNAPSHOTS)
        }
    }

    suspend fun deleteDraftSnapshot(id: Long) {
        draftSnapshotDao.deleteById(id)
    }

    suspend fun clearDraftSnapshots() {
        draftSnapshotDao.deleteAll()
    }

    /**
     * Generates the export and, when [markAsExported] is true, records it and marks exported notes `EXPORTED`
     * inside one transaction. [beforeCommit] runs inside the transaction; if it throws, nothing is recorded.
     * When [explicitNoteIds] is provided, exports exactly those active notes instead of the delta query.
     */
    suspend fun commitExport(
        tagFilter: String?,
        categories: List<String>,
        strings: ExportStrings,
        zone: ZoneId = ZoneId.systemDefault(),
        explicitNoteIds: Set<Long>? = null,
        markAsExported: Boolean = true,
        beforeCommit: suspend (ExportCommit) -> Unit = {},
    ): ExportCommit? {
        val commit = db.withTransaction {
            val now = clock()
            val number = exportDao.getMaxNumber() + 1
            val activeNotes = noteDao.getActive()
            val explicit = explicitNoteIds?.let { ids -> activeNotes.filter { it.id in ids } }
            val attachmentsByNote = attachmentDao.getAll().groupBy { it.noteId }
            val linkTitles = linkPreviewDao.getAll().associate { it.url to it.title }

            val result = MarkdownExportGenerator.generate(
                allNotes = activeNotes,
                tagFilter = tagFilter,
                exportNumber = number,
                exportTimeMillis = now,
                categories = categories,
                strings = strings,
                zone = zone,
                explicitNotes = explicit,
                attachmentsByNote = attachmentsByNote,
                linkTitles = linkTitles,
            )
            if (result.notes.isEmpty()) {
                null
            } else {
                val built = ExportCommit(result, number, now)
                // A failure here (e.g. file write) aborts the transaction, leaving notes untouched.
                beforeCommit(built)
                if (markAsExported) {
                    val exportId = exportDao.insert(
                        ExportEntity(
                            exportNumber = number,
                            createdAt = now,
                            notesCount = result.notes.size,
                            rollbackSnapshot = result.rollbackSnapshot,
                        ),
                    )
                    result.notes.forEach { note ->
                        val paths = attachmentsByNote[note.id].orEmpty().map { it.localPath }
                        val hash = NoteContentHash.compute(note.text, note.categories, paths)
                        noteDao.setStatusExportAndHash(note.id, NoteStatus.EXPORTED, exportId, hash)
                    }
                }
                built
            }
        }
        if (commit != null && markAsExported) onDataChanged()
        return commit
    }

    /** Restores the statuses and exported hashes saved in the export snapshot and removes the export record. */
    suspend fun rollbackExport(exportId: Long) {
        var rolledBack = false
        db.withTransaction {
            val export = exportDao.getLatest()?.takeIf { it.id == exportId } ?: return@withTransaction
            val entries = MarkdownExportGenerator.parseSnapshotEntries(export.rollbackSnapshot)
            val existing = noteDao.getByIds(entries.map { it.noteId }).associateBy { it.id }
            entries.forEach { entry ->
                // Only notes still linked to this export; others were touched later.
                if (existing[entry.noteId]?.exportId == exportId) {
                    val restoredHash = if (entry.status == NoteStatus.NEW) null else entry.previousExportedHash
                    noteDao.setStatusExportAndHash(entry.noteId, entry.status, null, restoredHash)
                }
            }
            exportDao.deleteById(exportId)
            rolledBack = true
        }
        if (rolledBack) onDataChanged()
    }

    /**
     * Permanently deletes all notes (including trash), attachments, exports, draft snapshots,
     * link previews, local media/export files, and the current unsent draft.
     * User settings (theme, alignment, categories) are preserved.
     */
    suspend fun clearAllData() {
        val allIds = db.noteDao().getAll().map { it.id }
        allIds.forEach { reminderScheduler?.cancel(it) }
        db.withTransaction {
            attachmentDao.deleteAll()
            noteDao.deleteAll()
            exportDao.deleteAll()
            draftSnapshotDao.deleteAll()
            linkPreviewDao.deleteAll()
            runCatching {
                db.openHelper.writableDatabase.execSQL(
                    "DELETE FROM sqlite_sequence WHERE name IN ('notes', 'exports', 'attachments', 'draft_snapshots')",
                )
            }
        }
        withContext(Dispatchers.IO) {
            mediaManager.deleteAllMedia()
            exportShareManager?.cleanExportsDir()
        }
        preferences?.setDraft("")
        onDataChanged()
    }

    companion object {
        const val TRASH_RETENTION_DAYS = 30
        const val MIN_SNAPSHOT_LENGTH = 20
        const val MAX_DRAFT_SNAPSHOTS = 50
    }
}
