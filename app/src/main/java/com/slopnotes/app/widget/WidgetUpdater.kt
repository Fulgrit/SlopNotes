package com.slopnotes.app.widget

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.slopnotes.app.R
import com.slopnotes.app.SlopNotesApp
import com.slopnotes.app.domain.checklist.ChecklistHelper
import com.slopnotes.app.domain.checklist.NoteLine
import com.slopnotes.app.domain.export.MarkdownExportGenerator
import com.slopnotes.app.ui.common.labelRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal object WidgetStateKeys {
    val INITIALIZED = booleanPreferencesKey("widget_initialized")
    val UNEXPORTED_COUNT = intPreferencesKey("widget_unexported_count")
    val HAS_LATEST_NOTE = booleanPreferencesKey("widget_has_latest_note")
    val LATEST_PREVIEW = stringPreferencesKey("widget_latest_preview")
    val APP_TITLE = stringPreferencesKey("widget_app_title")
    val APP_LOCK_ENABLED = booleanPreferencesKey("widget_app_lock_enabled")
    val THEME_MODE = stringPreferencesKey("widget_theme_mode")
    val UPDATED_AT = longPreferencesKey("widget_updated_at")

    val CHECKLIST_NOTE_ID = longPreferencesKey("widget_checklist_note_id")
    val CHECKLIST_TITLE = stringPreferencesKey("widget_checklist_title")
    val CHECKLIST_DONE = intPreferencesKey("widget_checklist_done")
    val CHECKLIST_TOTAL = intPreferencesKey("widget_checklist_total")
    val CHECKLIST_ITEMS_JSON = stringPreferencesKey("widget_checklist_items_json")
}

internal data class WidgetChecklistItem(
    val lineIndex: Int,
    val text: String,
    val checked: Boolean,
)

internal data class WidgetSnapshot(
    val unexportedCount: Int,
    val hasLatestNote: Boolean,
    val latestPreview: String,
    val appTitle: String,
    val appLockEnabled: Boolean,
    val themeModeName: String,
    val updatedAt: Long,
    val checklistNoteId: Long = -1L,
    val checklistTitle: String = "",
    val checklistDone: Int = 0,
    val checklistTotal: Int = 0,
    val checklistItemsJson: String = "[]",
)

/**
 * Triggers immediate Glance widget refreshes across all 3 widgets by pushing a fresh DB/preferences
 * snapshot into each active widget's [PreferencesGlanceStateDefinition] before calling `update()`,
 * avoiding stale active-session caching.
 */
object WidgetUpdater {

    private const val MAX_CHECKLIST_ITEMS = 15
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm")

    internal suspend fun readSnapshot(context: Context): WidgetSnapshot = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val container = (appContext as SlopNotesApp).container
        val prefs = container.preferences.readState()
        val activeNotes = container.database.noteDao().getActive()
        val unexportedCount = MarkdownExportGenerator.selectNotes(activeNotes).size

        val appTitle = prefs.customAppTitle.trim()
            .ifEmpty { appContext.getString(prefs.appIconPreset.labelRes()) }
        val hasLatestNote = activeNotes.isNotEmpty()
        val latestPreview = if (prefs.appLockEnabled) {
            ""
        } else {
            activeNotes.lastOrNull()?.let { note ->
                note.text.replace('\n', ' ').trim().ifEmpty {
                    appContext.getString(R.string.note_attachment_only_preview)
                }
            }.orEmpty()
        }

        val checklistNote = if (prefs.appLockEnabled) {
            null
        } else {
            activeNotes.lastOrNull { note ->
                ChecklistHelper.parseLines(note.text).any { it is NoteLine.Checklist }
            }
        }

        var checklistNoteId = -1L
        var checklistTitle = ""
        var checklistDone = 0
        var checklistTotal = 0
        var checklistItemsJson = "[]"

