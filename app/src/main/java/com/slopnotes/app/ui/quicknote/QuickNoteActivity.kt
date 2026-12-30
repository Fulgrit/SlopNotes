package com.slopnotes.app.ui.quicknote

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slopnotes.app.MainActivity
import com.slopnotes.app.R
import com.slopnotes.app.SlopNotesApp
import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.DraftSnapshotReason
import com.slopnotes.app.data.repository.NotesRepository
import com.slopnotes.app.domain.checklist.ChecklistHelper
import com.slopnotes.app.domain.export.TagParser
import com.slopnotes.app.domain.media.VoiceRecorder
import com.slopnotes.app.ui.feed.CategoriesDialog
import com.slopnotes.app.ui.feed.VoiceRecordingBar
import com.slopnotes.app.ui.theme.SlopNotesTheme
import com.slopnotes.app.ui.theme.isDark
import com.slopnotes.app.widget.WidgetUpdater
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

private const val MAX_TAG_SUGGESTIONS = 15

/**
 * Translucent quick-capture overlay launched from the Quick Settings Tile or Home Screen Widgets.
 * Respects `appLockEnabled` by allowing blind entry without exposing existing notes, `#tags`, or categories.
 */
class QuickNoteActivity : AppCompatActivity() {

    companion object {
        const val ACTION_QUICK_TEXT = "com.slopnotes.app.ACTION_QUICK_TEXT"
        const val ACTION_QUICK_VOICE = "com.slopnotes.app.ACTION_QUICK_VOICE"
        const val ACTION_QUICK_CHECKLIST = "com.slopnotes.app.ACTION_QUICK_CHECKLIST"
        const val EXTRA_START_VOICE = "com.slopnotes.app.EXTRA_START_VOICE"
        const val EXTRA_START_CHECKLIST = "com.slopnotes.app.EXTRA_START_CHECKLIST"
    }

    private var latestText: String = ""
    private var noteSaved: Boolean = false
    private var draftSaved: Boolean = false
    private var voiceRecorder: VoiceRecorder? = null
    private val launchModeSignal = MutableStateFlow(LaunchRequest(0, false, false))

    private data class LaunchRequest(
        val seq: Int,
        val startVoice: Boolean,
        val startChecklist: Boolean,
    )

    private fun saveDraftIfNeeded() {
        val text = latestText
        if (noteSaved || draftSaved || text.trim().length < NotesRepository.MIN_SNAPSHOT_LENGTH) return
        draftSaved = true
        val container = (application as SlopNotesApp).container
        container.appScope.launch {
            container.repository.saveDraftSnapshot(text, DraftSnapshotReason.CLEARED)
        }
        Toast.makeText(applicationContext, R.string.draft_saved_manual, Toast.LENGTH_SHORT).show()
    }

    private fun dismissAndFinish() {
        voiceRecorder?.cancelRecording()
        saveDraftIfNeeded()
        finish()
    }

    private fun dispatchIntentExtras(intent: Intent?) {
        val startVoice = intent?.getBooleanExtra(EXTRA_START_VOICE, false) == true ||
            intent?.action == ACTION_QUICK_VOICE
        val startChecklist = intent?.getBooleanExtra(EXTRA_START_CHECKLIST, false) == true ||
            intent?.action == ACTION_QUICK_CHECKLIST
        val nextSeq = launchModeSignal.value.seq + 1
        launchModeSignal.value = LaunchRequest(nextSeq, startVoice, startChecklist)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        noteSaved = false
        draftSaved = false
        dispatchIntentExtras(intent)
    }

    override fun onStop() {
        if (voiceRecorder?.isRecording == true) {
            voiceRecorder?.cancelRecording()
        }
        if (isFinishing) saveDraftIfNeeded()
        super.onStop()
    }

    override fun onDestroy() {
        if (voiceRecorder?.isRecording == true) {
            voiceRecorder?.cancelRecording()
        }
        if (isFinishing) saveDraftIfNeeded()
        super.onDestroy()
    }

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        latestText = ""
        noteSaved = false
        draftSaved = false
        val container = (application as SlopNotesApp).container
        val recorder = VoiceRecorder(applicationContext, container.mediaStorageManager)
        voiceRecorder = recorder

