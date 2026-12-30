package com.slopnotes.app.ui.feed

import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slopnotes.app.R
import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.AttachmentType
import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.DraftSnapshotReason
import com.slopnotes.app.data.db.ExportEntity
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.db.categoryList
import com.slopnotes.app.data.prefs.BubbleAlignment
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.data.repository.NotesRepository
import com.slopnotes.app.domain.checklist.ChecklistHelper
import com.slopnotes.app.domain.export.ExportMode
import com.slopnotes.app.domain.export.ExportShareManager
import com.slopnotes.app.domain.export.MarkdownExportGenerator
import com.slopnotes.app.domain.export.TagParser
import com.slopnotes.app.domain.links.LinkTitleFetcher
import com.slopnotes.app.domain.media.MediaStorageManager
import com.slopnotes.app.domain.media.StoredMedia
import com.slopnotes.app.domain.share.SharedPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Elements of the feed in chronological order (oldest first). */
sealed interface FeedItem {
    val key: String

    data class DateHeader(val date: LocalDate) : FeedItem {
        override val key get() = "d$date"
    }

    data class Note(val note: NoteEntity, val parent: NoteEntity?) : FeedItem {
        override val key get() = "n${note.id}"
    }

    data class ExportDivider(val export: ExportEntity, val isLatest: Boolean) : FeedItem {
        override val key get() = "e${export.id}"
    }
}

data class ExportCounts(
    val newCount: Int,
    val modifiedCount: Int,
    val photoCount: Int = 0,
) {
    val total: Int get() = newCount + modifiedCount
}

data class FeedUiState(
    val items: List<FeedItem> = emptyList(),
    val hasAnyNotes: Boolean = false,
    val unexportedCount: Int = 0,
    val activeReminderCount: Int = 0,
    val tagFilter: String? = null,
    val onlyUnexported: Boolean = false,
    val onlyReminders: Boolean = false,
    val searchActive: Boolean = false,
    val searchQuery: String = "",
    /** Known tags sorted by usage frequency (desc). */
    val tagCounts: List<Pair<String, Int>> = emptyList(),
    val attachmentsByNote: Map<Long, List<AttachmentEntity>> = emptyMap(),
    val pinnedNotes: List<NoteEntity> = emptyList(),
    val selectedNoteIds: Set<Long> = emptySet(),
    val selectedPhotoCount: Int = 0,
    val replyTarget: NoteEntity? = null,
    val isEditing: Boolean = false,
    val pendingReminderAt: Long? = null,
    val exportAll: ExportCounts = ExportCounts(0, 0, 0),
    /** Counts restricted to [tagFilter]; null when no filter is active. */
    val exportTagged: ExportCounts? = null,
    val latestExportId: Long? = null,
) {
    val selectionMode: Boolean get() = selectedNoteIds.isNotEmpty()
}

sealed interface FeedEvent {
    data class Message(@param:StringRes val resId: Int, val formatArg: Int? = null) : FeedEvent
    data class Share(val intent: Intent) : FeedEvent
    data class Deleted(val noteIds: List<Long>) : FeedEvent
}

enum class ExportAction { SHARE, COPY }

private data class FilterState(
    val tagFilter: String? = null,
    val onlyUnexported: Boolean = false,
    val onlyReminders: Boolean = false,
    val searchActive: Boolean = false,
    val searchQuery: String = "",
)

private data class ComposerState(
    val replyToId: Long? = null,
    val editingId: Long? = null,
    val selectedIds: Set<Long> = emptySet(),
    val pendingReminderAt: Long? = null,
)