        if (checklistNote != null) {
            val parsed = ChecklistHelper.parseLines(checklistNote.text)
            val items = parsed.filterIsInstance<NoteLine.Checklist>()
            checklistNoteId = checklistNote.id
            checklistTotal = items.size
            checklistDone = items.count { it.checked }
            checklistTitle = parsed
                .filterIsInstance<NoteLine.Plain>()
                .map { it.text.trim().removePrefix("### ").removePrefix("## ").removePrefix("# ").trim() }
                .firstOrNull { it.isNotEmpty() }
                ?: DATE_FORMAT.format(Instant.ofEpochMilli(checklistNote.createdAt).atZone(ZoneId.systemDefault()))

            val arr = JSONArray()
            items.take(MAX_CHECKLIST_ITEMS).forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("lineIndex", item.lineIndex)
                        put("text", item.text)
                        put("checked", item.checked)
                    },
                )
            }
            checklistItemsJson = arr.toString()
        }

        WidgetSnapshot(
            unexportedCount = unexportedCount,
            hasLatestNote = hasLatestNote,
            latestPreview = latestPreview,
            appTitle = appTitle,
            appLockEnabled = prefs.appLockEnabled,
            themeModeName = prefs.themeMode.name,
            updatedAt = System.currentTimeMillis(),
            checklistNoteId = checklistNoteId,
            checklistTitle = checklistTitle,
            checklistDone = checklistDone,
            checklistTotal = checklistTotal,
            checklistItemsJson = checklistItemsJson,
        )
    }

    internal suspend fun writeSnapshot(context: Context, glanceId: GlanceId, snapshot: WidgetSnapshot) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            prefs.toMutablePreferences().apply {
                this[WidgetStateKeys.INITIALIZED] = true
                this[WidgetStateKeys.UNEXPORTED_COUNT] = snapshot.unexportedCount
                this[WidgetStateKeys.HAS_LATEST_NOTE] = snapshot.hasLatestNote
                this[WidgetStateKeys.LATEST_PREVIEW] = snapshot.latestPreview
                this[WidgetStateKeys.APP_TITLE] = snapshot.appTitle
                this[WidgetStateKeys.APP_LOCK_ENABLED] = snapshot.appLockEnabled
                this[WidgetStateKeys.THEME_MODE] = snapshot.themeModeName
                this[WidgetStateKeys.UPDATED_AT] = snapshot.updatedAt
                this[WidgetStateKeys.CHECKLIST_NOTE_ID] = snapshot.checklistNoteId
                this[WidgetStateKeys.CHECKLIST_TITLE] = snapshot.checklistTitle
                this[WidgetStateKeys.CHECKLIST_DONE] = snapshot.checklistDone
                this[WidgetStateKeys.CHECKLIST_TOTAL] = snapshot.checklistTotal
                this[WidgetStateKeys.CHECKLIST_ITEMS_JSON] = snapshot.checklistItemsJson
            }
        }
    }

    internal fun parseChecklistItems(json: String): List<WidgetChecklistItem> = runCatching {
        val arr = JSONArray(json)
        buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    WidgetChecklistItem(
                        lineIndex = obj.getInt("lineIndex"),
                        text = obj.getString("text"),
                        checked = obj.getBoolean("checked"),
                    ),
                )
            }
        }
    }.getOrDefault(emptyList())

    suspend fun updateNow(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val manager = GlanceAppWidgetManager(appContext)

        val mainIds = manager.getGlanceIds(SlopNotesWidget::class.java)
        val quickIds = manager.getGlanceIds(QuickCaptureWidget::class.java)
        val checklistIds = manager.getGlanceIds(ChecklistWidget::class.java)
        if (mainIds.isEmpty() && quickIds.isEmpty() && checklistIds.isEmpty()) return@withContext

        val snapshot = readSnapshot(appContext)

        val mainWidget = SlopNotesWidget()
        for (id in mainIds) {
            writeSnapshot(appContext, id, snapshot)
            mainWidget.update(appContext, id)
        }
        val quickWidget = QuickCaptureWidget()
        for (id in quickIds) {
            writeSnapshot(appContext, id, snapshot)
            quickWidget.update(appContext, id)
        }
        val checklistWidget = ChecklistWidget()
        for (id in checklistIds) {
            writeSnapshot(appContext, id, snapshot)
            checklistWidget.update(appContext, id)
        }
    }

    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        val scope = (appContext as SlopNotesApp).container.appScope
        requestUpdate(appContext, scope)
    }

    fun requestUpdate(context: Context, scope: CoroutineScope) {
        val appContext = context.applicationContext
        scope.launch(Dispatchers.IO) {
            runCatching { updateNow(appContext) }
        }
    }
}
