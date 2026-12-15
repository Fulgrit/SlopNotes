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
import com.slopnotes.app.domain.export.MarkdownExportGenerator
import com.slopnotes.app.ui.common.labelRes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal object WidgetStateKeys {
    val INITIALIZED = booleanPreferencesKey("widget_initialized")
    val UNEXPORTED_COUNT = intPreferencesKey("widget_unexported_count")
    val HAS_LATEST_NOTE = booleanPreferencesKey("widget_has_latest_note")
    val LATEST_PREVIEW = stringPreferencesKey("widget_latest_preview")
    val APP_TITLE = stringPreferencesKey("widget_app_title")
    val APP_LOCK_ENABLED = booleanPreferencesKey("widget_app_lock_enabled")
    val THEME_MODE = stringPreferencesKey("widget_theme_mode")
    val UPDATED_AT = longPreferencesKey("widget_updated_at")
}

internal data class WidgetSnapshot(
    val unexportedCount: Int,
    val hasLatestNote: Boolean,
    val latestPreview: String,
    val appTitle: String,
    val appLockEnabled: Boolean,
    val themeModeName: String,
    val updatedAt: Long,
)

/**
 * Triggers immediate Glance widget refreshes by pushing a fresh DB/preferences snapshot into each
 * active widget's [PreferencesGlanceStateDefinition] before calling `update()`, avoiding stale
 * active-session caching.
 */
object WidgetUpdater {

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
                    appContext.getString(R.string.note_photo_only_preview)
                }
            }.orEmpty()
        }

        WidgetSnapshot(
            unexportedCount = unexportedCount,
            hasLatestNote = hasLatestNote,
            latestPreview = latestPreview,
            appTitle = appTitle,
            appLockEnabled = prefs.appLockEnabled,
            themeModeName = prefs.themeMode.name,
            updatedAt = System.currentTimeMillis(),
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
            }
        }
    }

    suspend fun updateNow(context: Context) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val glanceIds = GlanceAppWidgetManager(appContext).getGlanceIds(SlopNotesWidget::class.java)
        if (glanceIds.isEmpty()) return@withContext

        val snapshot = readSnapshot(appContext)
        val widget = SlopNotesWidget()
        for (glanceId in glanceIds) {
            writeSnapshot(appContext, glanceId, snapshot)
            widget.update(appContext, glanceId)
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
