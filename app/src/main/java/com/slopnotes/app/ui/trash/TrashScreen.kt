package com.slopnotes.app.ui.trash

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slopnotes.app.R
import com.slopnotes.app.data.db.DraftSnapshotEntity
import com.slopnotes.app.data.db.DraftSnapshotReason
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.repository.NotesRepository
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrashScreen(
    viewModel: TrashViewModel,
    onInsertDraft: (String) -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var selectedTab by remember { mutableIntStateOf(0) }
    var confirmEmptyTrash by remember { mutableStateOf(false) }
    var confirmClearDrafts by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                title = { Text(stringResource(R.string.trash_title)) },
                actions = {
                    if (selectedTab == 0 && state.deletedNotes.isNotEmpty()) {
                        TextButton(onClick = { confirmEmptyTrash = true }) {
                            Text(stringResource(R.string.trash_empty))
                        }
                    } else if (selectedTab == 1 && state.draftSnapshots.isNotEmpty()) {
                        TextButton(onClick = { confirmClearDrafts = true }) {
                            Text(stringResource(R.string.trash_clear_drafts))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(stringResource(R.string.trash_tab_notes)) },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text(stringResource(R.string.trash_tab_drafts)) },
                )
            }

            if (selectedTab == 0) {
                DeletedNotesTab(
                    notes = state.deletedNotes,
                    photoCounts = state.attachmentsByNote.mapValues { it.value.size },
                    onRestore = { viewModel.restoreNote(it.id) },
                    onDeleteForever = { viewModel.permanentlyDeleteNote(it.id) },
                )
            } else {
                DraftHistoryTab(
                    drafts = state.draftSnapshots,
                    onInsert = onInsertDraft,
                    onCopy = { draft ->
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText(null, draft.text))
                        scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.text_copied)) }
                    },
                    onDelete = { viewModel.deleteDraft(it.id) },
                )
            }
        }
    }

    if (confirmEmptyTrash) {
        AlertDialog(
            onDismissRequest = { confirmEmptyTrash = false },
            title = { Text(stringResource(R.string.trash_empty_title)) },
            text = { Text(stringResource(R.string.trash_empty_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.emptyTrash()
                    confirmEmptyTrash = false
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmEmptyTrash = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    if (confirmClearDrafts) {
        AlertDialog(
            onDismissRequest = { confirmClearDrafts = false },
            title = { Text(stringResource(R.string.trash_clear_drafts_title)) },
            text = { Text(stringResource(R.string.trash_clear_drafts_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clearDrafts()
                    confirmClearDrafts = false
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearDrafts = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun DeletedNotesTab(
    notes: List<NoteEntity>,
    photoCounts: Map<Long, Int>,
    onRestore: (NoteEntity) -> Unit,
    onDeleteForever: (NoteEntity) -> Unit,
) {
    if (notes.isEmpty()) {
        EmptyState(stringResource(R.string.trash_notes_empty))
        return
    }
    val now = remember { System.currentTimeMillis() }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(notes, key = { it.id }) { note ->
            val deletedAt = note.deletedAt ?: now
            val elapsedDays = TimeUnit.MILLISECONDS.toDays((now - deletedAt).coerceAtLeast(0L)).toInt()
            val daysLeft = (NotesRepository.TRASH_RETENTION_DAYS - elapsedDays).coerceAtLeast(1)
            val photoCount = photoCounts[note.id] ?: 0
            val preview = buildString {
                if (note.text.isNotBlank()) append(note.text)
                if (photoCount > 0) {
                    if (isNotEmpty()) append(" · ")
                    append(pluralStringResource(R.plurals.attachment_count, photoCount, photoCount))
                }
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = preview.ifBlank { stringResource(R.string.note_attachment_only_preview) },
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = pluralStringResource(R.plurals.trash_days_left, daysLeft, daysLeft),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { onRestore(note) }) {
                                Icon(Icons.Filled.Restore, contentDescription = null)
                                Text(stringResource(R.string.trash_restore), modifier = Modifier.padding(start = 4.dp))
                            }
                            IconButton(onClick = { onDeleteForever(note) }) {
                                Icon(
                                    Icons.Filled.DeleteForever,
                                    contentDescription = stringResource(R.string.trash_delete_forever),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DraftHistoryTab(
    drafts: List<DraftSnapshotEntity>,
    onInsert: (String) -> Unit,
    onCopy: (DraftSnapshotEntity) -> Unit,
    onDelete: (DraftSnapshotEntity) -> Unit,
) {
    if (drafts.isEmpty()) {
        EmptyState(stringResource(R.string.trash_drafts_empty))
        return
    }
    val locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
    val formatter = remember(locale) { DateTimeFormatter.ofPattern("d MMM, HH:mm", locale) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(drafts, key = { it.id }) { draft ->
            val reasonLabel = when (draft.reason) {
                DraftSnapshotReason.CLEARED -> stringResource(R.string.draft_reason_cleared)
                DraftSnapshotReason.OVERWRITTEN -> stringResource(R.string.draft_reason_overwritten)
                DraftSnapshotReason.EDIT_CANCELLED -> stringResource(R.string.draft_reason_edit_cancelled)
                DraftSnapshotReason.MANUAL -> stringResource(R.string.draft_reason_manual)
                else -> draft.reason
            }
            val whenText = remember(draft.savedAt, formatter) {
                formatter.format(Instant.ofEpochMilli(draft.savedAt).atZone(ZoneId.systemDefault()))
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "$whenText · $reasonLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = draft.text,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { onInsert(draft.text) }) {
                            Text(stringResource(R.string.draft_insert))
                        }
                        IconButton(onClick = { onCopy(draft) }) {
                            Icon(Icons.Filled.ContentCopy, contentDescription = stringResource(R.string.menu_copy))
                        }
                        IconButton(onClick = { onDelete(draft) }) {
                            Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.action_delete))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(text: String) {
    Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
