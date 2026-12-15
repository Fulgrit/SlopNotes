package com.slopnotes.app.ui.trash

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.DraftSnapshotEntity
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.repository.NotesRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class TrashUiState(
    val deletedNotes: List<NoteEntity> = emptyList(),
    val attachmentsByNote: Map<Long, List<AttachmentEntity>> = emptyMap(),
    val draftSnapshots: List<DraftSnapshotEntity> = emptyList(),
)

class TrashViewModel(private val repository: NotesRepository) : ViewModel() {

    val uiState: StateFlow<TrashUiState> = combine(
        repository.deletedNotes,
        repository.attachments,
        repository.draftSnapshots,
    ) { deleted, attachments, drafts ->
        TrashUiState(
            deletedNotes = deleted,
            attachmentsByNote = attachments.groupBy { it.noteId },
            draftSnapshots = drafts,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrashUiState())

    fun restoreNote(id: Long) {
        viewModelScope.launch { repository.restoreNote(id) }
    }

    fun permanentlyDeleteNote(id: Long) {
        viewModelScope.launch { repository.permanentlyDeleteNote(id) }
    }

    fun emptyTrash() {
        viewModelScope.launch { repository.emptyTrash() }
    }

    fun deleteDraft(id: Long) {
        viewModelScope.launch { repository.deleteDraftSnapshot(id) }
    }

    fun clearDrafts() {
        viewModelScope.launch { repository.clearDraftSnapshots() }
    }
}
