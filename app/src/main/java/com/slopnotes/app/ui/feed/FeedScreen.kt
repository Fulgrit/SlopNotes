package com.slopnotes.app.ui.feed

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MarkAsUnread
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slopnotes.app.R
import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.ExportEntity
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.db.categoryList
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.domain.export.TagParser
import com.slopnotes.app.domain.media.AudioPlayerController
import com.slopnotes.app.domain.media.MediaStorageManager
import com.slopnotes.app.domain.media.VoiceRecorder
import com.slopnotes.app.ui.theme.LocalBubbleDensity
import com.slopnotes.app.ui.theme.LocalReduceMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private data class ViewerState(val attachments: List<AttachmentEntity>, val initialIndex: Int)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FeedScreen(
    viewModel: FeedViewModel,
    mediaManager: MediaStorageManager,
    audioPlayerController: AudioPlayerController,
    appTitle: String,
    pendingOpenExport: MutableStateFlow<Boolean>,
    pendingScrollNoteId: MutableStateFlow<Long?>,
    isLocked: Boolean,
    onOpenSettings: () -> Unit,
    onOpenTrash: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val freshNoteId by viewModel.freshNoteId.collectAsStateWithLifecycle()
    val bubbleAlignment by viewModel.bubbleAlignment.collectAsStateWithLifecycle()
    val allCategories by viewModel.categories.collectAsStateWithLifecycle()
    val audioState by audioPlayerController.state.collectAsStateWithLifecycle()
    val reduceMotion = LocalReduceMotion.current
    val bubbleDensity = LocalBubbleDensity.current
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()

    val voiceRecorder = remember { VoiceRecorder(context.applicationContext, mediaManager) }
    var isRecording by remember { mutableStateOf(false) }
    var recordingElapsedSec by remember { mutableIntStateOf(0) }

    var showExportSheet by remember { mutableStateOf(false) }
    var showEditor by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var showBulkCategoriesDialog by remember { mutableStateOf(false) }
    var rollbackTarget by remember { mutableStateOf<ExportEntity?>(null) }
    var categoryTarget by remember { mutableStateOf<NoteEntity?>(null) }
    var reminderTarget by remember { mutableStateOf<NoteEntity?>(null) }
    var showComposerReminderPicker by remember { mutableStateOf(false) }
    var viewerState by remember { mutableStateOf<ViewerState?>(null) }
    var scrollTargetId by remember { mutableStateOf<Long?>(null) }
    var highlightedId by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(isRecording) {
        if (isRecording) {
            recordingElapsedSec = 0
            while (isRecording) {
                delay(1_000L)
                recordingElapsedSec++
            }
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP && voiceRecorder.isRecording) {
                voiceRecorder.cancelRecording()
                isRecording = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (voiceRecorder.isRecording) {
                voiceRecorder.cancelRecording()
                isRecording = false
            }
            audioPlayerController.stop()
        }
    }

    val startRecordingInternal = {
        audioPlayerController.stop()
        if (voiceRecorder.startRecording()) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            isRecording = true
        } else {
            Toast.makeText(context, R.string.voice_record_failed, Toast.LENGTH_SHORT).show()
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            startRecordingInternal()
        } else {
            Toast.makeText(context, R.string.voice_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    val requestStartRecording = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startRecordingInternal()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) {
            Toast.makeText(context, R.string.reminder_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    val ensureNotificationPermission = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val shouldOpenExport by pendingOpenExport.collectAsStateWithLifecycle()
    LaunchedEffect(shouldOpenExport, isLocked) {
        if (shouldOpenExport && !isLocked) {
            pendingOpenExport.value = false
            showExportSheet = true
        }
    }

    val requestedScrollId by pendingScrollNoteId.collectAsStateWithLifecycle()
    LaunchedEffect(requestedScrollId, isLocked) {
        val target = requestedScrollId ?: return@LaunchedEffect
        if (!isLocked) {
            pendingScrollNoteId.value = null
            viewModel.clearFiltersForScroll()
            scrollTargetId = target
        }
    }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MediaStorageManager.MAX_ATTACHMENTS_PER_NOTE),
        onResult = viewModel::addPhotos,
    )
    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(MediaStorageManager.MAX_ATTACHMENTS_PER_NOTE),
        onResult = viewModel::addVideos,
    )
    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
        onResult = viewModel::addFiles,
    )
    val openPhotoPicker = {
        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    }
    val openVideoPicker = {
        videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
    }
    val openFilePicker = {
        filePicker.launch(arrayOf("*/*"))
    }

    BackHandler(enabled = state.selectionMode || state.searchActive) {
        if (state.selectionMode) viewModel.clearSelection() else viewModel.closeSearch()
    }

    // One-off events: snackbars (including Undo for soft-delete) and the share chooser.
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is FeedEvent.Message -> {
                    val text = if (event.formatArg != null) {
                        context.getString(event.resId, event.formatArg)
                    } else {
                        context.getString(event.resId)
                    }
                    scope.launch { snackbarHostState.showSnackbar(text) }
                }
                is FeedEvent.Share -> context.startActivity(event.intent)
                is FeedEvent.Deleted -> {
                    scope.launch {
                        val message = if (event.noteIds.size == 1) {
                            context.getString(R.string.note_moved_to_trash)
                        } else {
                            context.resources.getQuantityString(
                                R.plurals.notes_moved_to_trash,
                                event.noteIds.size,
                                event.noteIds.size,
                            )
                        }
                        val result = snackbarHostState.showSnackbar(
                            message = message,
                            actionLabel = context.getString(R.string.action_undo),
                            duration = SnackbarDuration.Short,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.undoDelete(event.noteIds)
                        }
                    }
                }
            }
        }
    }

    // Items are chronological; the list is reversed (index 0 = newest, at the bottom).
    val displayItems = remember(state.items) { state.items.asReversed() }

    val newestNoteId = remember(state.items) {
        state.items.lastOrNull { it is FeedItem.Note }?.let { (it as FeedItem.Note).note.id }
    }
    val newestTracker = remember { longArrayOf(Long.MIN_VALUE) }
    LaunchedEffect(newestNoteId) {
        val previous = newestTracker[0]
        newestTracker[0] = newestNoteId ?: Long.MIN_VALUE
        if (previous != Long.MIN_VALUE && newestNoteId != null && newestNoteId != previous) {
            if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
        }
    }

    // Scroll to a quoted/pinned note and highlight it for ~800 ms.
    LaunchedEffect(scrollTargetId, displayItems) {
        val target = scrollTargetId ?: return@LaunchedEffect
        val index = displayItems.indexOfFirst { it is FeedItem.Note && it.note.id == target }
        if (index >= 0) {
            if (reduceMotion) listState.scrollToItem(index) else listState.animateScrollToItem(index)
            highlightedId = target
            scrollTargetId = null
        }
    }
    LaunchedEffect(highlightedId) {
        if (highlightedId != null) {
            delay(HIGHLIGHT_MS)
            highlightedId = null
        }
    }

    val showScrollDown by remember { derivedStateOf { listState.firstVisibleItemIndex > 3 } }

    Scaffold(
        topBar = {
            Column {
                when {
                    state.selectionMode -> SelectionTopBar(
                        selectedCount = state.selectedNoteIds.size,
                        anyNotSkipped = state.items.filterIsInstance<FeedItem.Note>()
                            .any { it.note.id in state.selectedNoteIds && it.note.status != NoteStatus.SKIPPED },
                        onClose = viewModel::clearSelection,
                        onExport = { showExportSheet = true },
                        onCategories = { showBulkCategoriesDialog = true },
                        onToggleSkipped = viewModel::bulkToggleSkipped,
                        onDelete = viewModel::bulkDelete,
                    )
                    state.searchActive -> SearchTopBar(
                        query = state.searchQuery,
                        onQueryChange = viewModel::onSearchQueryChange,
                        onClose = viewModel::closeSearch,
                    )
                    else -> NormalTopBar(
                        appTitle = appTitle,
                        unexportedCount = state.unexportedCount,
                        onlyUnexported = state.onlyUnexported,
                        showOverflow = showOverflow,
                        onShowOverflow = { showOverflow = it },
                        onSearch = viewModel::openSearch,
                        onToggleUnexported = viewModel::toggleOnlyUnexported,
                        onExport = { showExportSheet = true },
                        onOpenTrash = onOpenTrash,
                        onOpenSettings = onOpenSettings,
                    )
                }

                AnimatedVisibility(
                    visible = state.pinnedNotes.isNotEmpty() && !state.selectionMode,
                    enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
                    exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
                ) {
                    PinnedBanner(
                        pinnedNotes = state.pinnedNotes,
                        onJumpToNote = { note ->
                            val filter = state.tagFilter
                            val clearTag = filter != null && filter !in TagParser.extractTags(note.text)
                            if (clearTag) viewModel.clearTagFilter()
                            if (state.onlyUnexported && note.status != NoteStatus.NEW && note.status != NoteStatus.MODIFIED) {
                                viewModel.toggleOnlyUnexported()
                            }
                            scrollTargetId = note.id
                        },
                        onUnpin = viewModel::togglePinned,
                    )
                }

                AnimatedVisibility(
                    visible = state.tagFilter != null || state.onlyUnexported || state.onlyReminders || state.activeReminderCount > 0,
                    enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
                    exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        state.tagFilter?.let { tag ->
                            FilterPill(
                                label = stringResource(R.string.filter_label, tag),
                                clearDescription = stringResource(R.string.filter_clear),
                                onClear = viewModel::clearTagFilter,
                            )
                        }
                        if (state.onlyUnexported) {
                            FilterPill(
                                label = stringResource(R.string.filter_unexported),
                                clearDescription = stringResource(R.string.filter_clear),
                                onClear = viewModel::toggleOnlyUnexported,
                            )
                        }
                        if (state.onlyReminders || state.activeReminderCount > 0) {
                            FilterChip(
                                selected = state.onlyReminders,
                                onClick = viewModel::toggleOnlyReminders,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.NotificationsActive,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                                label = {
                                    Text(
                                        if (state.activeReminderCount > 0) {
                                            stringResource(R.string.filter_reminders_count, state.activeReminderCount)
                                        } else {
                                            stringResource(R.string.filter_reminders)
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        },
        bottomBar = {
            if (!state.selectionMode) {
                InputBar(
                    value = viewModel.input,
                    onValueChange = viewModel::onInputChange,
                    tagCounts = state.tagCounts,
                    replyTarget = state.replyTarget,
                    isEditing = state.isEditing,
                    pendingReminderAt = state.pendingReminderAt,
                    pendingAttachments = viewModel.pendingAttachments,
                    mediaManager = mediaManager,
                    isRecording = isRecording,
                    recordingElapsedSec = recordingElapsedSec,
                    onStartRecording = requestStartRecording,
                    onCancelRecording = {
                        voiceRecorder.cancelRecording()
                        isRecording = false
                    },
                    onFinishRecording = {
                        val recorded = voiceRecorder.stopRecording()
                        isRecording = false
                        if (recorded != null) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                            viewModel.addVoiceRecording(recorded)
                        }
                    },
                    onPickReminder = { showComposerReminderPicker = true },
                    onCancelBanner = {
                        if (state.isEditing) viewModel.cancelEdit() else viewModel.cancelReply()
                    },
                    onAttachPhoto = openPhotoPicker,
                    onAttachVideo = openVideoPicker,
                    onAttachFile = openFilePicker,
                    onRemoveAttachment = viewModel::removePendingAttachment,
                    onToggleChecklist = viewModel::toggleChecklist,
                    onSend = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        viewModel.send()
                    },
                    onExpand = { showEditor = true },
                    onTagSuggestion = viewModel::applyTagSuggestion,
                )
            }
        },
        floatingActionButton = {
            AnimatedVisibility(
                visible = showScrollDown,
                enter = if (reduceMotion) EnterTransition.None else fadeIn() + scaleIn(),
                exit = if (reduceMotion) ExitTransition.None else fadeOut() + scaleOut(),
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        scope.launch {
                            if (reduceMotion) listState.scrollToItem(0) else listState.animateScrollToItem(0)
                        }
                    },
                    shape = CircleShape,
                ) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.scroll_to_latest))
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (displayItems.isEmpty()) {
                Text(
                    text = stringResource(if (state.hasAnyNotes) R.string.empty_filtered else R.string.empty_feed),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(32.dp),
                )
            }
            val listSpacing = when (bubbleDensity) {
                BubbleDensity.COMPACT -> 0.dp
                BubbleDensity.NORMAL -> 2.dp
                BubbleDensity.SPACIOUS -> 6.dp
            }
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(listSpacing),
            ) {
                items(displayItems, key = { it.key }, contentType = { it::class }) { item ->
                    when (item) {
                        is FeedItem.DateHeader -> DateHeader(item.date)
                        is FeedItem.ExportDivider -> ExportDividerRow(
                            export = item.export,
                            showRollback = item.isLatest,
                            onRollback = { rollbackTarget = item.export },
                        )
                        is FeedItem.Note -> {
                            val noteAttachments = state.attachmentsByNote[item.note.id].orEmpty()
                            NoteBubble(
                                note = item.note,
                                parent = item.parent,
                                attachments = noteAttachments,
                                mediaManager = mediaManager,
                                audioState = audioState,
                                highlighted = highlightedId == item.note.id,
                                isFresh = freshNoteId == item.note.id,
                                alignment = bubbleAlignment,
                                categories = item.note.categoryList,
                                selectionMode = state.selectionMode,
                                isSelected = item.note.id in state.selectedNoteIds,
                                onTagClick = viewModel::toggleTagFilter,
                                onQuoteClick = { parent ->
                                    val filter = state.tagFilter
                                    if (filter != null && filter !in TagParser.extractTags(parent.text)) {
                                        viewModel.clearTagFilter()
                                    }
                                    if (state.onlyUnexported &&
                                        parent.status != NoteStatus.NEW &&
                                        parent.status != NoteStatus.MODIFIED
                                    ) {
                                        viewModel.toggleOnlyUnexported()
                                    }
                                    scrollTargetId = parent.id
                                },
                                onImageClick = { images, idx -> viewerState = ViewerState(images, idx) },
                                onOpenAttachment = { att ->
                                    val opened = mediaManager.openAttachmentExternally(context, att)
                                    if (!opened) {
                                        Toast.makeText(context, R.string.attachment_no_app, Toast.LENGTH_SHORT).show()
                                    }
                                },
                                onToggleAudio = { att ->
                                    audioPlayerController.togglePlay(att.localPath, mediaManager.resolveFile(att.localPath))
                                },
                                onSeekAudio = { att, pos ->
                                    audioPlayerController.seekTo(att.localPath, pos)
                                },
                                onCycleAudioSpeed = audioPlayerController::cycleSpeed,
                                onToggleChecklistLine = { lineIdx -> viewModel.toggleChecklistLine(item.note, lineIdx) },
                                onReminderClick = { reminderTarget = item.note },
                                onToggleSelect = { viewModel.toggleSelection(item.note.id) },
                                onStartSelect = { viewModel.startSelection(item.note.id) },
                                onReply = {
                                    haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    viewModel.startReply(item.note)
                                },
                                onEdit = { viewModel.startEdit(item.note) },
                                onCategories = { categoryTarget = item.note },
                                onTogglePin = { viewModel.togglePinned(item.note) },
                                onToggleSkipped = { viewModel.toggleSkipped(item.note) },
                                onCopy = {
                                    copyText(context, item.note.text)
                                    scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.text_copied)) }
                                },
                                onDelete = {
                                    noteAttachments.forEach { audioPlayerController.stopIfPlaying(it.localPath) }
                                    viewModel.deleteNote(item.note)
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showExportSheet) {
        ExportBottomSheet(
            exportAll = state.exportAll,
            exportTagged = state.exportTagged,
            tagFilter = state.tagFilter,
            selectedCount = state.selectedNoteIds.size.takeIf { it > 0 },
            selectedPhotoCount = state.selectedPhotoCount,
            onDismiss = { showExportSheet = false },
            onExport = viewModel::export,
        )
    }

    if (showEditor) {
        FullScreenEditorDialog(
            value = viewModel.input,
            onValueChange = viewModel::onInputChange,
            isEditing = state.isEditing,
            pendingAttachments = viewModel.pendingAttachments,
            mediaManager = mediaManager,
            onAttachPhoto = openPhotoPicker,
            onAttachVideo = openVideoPicker,
            onAttachFile = openFilePicker,
            onRemoveAttachment = viewModel::removePendingAttachment,
            onToggleChecklist = viewModel::toggleChecklist,
            onInsertHash = { viewModel.insertAtCursor("#") },
            onSaveDraft = viewModel::saveDraftManually,
            onSend = {
                haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                viewModel.send()
            },
            onDismiss = { showEditor = false },
        )
    }

    rollbackTarget?.let { export ->
        AlertDialog(
            onDismissRequest = { rollbackTarget = null },
            title = { Text(stringResource(R.string.rollback_title, export.exportNumber)) },
            text = { Text(stringResource(R.string.rollback_message)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.rollbackExport(export.id)
                    rollbackTarget = null
                }) { Text(stringResource(R.string.rollback)) }
            },
            dismissButton = {
                TextButton(onClick = { rollbackTarget = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }

    categoryTarget?.let { note ->
        CategoriesDialog(
            allCategories = allCategories,
            initiallySelected = note.categoryList,
            onAddCategory = viewModel::addCategory,
            onConfirm = { selected ->
                viewModel.setNoteCategories(note, selected)
                categoryTarget = null
            },
            onDismiss = { categoryTarget = null },
        )
    }

    if (showBulkCategoriesDialog) {
        CategoriesDialog(
            allCategories = allCategories,
            initiallySelected = emptyList(),
            onAddCategory = viewModel::addCategory,
            onConfirm = { selected ->
                viewModel.bulkSetCategories(selected)
                showBulkCategoriesDialog = false
            },
            onDismiss = { showBulkCategoriesDialog = false },
        )
    }

    reminderTarget?.let { note ->
        ReminderPickerDialog(
            currentReminderAt = note.reminderAt?.takeIf { !note.reminderDismissed },
            onSetReminder = { triggerAt ->
                ensureNotificationPermission()
                viewModel.setNoteReminder(note.id, triggerAt)
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.reminder_set)) }
            },
            onRemoveReminder = {
                viewModel.setNoteReminder(note.id, null)
                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.reminder_removed)) }
            },
            onDismiss = { reminderTarget = null },
        )
    }

    if (showComposerReminderPicker) {
        ReminderPickerDialog(
            currentReminderAt = state.pendingReminderAt,
            onSetReminder = { triggerAt ->
                ensureNotificationPermission()
                viewModel.setPendingReminder(triggerAt)
            },
            onRemoveReminder = { viewModel.setPendingReminder(null) },
            onDismiss = { showComposerReminderPicker = false },
        )
    }

    viewerState?.let { viewer ->
        ImageViewerDialog(
            attachments = viewer.attachments,
            initialIndex = viewer.initialIndex,
            mediaManager = mediaManager,
            onDismiss = { viewerState = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NormalTopBar(
    appTitle: String,
    unexportedCount: Int,
    onlyUnexported: Boolean,
    showOverflow: Boolean,
    onShowOverflow: (Boolean) -> Unit,
    onSearch: () -> Unit,
    onToggleUnexported: () -> Unit,
    onExport: () -> Unit,
    onOpenTrash: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    TopAppBar(
        title = {
            Column {
                Text(
                    text = appTitle,
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(R.string.feed_new_count, unexportedCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        actions = {
            IconButton(onClick = onSearch) {
                Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.action_search))
            }
            if (onlyUnexported) {
                FilledTonalIconButton(onClick = onToggleUnexported) {
                    Icon(Icons.Filled.MarkAsUnread, contentDescription = stringResource(R.string.filter_unexported))
                }
            } else {
                IconButton(onClick = onToggleUnexported) {
                    Icon(Icons.Filled.MarkAsUnread, contentDescription = stringResource(R.string.filter_unexported))
                }
            }
            if (unexportedCount > 0) {
                FilledTonalIconButton(onClick = onExport) {
                    Icon(Icons.Filled.IosShare, contentDescription = stringResource(R.string.action_export))
                }
            } else {
                IconButton(onClick = onExport) {
                    Icon(Icons.Filled.IosShare, contentDescription = stringResource(R.string.action_export))
                }
            }
            Box {
                IconButton(onClick = { onShowOverflow(true) }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.action_more))
                }
                DropdownMenu(expanded = showOverflow, onDismissRequest = { onShowOverflow(false) }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_trash)) },
                        leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
                        onClick = { onShowOverflow(false); onOpenTrash() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_settings)) },
                        leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                        onClick = { onShowOverflow(false); onOpenSettings() },
                    )
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SelectionTopBar(
    selectedCount: Int,
    anyNotSkipped: Boolean,
    onClose: () -> Unit,
    onExport: () -> Unit,
    onCategories: () -> Unit,
    onToggleSkipped: () -> Unit,
    onDelete: () -> Unit,
) {
    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
            }
        },
        title = { Text(stringResource(R.string.selection_count, selectedCount)) },
        actions = {
            IconButton(onClick = onExport) {
                Icon(Icons.Filled.IosShare, contentDescription = stringResource(R.string.action_export))
            }
            IconButton(onClick = onCategories) {
                Icon(Icons.Filled.Category, contentDescription = stringResource(R.string.menu_categories))
            }
            IconButton(onClick = onToggleSkipped) {
                Icon(
                    imageVector = if (anyNotSkipped) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = stringResource(if (anyNotSkipped) R.string.menu_exclude else R.string.menu_include),
                )
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = stringResource(R.string.menu_delete))
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SearchTopBar(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    TopAppBar(
        navigationIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
        },
        title = {
            TextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_hint)) },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
        },
        actions = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_clear))
                }
            }
        },
    )
}