        val initialPrefs = runBlocking { container.preferences.readState() }
        if (initialPrefs.appLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        dispatchIntentExtras(intent)

        setContent {
            val prefs by container.preferences.state
                .collectAsStateWithLifecycle(initialValue = initialPrefs)
            val launchReq by launchModeSignal.collectAsStateWithLifecycle()

            val dark = prefs.themeMode.isDark()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT) { dark },
                )
                onDispose { }
            }

            DisposableEffect(prefs.appLockEnabled) {
                if (prefs.appLockEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose { }
            }

            // Never expose existing notes or tags when app lock is active (blind entry only).
            val tagCountsFlow = remember(prefs.appLockEnabled) {
                if (prefs.appLockEnabled) {
                    flowOf(emptyList())
                } else {
                    container.repository.notes.map { notes ->
                        notes.flatMap { TagParser.extractTags(it.text) }
                            .groupingBy { it }
                            .eachCount()
                            .toList()
                            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
                    }
                }
            }
            val tagCounts by tagCountsFlow.collectAsStateWithLifecycle(initialValue = emptyList())

            var input by remember { mutableStateOf(TextFieldValue()) }
            var selectedCategories by remember { mutableStateOf<List<String>>(emptyList()) }
            var showCategoriesDialog by remember { mutableStateOf(false) }
            var isRecording by remember { mutableStateOf(false) }
            var recordingElapsedSec by remember { mutableIntStateOf(0) }

            LaunchedEffect(isRecording) {
                if (isRecording) {
                    recordingElapsedSec = 0
                    while (isRecording) {
                        delay(1_000L)
                        recordingElapsedSec++
                    }
                }
            }

            val startVoiceInternal = {
                if (recorder.startRecording()) {
                    isRecording = true
                } else {
                    Toast.makeText(applicationContext, R.string.voice_record_failed, Toast.LENGTH_SHORT).show()
                }
            }

            val micPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) { granted ->
                if (granted) {
                    startVoiceInternal()
                } else {
                    Toast.makeText(applicationContext, R.string.voice_permission_denied, Toast.LENGTH_SHORT).show()
                }
            }

            val requestStartVoice = {
                val granted = ContextCompat.checkSelfPermission(
                    this@QuickNoteActivity,
                    Manifest.permission.RECORD_AUDIO,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    startVoiceInternal()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }

            LaunchedEffect(launchReq.seq) {
                if (launchReq.startChecklist && input.text.isEmpty()) {
                    val prefill = ChecklistHelper.UNCHECKED_PREFIX
                    input = TextFieldValue(prefill, TextRange(prefill.length))
                    latestText = prefill
                }
                if (launchReq.startVoice) {
                    requestStartVoice()
                }
            }

            BackHandler { dismissAndFinish() }

            SlopNotesTheme(
                themeMode = prefs.themeMode,
                dyslexiaMode = prefs.dyslexiaMode,
                fontScale = prefs.fontScale,
                bubbleDensity = prefs.bubbleDensity,
                reduceMotion = prefs.reduceMotion,
            ) {
                QuickNoteOverlay(
                    value = input,
                    onValueChange = { next ->
                        val checklistEdit = ChecklistHelper.handleInputChange(
                            oldText = input.text,
                            oldCursor = input.selection.end,
                            newText = next.text,
                            newCursor = next.selection.end,
                        )
                        val updated = if (checklistEdit != null) {
                            TextFieldValue(checklistEdit.text, TextRange(checklistEdit.cursor))
                        } else {
                            next
                        }
                        input = updated
                        latestText = updated.text
                    },
                    isLocked = prefs.appLockEnabled,
                    reduceMotion = prefs.reduceMotion,
                    autoFocusText = !launchReq.startVoice && !isRecording,
                    isRecording = isRecording,
                    recordingElapsedSec = recordingElapsedSec,
                    onStartVoice = requestStartVoice,
                    onCancelVoice = {
                        recorder.cancelRecording()
                        isRecording = false
                    },
                    onFinishVoice = {
                        val recorded = recorder.stopRecording()
                        isRecording = false
                        if (recorded != null) {
                            noteSaved = true
                            val text = input.text.trim()
                            val cats = if (prefs.appLockEnabled) emptyList() else selectedCategories
                            val appCtx = applicationContext
                            container.appScope.launch {
                                container.repository.addNote(
                                    text = text,
                                    replyToId = null,
                                    attachments = listOf(recorded),
                                    categories = cats,
                                )
                                WidgetUpdater.requestUpdate(appCtx, container.appScope)
                            }
                            Toast.makeText(appCtx, R.string.quick_note_saved, Toast.LENGTH_SHORT).show()
                            finish()
                        }
                    },
                    tagCounts = tagCounts,
                    selectedCategories = selectedCategories,
                    onRemoveCategory = { cat -> selectedCategories = selectedCategories - cat },
                    onApplyTag = { tag ->
                        val (newText, cursor) = TagParser.applySuggestion(input.text, input.selection.end, tag)
                            ?: return@QuickNoteOverlay
                        val updated = TextFieldValue(newText, TextRange(cursor))
                        input = updated
                        latestText = updated.text
                    },
                    onToggleChecklist = {
                        val edit = ChecklistHelper.toggleChecklistOnCurrentLine(input.text, input.selection.end)
                        val updated = TextFieldValue(edit.text, TextRange(edit.cursor))
                        input = updated
                        latestText = updated.text
                    },
                    onOpenCategories = { showCategoriesDialog = true },
                    onOpenApp = {
                        val openMain = Intent(this@QuickNoteActivity, MainActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                        }
                        startActivity(openMain)
                        dismissAndFinish()
                    },
                    onSave = {
                        val text = input.text.trim()
                        if (text.isBlank()) return@QuickNoteOverlay
                        noteSaved = true
                        val cats = if (prefs.appLockEnabled) emptyList() else selectedCategories
                        val appCtx = applicationContext
                        container.appScope.launch {
                            container.repository.addNote(
                                text = text,
                                replyToId = null,
                                categories = cats,
                            )
                            WidgetUpdater.requestUpdate(appCtx, container.appScope)
                            container.linkTitleFetcher.fetchMissingTitles(text)
                        }
                        Toast.makeText(appCtx, R.string.quick_note_saved, Toast.LENGTH_SHORT).show()
                        finish()
                    },
                    onDismiss = { dismissAndFinish() },
                )

                if (showCategoriesDialog && !prefs.appLockEnabled) {
                    CategoriesDialog(
                        allCategories = prefs.categories,
                        initiallySelected = selectedCategories,
                        onAddCategory = { raw ->
                            val clean = CategoryCodec.sanitize(raw)
                            if (clean.isEmpty()) return@CategoriesDialog null
                            val existing = prefs.categories.firstOrNull { it.equals(clean, ignoreCase = true) }
                            if (existing != null) return@CategoriesDialog existing
                            container.appScope.launch {
                                val current = container.preferences.categories.first()
                                if (current.none { it.equals(clean, ignoreCase = true) }) {
                                    container.preferences.setCategories(current + clean)
                                }
                            }
                            clean
                        },
                        onConfirm = { chosen ->
                            selectedCategories = chosen
                            showCategoriesDialog = false
                        },
                        onDismiss = { showCategoriesDialog = false },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuickNoteOverlay(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    isLocked: Boolean,
    reduceMotion: Boolean,
    autoFocusText: Boolean,
    isRecording: Boolean,
    recordingElapsedSec: Int,
    onStartVoice: () -> Unit,
    onCancelVoice: () -> Unit,
    onFinishVoice: () -> Unit,
    tagCounts: List<Pair<String, Int>>,
    selectedCategories: List<String>,
    onRemoveCategory: (String) -> Unit,
    onApplyTag: (String) -> Unit,
    onToggleChecklist: () -> Unit,
    onOpenCategories: () -> Unit,
    onOpenApp: () -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(autoFocusText) {
        if (autoFocusText) {
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    val query = if (!isLocked && value.selection.collapsed) {
        TagParser.tagQueryAt(value.text, value.selection.start)
    } else {
        null
    }
    val suggestions = remember(query?.prefix, tagCounts, isLocked) {
        if (isLocked || query == null) {
            emptyList()
        } else {
            val typed = "#" + query.prefix.lowercase()
            tagCounts.map { it.first }.filter { it.startsWith(typed) && it != typed }.take(MAX_TAG_SUGGESTIONS)
        }
    }

    val backdropInteraction = remember { MutableInteractionSource() }
    val cardInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clickable(
                interactionSource = backdropInteraction,
                indication = null,
                onClick = onDismiss,
            ),
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(12.dp)
                .clickable(
                    interactionSource = cardInteraction,
                    indication = null,
                    onClick = {},
                ),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.quick_note_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    IconButton(onClick = onOpenApp) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = stringResource(R.string.quick_note_open_app),
                        )
                    }
                }

                if (isRecording) {
                    VoiceRecordingBar(
                        elapsedSec = recordingElapsedSec,
                        onCancel = onCancelVoice,
                        onFinish = onFinishVoice,
                    )
                } else {
                    AnimatedVisibility(
                        visible = suggestions.isNotEmpty(),
                        enter = if (reduceMotion) EnterTransition.None else fadeIn() + expandVertically(),
                        exit = if (reduceMotion) ExitTransition.None else fadeOut() + shrinkVertically(),
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(suggestions, key = { it }) { tag ->
                                SuggestionChip(onClick = { onApplyTag(tag) }, label = { Text(tag) })
                            }
                        }
                    }

                    OutlinedTextField(
                        value = value,
                        onValueChange = onValueChange,
                        placeholder = { Text(stringResource(R.string.input_hint)) },
                        minLines = 3,
                        maxLines = 8,
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focusRequester),
                    )

                    if (!isLocked && selectedCategories.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            selectedCategories.forEach { cat ->
                                InputChip(
                                    selected = true,
                                    onClick = { onRemoveCategory(cat) },
                                    label = { Text(cat) },
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        IconButton(onClick = onToggleChecklist) {
                            Icon(
                                imageVector = Icons.Filled.CheckBox,
                                contentDescription = stringResource(R.string.action_checklist),
                            )
                        }
                        IconButton(onClick = onStartVoice) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = stringResource(R.string.voice_record),
                            )
                        }
                        if (!isLocked) {
                            IconButton(onClick = onOpenCategories) {
                                Icon(
                                    imageVector = Icons.Filled.Category,
                                    contentDescription = stringResource(R.string.menu_categories),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        Button(
                            onClick = onSave,
                            enabled = value.text.isNotBlank(),
                        ) {
                            Text(stringResource(R.string.input_save))
                        }
                    }
                }
            }
        }
    }
}