@OptIn(FlowPreview::class)
class FeedViewModel(
    private val repository: NotesRepository,
    private val preferences: UserPreferences,
    private val shareManager: ExportShareManager,
    private val mediaManager: MediaStorageManager,
    private val linkTitleFetcher: LinkTitleFetcher,
    private val pendingShare: MutableStateFlow<SharedPayload?>,
    private val pendingDraftInsert: MutableStateFlow<String?>,
    private val dataClearedEvents: SharedFlow<Unit>,
    private val appScope: CoroutineScope,
    private val zone: ZoneId = ZoneId.systemDefault(),
) : ViewModel() {

    /** Input field state; Compose snapshot state so edits are applied synchronously. */
    var input by mutableStateOf(TextFieldValue())
        private set

    var pendingAttachments by mutableStateOf<List<PendingAttachment>>(emptyList())
        private set

    private val filterState = MutableStateFlow(FilterState())
    private val composerState = MutableStateFlow(ComposerState())
    private var peakDraftText: String = ""
    private var stashedDraft: String? = null
    private var stashedAttachments: List<PendingAttachment> = emptyList()
    private var editingOriginalText: String? = null
    private val latestAttachmentsByNote = MutableStateFlow<Map<Long, List<AttachmentEntity>>>(emptyMap())

    private val _freshNoteId = MutableStateFlow<Long?>(null)
    val freshNoteId: StateFlow<Long?> = _freshNoteId

    private val _events = Channel<FeedEvent>(Channel.BUFFERED)
    val events: Flow<FeedEvent> = _events.receiveAsFlow()

    val bubbleAlignment: StateFlow<BubbleAlignment> = preferences.bubbleAlignment
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BubbleAlignment.RIGHT)

    val categories: StateFlow<List<String>> = preferences.categories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val uiState: StateFlow<FeedUiState> = combine(
        repository.notes,
        repository.attachments,
        repository.exports,
        filterState,
        composerState,
    ) { notes, attachments, exports, filters, composer ->
        val byNote = attachments.groupBy { it.noteId }
        latestAttachmentsByNote.value = byNote
        buildState(notes, byNote, exports, filters, composer)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FeedUiState())

    init {
        viewModelScope.launch {
            val draft = preferences.readDraft()
            if (input.text.isEmpty() && draft.isNotEmpty() && pendingShare.value == null && pendingDraftInsert.value == null) {
                input = TextFieldValue(draft, TextRange(draft.length))
                setPeakDraftFrom(draft)
            }
            snapshotFlow { input.text }
                .debounce(DRAFT_DEBOUNCE_MS)
                .collect { text -> if (composerState.value.editingId == null) preferences.setDraft(text) }
        }
        viewModelScope.launch {
            pendingShare.filterNotNull().collect { payload ->
                pendingShare.value = null
                receiveShare(payload)
            }
        }
        viewModelScope.launch {
            pendingDraftInsert.filterNotNull().collect { draftText ->
                pendingDraftInsert.value = null
                insertDraftFromHistory(draftText)
            }
        }
        viewModelScope.launch {
            dataClearedEvents.collect {
                resetAllTransientState()
            }
        }
    }

    private fun resetAllTransientState() {
        input = TextFieldValue()
        pendingAttachments = emptyList()
        peakDraftText = ""
        stashedDraft = null
        stashedAttachments = emptyList()
        editingOriginalText = null
        composerState.value = ComposerState()
        filterState.value = FilterState()
    }

    private fun setPeakDraftFrom(text: String) {
        peakDraftText = if (text.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH) text else ""
    }

    private fun trackPeakDraft(oldText: String, newText: String) {
        if (composerState.value.editingId != null) return
        if (newText.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH &&
            (newText.length >= oldText.length || peakDraftText.isEmpty())
        ) {
            peakDraftText = newText
        }
    }

    // region input & checklists

    fun onInputChange(value: TextFieldValue) {
        val oldText = input.text
        val checklistEdit = ChecklistHelper.handleInputChange(
            oldText = oldText,
            oldCursor = input.selection.end,
            newText = value.text,
            newCursor = value.selection.end,
        )
        val nextValue = if (checklistEdit != null) {
            TextFieldValue(checklistEdit.text, TextRange(checklistEdit.cursor))
        } else {
            value
        }

        if (composerState.value.editingId == null) {
            if (nextValue.text.isBlank()) {
                val snapshot = peakDraftText.takeIf { it.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH }
                    ?: oldText.takeIf { it.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH }
                if (snapshot != null) {
                    viewModelScope.launch {
                        repository.saveDraftSnapshot(snapshot, DraftSnapshotReason.CLEARED)
                    }
                }
                peakDraftText = ""
            } else {
                trackPeakDraft(oldText, nextValue.text)
            }
        }

        input = nextValue
    }

    fun toggleChecklist() {
        val oldText = input.text
        val edit = ChecklistHelper.toggleChecklistOnCurrentLine(oldText, input.selection.end)
        input = TextFieldValue(edit.text, TextRange(edit.cursor))
        trackPeakDraft(oldText, edit.text)
    }

    fun toggleChecklistLine(note: NoteEntity, lineIndex: Int) {
        val updated = ChecklistHelper.toggleLineCheckbox(note.text, lineIndex)
        if (updated == note.text) return
        viewModelScope.launch { repository.toggleChecklistLine(note.id, updated) }
    }

    fun insertAtCursor(snippet: String) {
        val value = input
        val start = value.selection.min
        val end = value.selection.max
        val newText = value.text.replaceRange(start, end, snippet)
        input = TextFieldValue(newText, TextRange(start + snippet.length))
        trackPeakDraft(value.text, newText)
    }

    fun applyTagSuggestion(tag: String) {
        val value = input
        val (newText, cursor) = TagParser.applySuggestion(value.text, value.selection.end, tag) ?: return
        input = TextFieldValue(newText, TextRange(cursor))
        trackPeakDraft(value.text, newText)
    }

    fun saveDraftManually() {
        val text = input.text
        if (text.isBlank()) return
        val unsaved = mutableListOf<String>()
        if (composerState.value.editingId != null) {
            unsaved += pendingAttachments.filter { it.existingId == null }.map { it.localPath }
            unsaved += stashedAttachments.filter { it.existingId == null }.map { it.localPath }
            editingOriginalText = null
            stashedDraft = null
            stashedAttachments = emptyList()
            composerState.value = composerState.value.copy(editingId = null)
        } else {
            unsaved += pendingAttachments.filter { it.existingId == null }.map { it.localPath }
        }
        input = TextFieldValue()
        pendingAttachments = emptyList()
        peakDraftText = ""
        viewModelScope.launch {
            if (unsaved.isNotEmpty()) mediaManager.deleteFiles(unsaved)
            repository.saveDraftSnapshot(text, DraftSnapshotReason.MANUAL)
            preferences.setDraft("")
            _events.send(FeedEvent.Message(R.string.draft_saved_manual))
        }
    }

    fun addPhotos(uris: List<Uri>) {
        addAttachments(uris, forceType = AttachmentType.IMAGE)
    }

    fun addVideos(uris: List<Uri>) {
        addAttachments(uris, forceType = AttachmentType.VIDEO)
    }

    fun addFiles(uris: List<Uri>) {
        addAttachments(uris, forceType = null)
    }

    fun addVoiceRecording(media: StoredMedia) {
        val remaining = (MediaStorageManager.MAX_ATTACHMENTS_PER_NOTE - pendingAttachments.size).coerceAtLeast(0)
        if (remaining <= 0) {
            viewModelScope.launch {
                mediaManager.deletePendingFiles(listOf(media))
                _events.send(
                    FeedEvent.Message(
                        R.string.photo_limit_reached,
                        MediaStorageManager.MAX_ATTACHMENTS_PER_NOTE,
                    ),
                )
            }
            return
        }
        val item = media.toPending()
        val isQuickVoiceSend = composerState.value.editingId == null &&
            input.text.isBlank() &&
            pendingAttachments.isEmpty()
        pendingAttachments = pendingAttachments + item
        if (isQuickVoiceSend) {
            send()
        }
    }

    private fun addAttachments(uris: List<Uri>, forceType: AttachmentType?, hintMimeType: String? = null) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            val remaining = (MediaStorageManager.MAX_ATTACHMENTS_PER_NOTE - pendingAttachments.size).coerceAtLeast(0)
            if (remaining == 0 || uris.size > remaining) {
                _events.send(
                    FeedEvent.Message(
                        R.string.photo_limit_reached,
                        MediaStorageManager.MAX_ATTACHMENTS_PER_NOTE,
                    ),
                )
            }
            val toImport = uris.take(remaining)
            val imported = toImport.mapNotNull { uri ->
                val stored = when (forceType) {
                    AttachmentType.IMAGE -> mediaManager.importImage(uri)
                    AttachmentType.VIDEO -> mediaManager.importVideo(uri)
                    AttachmentType.AUDIO -> mediaManager.importAudio(uri)
                    AttachmentType.FILE -> mediaManager.importFile(uri)
                    null -> mediaManager.importByUri(uri, hintMimeType)
                }
                stored?.toPending()
            }
            if (imported.isNotEmpty()) {
                pendingAttachments = pendingAttachments + imported
            }
        }
    }

    private fun StoredMedia.toPending(): PendingAttachment = PendingAttachment(
        existingId = null,
        localPath = localPath,
        mimeType = mimeType,
        width = width,
        height = height,
        type = type,
        displayName = displayName,
        fileSizeBytes = fileSizeBytes,
        durationMs = durationMs,
        thumbnailPath = thumbnailPath,
    )

    private fun PendingAttachment.toStoredMedia(): StoredMedia = StoredMedia(
        localPath = localPath,
        mimeType = mimeType,
        width = width,
        height = height,
        type = type,
        displayName = displayName,
        fileSizeBytes = fileSizeBytes,
        durationMs = durationMs,
        thumbnailPath = thumbnailPath,
    )

    fun removePendingAttachment(item: PendingAttachment) {
        pendingAttachments = pendingAttachments.filterNot { it.localPath == item.localPath }
        if (item.existingId == null) {
            viewModelScope.launch { mediaManager.deletePendingFiles(listOf(item.toStoredMedia())) }
        }
    }

    fun send() {
        val text = input.text.trim()
        val attachmentsSnapshot = pendingAttachments
        if (text.isEmpty() && attachmentsSnapshot.isEmpty()) return

        viewModelScope.launch {
            val editId = composerState.value.editingId
            if (editId != null) {
                val keepIds = attachmentsSnapshot.mapNotNull { it.existingId }
                val added = attachmentsSnapshot
                    .filter { it.existingId == null }
                    .map { it.toStoredMedia() }
                repository.editNote(editId, text, keepIds, added)
                composerState.value = composerState.value.copy(editingId = null)
                editingOriginalText = null
                restoreDraft()
            } else {
                val media = attachmentsSnapshot.map { it.toStoredMedia() }
                val reminderAt = composerState.value.pendingReminderAt
                val id = repository.addNote(
                    text = text,
                    replyToId = composerState.value.replyToId,
                    attachments = media,
                    reminderAt = reminderAt,
                )
                composerState.value = composerState.value.copy(replyToId = null, pendingReminderAt = null)
                input = TextFieldValue()
                pendingAttachments = emptyList()
                peakDraftText = ""
                preferences.setDraft("")
                _freshNoteId.value = id
                launch {
                    delay(FRESH_NOTE_MS)
                    if (_freshNoteId.value == id) _freshNoteId.value = null
                }
            }
            if (text.isNotEmpty()) {
                appScope.launch { linkTitleFetcher.fetchMissingTitles(text) }
            }
        }
    }

    private suspend fun receiveShare(payload: SharedPayload) {
        if (composerState.value.editingId != null) {
            cancelEdit()
        }
        val incomingText = payload.text?.trim().orEmpty()
        if (incomingText.isNotEmpty()) {
            val current = input.text
            if (current.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH) {
                repository.saveDraftSnapshot(current, DraftSnapshotReason.OVERWRITTEN)
                _events.send(FeedEvent.Message(R.string.draft_saved_to_history))
                input = TextFieldValue(incomingText, TextRange(incomingText.length))
            } else if (current.isNotBlank()) {
                val combined = "$current\n$incomingText"
                input = TextFieldValue(combined, TextRange(combined.length))
            } else {
                input = TextFieldValue(incomingText, TextRange(incomingText.length))
            }
            setPeakDraftFrom(input.text)
        }
        if (payload.mediaUris.isNotEmpty()) {
            addAttachments(payload.mediaUris, forceType = null, hintMimeType = payload.mimeType)
        }
    }

    private suspend fun insertDraftFromHistory(draftText: String) {
        if (composerState.value.editingId != null) {
            cancelEdit()
        }
        val current = input.text
        if (current.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH && current.trim() != draftText.trim()) {
            repository.saveDraftSnapshot(current, DraftSnapshotReason.OVERWRITTEN)
            _events.send(FeedEvent.Message(R.string.draft_saved_to_history))
        }
        input = TextFieldValue(draftText, TextRange(draftText.length))
        setPeakDraftFrom(draftText)
    }

    // endregion

    // region note actions

    fun startReply(note: NoteEntity) {
        cancelEdit()
        composerState.value = composerState.value.copy(replyToId = note.id)
    }

    fun cancelReply() {
        composerState.value = composerState.value.copy(replyToId = null)
    }

    fun startEdit(note: NoteEntity) {
        if (composerState.value.editingId == null) {
            stashedDraft = input.text
            stashedAttachments = pendingAttachments
            val current = input.text
            if (current.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH) {
                viewModelScope.launch {
                    repository.saveDraftSnapshot(current, DraftSnapshotReason.OVERWRITTEN)
                }
            }
        } else {
            val unsaved = pendingAttachments.filter { it.existingId == null }.map { it.localPath }
            if (unsaved.isNotEmpty()) viewModelScope.launch { mediaManager.deleteFiles(unsaved) }
        }
        editingOriginalText = note.text
        composerState.value = composerState.value.copy(replyToId = null, editingId = note.id, pendingReminderAt = null)
        input = TextFieldValue(note.text, TextRange(note.text.length))
        pendingAttachments = latestAttachmentsByNote.value[note.id].orEmpty().map { att ->
            PendingAttachment(
                existingId = att.id,
                localPath = att.localPath,
                mimeType = att.mimeType,
                width = att.width,
                height = att.height,
                type = att.type,
                displayName = att.displayName,
                fileSizeBytes = att.fileSizeBytes,
                durationMs = att.durationMs,
                thumbnailPath = att.thumbnailPath,
            )
        }
    }

    fun cancelEdit() {
        if (composerState.value.editingId == null) return
        val editedText = input.text
        val original = editingOriginalText
        if (editedText != original && editedText.trim().length >= NotesRepository.MIN_SNAPSHOT_LENGTH) {
            viewModelScope.launch {
                repository.saveDraftSnapshot(editedText, DraftSnapshotReason.EDIT_CANCELLED)
            }
        }
        val unsaved = pendingAttachments.filter { it.existingId == null }.map { it.toStoredMedia() }
        if (unsaved.isNotEmpty()) viewModelScope.launch { mediaManager.deletePendingFiles(unsaved) }
        editingOriginalText = null
        composerState.value = composerState.value.copy(editingId = null)
        restoreDraft()
    }

    fun setPendingReminder(reminderAt: Long?) {
        composerState.value = composerState.value.copy(pendingReminderAt = reminderAt)
    }

    fun setNoteReminder(noteId: Long, reminderAt: Long?) {
        viewModelScope.launch { repository.setReminder(noteId, reminderAt) }
    }

    fun setNoteCategories(note: NoteEntity, categories: List<String>) {
        viewModelScope.launch { repository.setCategories(note.id, categories) }
    }

    /**
     * Saves a new category to settings right away and returns the name to select
     * (the existing spelling if a category with the same name is already known), or null if [name] is blank.
     */
    fun addCategory(name: String): String? {
        val clean = CategoryCodec.sanitize(name)
        if (clean.isEmpty()) return null
        categories.value.firstOrNull { it.equals(clean, ignoreCase = true) }?.let { return it }
        viewModelScope.launch {
            val saved = preferences.categories.first()
            if (saved.none { it.equals(clean, ignoreCase = true) }) preferences.setCategories(saved + clean)
        }
        return clean
    }

    fun togglePinned(note: NoteEntity) {
        viewModelScope.launch { repository.setPinned(note.id, !note.isPinned) }
    }

    fun toggleSkipped(note: NoteEntity) {
        viewModelScope.launch { repository.toggleSkipped(note.id) }
    }

    fun deleteNote(note: NoteEntity) {
        val comp = composerState.value
        if (comp.replyToId == note.id) composerState.value = comp.copy(replyToId = null)
        if (comp.editingId == note.id) cancelEdit()
        viewModelScope.launch {
            repository.softDeleteNote(note.id)
            _events.send(FeedEvent.Deleted(listOf(note.id)))
        }
    }

    fun undoDelete(noteIds: List<Long>) {
        viewModelScope.launch { repository.restoreNotes(noteIds) }
    }

    private fun restoreDraft() {
        val draft = stashedDraft.orEmpty()
        stashedDraft = null
        pendingAttachments = stashedAttachments
        stashedAttachments = emptyList()
        input = TextFieldValue(draft, TextRange(draft.length))
        setPeakDraftFrom(draft)
    }

    // endregion

    // region organization: filters, search & multi-select

    fun toggleTagFilter(tag: String) {
        val normalized = TagParser.normalize(tag)
        val current = filterState.value
        filterState.value = current.copy(tagFilter = if (current.tagFilter == normalized) null else normalized)
    }

    fun clearTagFilter() {
        filterState.value = filterState.value.copy(tagFilter = null)
    }

    fun toggleOnlyUnexported() {
        val current = filterState.value
        filterState.value = current.copy(onlyUnexported = !current.onlyUnexported)
    }

    fun toggleOnlyReminders() {
        val current = filterState.value
        filterState.value = current.copy(onlyReminders = !current.onlyReminders)
    }

    fun clearFiltersForScroll() {
        filterState.value = filterState.value.copy(
            tagFilter = null,
            onlyUnexported = false,
            onlyReminders = false,
            searchQuery = "",
        )
    }

    fun openSearch() {
        filterState.value = filterState.value.copy(searchActive = true)
    }

    fun closeSearch() {
        filterState.value = filterState.value.copy(searchActive = false, searchQuery = "")
    }

    fun onSearchQueryChange(query: String) {
        filterState.value = filterState.value.copy(searchQuery = query)
    }

    fun startSelection(noteId: Long) {
        composerState.value = composerState.value.copy(selectedIds = setOf(noteId))
    }

    fun toggleSelection(noteId: Long) {
        val current = composerState.value.selectedIds
        val next = if (noteId in current) current - noteId else current + noteId
        composerState.value = composerState.value.copy(selectedIds = next)
    }

    fun clearSelection() {
        composerState.value = composerState.value.copy(selectedIds = emptySet())
    }

    fun bulkSetCategories(categories: List<String>) {
        val ids = composerState.value.selectedNoteIdsOrEmpty()
        if (ids.isEmpty()) return
        clearSelection()
        viewModelScope.launch { repository.setCategoriesForNotes(ids, categories) }
    }

    fun bulkToggleSkipped() {
        val ids = composerState.value.selectedNoteIdsOrEmpty()
        if (ids.isEmpty()) return
        val items = uiState.value.items.filterIsInstance<FeedItem.Note>()
            .filter { it.note.id in ids }
        val shouldSkip = items.any { it.note.status != NoteStatus.SKIPPED }
        clearSelection()
        viewModelScope.launch { repository.setSkippedForNotes(ids, shouldSkip) }
    }

    fun bulkDelete() {
        val ids = composerState.value.selectedNoteIdsOrEmpty()
        if (ids.isEmpty()) return
        val comp = composerState.value
        if (comp.replyToId in ids) composerState.value = composerState.value.copy(replyToId = null)
        if (comp.editingId in ids) cancelEdit()
        clearSelection()
        viewModelScope.launch {
            repository.softDeleteNotes(ids)
            _events.send(FeedEvent.Deleted(ids))
        }
    }

    private fun ComposerState.selectedNoteIdsOrEmpty(): List<Long> = selectedIds.toList()

    // endregion

    // region export

    fun export(
        onlyTag: Boolean,
        mode: ExportMode,
        action: ExportAction,
        markAsExported: Boolean = true,
    ) {
        val selectedIds = composerState.value.selectedIds.takeIf { it.isNotEmpty() }
        viewModelScope.launch {
            val filter = if (selectedIds == null && onlyTag) filterState.value.tagFilter else null
            val shouldMark = if (selectedIds != null) markAsExported else true
            try {
                val prefsState = preferences.readState()
                val commit = repository.commitExport(
                    tagFilter = filter,
                    categories = prefsState.categories,
                    strings = shareManager.exportStrings(
                        preset = prefsState.aiPreset,
                        customTemplate = prefsState.customPromptTemplate,
                        language = prefsState.exportPromptLanguage,
                    ),
                    zone = zone,
                    explicitNoteIds = selectedIds,
                    markAsExported = shouldMark,
                ) { commit ->
                    when (action) {
                        ExportAction.SHARE -> {
                            val intent = shareManager.createShareIntent(commit, mode, mediaManager)
                            _events.send(FeedEvent.Share(intent))
                        }
                        ExportAction.COPY -> {
                            shareManager.copyToClipboard(commit.result.markdown)
                            _events.send(FeedEvent.Message(R.string.export_copied))
                        }
                    }
                }
                if (commit == null) {
                    _events.send(FeedEvent.Message(R.string.export_nothing))
                } else if (selectedIds != null) {
                    clearSelection()
                }
            } catch (_: Exception) {
                _events.send(FeedEvent.Message(R.string.export_failed))
            }
        }
    }

    fun rollbackExport(exportId: Long) {
        viewModelScope.launch {
            repository.rollbackExport(exportId)
            _events.send(FeedEvent.Message(R.string.rollback_done))
        }
    }

    // endregion

    private fun buildState(
        notes: List<NoteEntity>,
        attachmentsByNote: Map<Long, List<AttachmentEntity>>,
        exports: List<ExportEntity>,
        filters: FilterState,
        composer: ComposerState,
    ): FeedUiState {
        val byId = notes.associateBy { it.id }
        val query = filters.searchQuery.trim()
        val anyFilterActive = filters.tagFilter != null ||
            filters.onlyUnexported ||
            filters.onlyReminders ||
            query.isNotEmpty()

        val activeReminderCount = notes.count { it.reminderAt != null && !it.reminderDismissed }

        val visible = notes.filter { note ->
            val matchesTag = filters.tagFilter == null || filters.tagFilter in TagParser.extractTags(note.text)
            val matchesUnexported = !filters.onlyUnexported ||
                note.status == NoteStatus.NEW || note.status == NoteStatus.MODIFIED
            val matchesReminder = !filters.onlyReminders || (note.reminderAt != null && !note.reminderDismissed)
            val matchesSearch = query.isEmpty() ||
                note.text.contains(query, ignoreCase = true) ||
                note.categoryList.any { it.contains(query, ignoreCase = true) }
            matchesTag && matchesUnexported && matchesReminder && matchesSearch
        }

        val tagCounts = notes
            .flatMap { TagParser.extractTags(it.text) }
            .groupingBy { it }
            .eachCount()
            .toList()
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })

        val latestExport = exports.lastOrNull()
        val dividersByAnchor: Map<Long?, List<ExportEntity>> =
            if (anyFilterActive) emptyMap() else anchorDividers(notes, exports)

        val items = mutableListOf<FeedItem>()
        dividersByAnchor[null]?.forEach { items += FeedItem.ExportDivider(it, it.id == latestExport?.id) }
        var lastDate: LocalDate? = null
        for (note in visible) {
            val date = Instant.ofEpochMilli(note.createdAt).atZone(zone).toLocalDate()
            if (date != lastDate) {
                items += FeedItem.DateHeader(date)
                lastDate = date
            }
            items += FeedItem.Note(note, note.replyToId?.let(byId::get))
            dividersByAnchor[note.id]?.forEach { items += FeedItem.ExportDivider(it, it.id == latestExport?.id) }
        }

        val all = MarkdownExportGenerator.selectNotes(notes)
        val tagged = filters.tagFilter?.let { MarkdownExportGenerator.selectNotes(notes, it) }
        val pinnedNotes = notes.filter { it.isPinned }.sortedByDescending { it.updatedAt }

        val validSelectedIds = composer.selectedIds.filterTo(HashSet()) { it in byId }
        val selectedNotes = notes.filter { it.id in validSelectedIds }
        val selectedContext = if (selectedNotes.isEmpty()) {
            emptyList()
        } else {
            MarkdownExportGenerator.resolveContext(notes, selectedNotes)
        }
        val selectedPhotoCount = (selectedNotes + selectedContext)
            .distinctBy { it.id }
            .sumOf { attachmentsByNote[it.id]?.size ?: 0 }

        return FeedUiState(
            items = items,
            hasAnyNotes = notes.isNotEmpty(),
            unexportedCount = all.size,
            activeReminderCount = activeReminderCount,
            tagFilter = filters.tagFilter,
            onlyUnexported = filters.onlyUnexported,
            onlyReminders = filters.onlyReminders,
            searchActive = filters.searchActive,
            searchQuery = filters.searchQuery,
            tagCounts = tagCounts,
            attachmentsByNote = attachmentsByNote,
            pinnedNotes = pinnedNotes,
            selectedNoteIds = validSelectedIds,
            selectedPhotoCount = selectedPhotoCount,
            replyTarget = composer.replyToId?.let(byId::get),
            isEditing = composer.editingId != null,
            pendingReminderAt = composer.pendingReminderAt,
            exportAll = all.toCounts(notes, attachmentsByNote),
            exportTagged = tagged?.toCounts(notes, attachmentsByNote),
            latestExportId = latestExport?.id,
        )
    }

    /**
     * Maps each export to the id of the note it should be placed under: the chronologically last note that was part of
     * that export, or (if none remain) the last note created before the export. `null` key means "before all notes".
     */
    private fun anchorDividers(notes: List<NoteEntity>, exports: List<ExportEntity>): Map<Long?, List<ExportEntity>> {
        val lastNoteByExport = notes
            .filter { it.exportId != null }
            .groupBy { it.exportId }
            .mapValues { (_, list) -> list.last().id }
        return exports.groupBy { export ->
            lastNoteByExport[export.id] ?: notes.lastOrNull { it.createdAt <= export.createdAt }?.id
        }
    }

    private fun List<NoteEntity>.toCounts(
        allNotes: List<NoteEntity>,
        attachmentsByNote: Map<Long, List<AttachmentEntity>>,
    ): ExportCounts {
        val context = MarkdownExportGenerator.resolveContext(allNotes, this)
        val photos = (this + context).distinctBy { it.id }.sumOf { attachmentsByNote[it.id]?.size ?: 0 }
        return ExportCounts(
            newCount = count { it.status == NoteStatus.NEW },
            modifiedCount = count { it.status == NoteStatus.MODIFIED },
            photoCount = photos,
        )
    }

    private companion object {
        const val DRAFT_DEBOUNCE_MS = 300L
        const val FRESH_NOTE_MS = 600L
    }
}