@Composable
private fun PinnedBanner(
    pinnedNotes: List<NoteEntity>,
    onJumpToNote: (NoteEntity) -> Unit,
    onUnpin: (NoteEntity) -> Unit,
) {
    val primary = pinnedNotes.firstOrNull() ?: return
    var menuExpanded by remember { mutableStateOf(false) }

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onJumpToNote(primary) },
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.pinned_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = primary.text.ifBlank { stringResource(R.string.note_photo_only_preview) },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (pinnedNotes.size > 1) {
                    Box {
                        TextButton(onClick = { menuExpanded = true }, contentPadding = PaddingValues(horizontal = 8.dp)) {
                            Text(stringResource(R.string.pinned_more, pinnedNotes.size - 1))
                            Icon(Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                            pinnedNotes.forEach { note ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = note.text.ifBlank { stringResource(R.string.note_photo_only_preview) },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    },
                                    onClick = { menuExpanded = false; onJumpToNote(note) },
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = { onUnpin(primary) }, modifier = Modifier.size(36.dp)) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.pinned_unpin),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            HorizontalDivider()
        }
    }
}

private const val HIGHLIGHT_MS = 800L

private fun copyText(context: Context, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
}

@Composable
private fun FilterPill(label: String, clearDescription: String, onClear: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(50),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
            )
            IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = clearDescription,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun DateHeader(date: LocalDate) {
    val locale = currentLocale()
    val today = LocalDate.now()
    val label = when (date) {
        today -> stringResource(R.string.date_today)
        today.minusDays(1) -> stringResource(R.string.date_yesterday)
        else -> remember(date, locale) { DateTimeFormatter.ofPattern("d MMM yyyy", locale).format(date) }
    }
    Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shape = RoundedCornerShape(50)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun ExportDividerRow(export: ExportEntity, showRollback: Boolean, onRollback: () -> Unit) {
    val locale = currentLocale()
    val whenText = remember(export.createdAt, locale) {
        DateTimeFormatter.ofPattern("d MMM, HH:mm", locale)
            .format(Instant.ofEpochMilli(export.createdAt).atZone(ZoneId.systemDefault()))
    }
    val label = stringResource(
        R.string.export_divider,
        export.exportNumber,
        whenText,
        pluralStringResource(R.plurals.export_divider_notes, export.notesCount, export.notesCount),
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HorizontalDivider(modifier = Modifier.weight(1f))
        if (showRollback) {
            TextButton(onClick = onRollback, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(stringResource(R.string.rollback), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

@Composable
private fun currentLocale(): Locale = LocalConfiguration.current.locales[0] ?: Locale.getDefault()
