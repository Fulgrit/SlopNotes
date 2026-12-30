package com.slopnotes.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import com.slopnotes.app.data.db.SlopNotesDatabase
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.data.repository.NotesRepository
import com.slopnotes.app.domain.backup.BackupManager
import com.slopnotes.app.domain.export.ExportShareManager
import com.slopnotes.app.domain.links.LinkTitleFetcher
import com.slopnotes.app.domain.media.AudioPlayerController
import com.slopnotes.app.domain.media.MediaStorageManager
import com.slopnotes.app.domain.reminder.ReminderScheduler
import com.slopnotes.app.domain.security.AppLockManager
import com.slopnotes.app.domain.share.SharedPayload
import com.slopnotes.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Manual dependency container (no Hilt/Dagger). */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: SlopNotesDatabase = SlopNotesDatabase.create(appContext)
    val mediaStorageManager = MediaStorageManager(appContext)
    val audioPlayerController = AudioPlayerController(appScope)
    val reminderScheduler = ReminderScheduler(appContext)
    val exportShareManager = ExportShareManager(appContext)
    val linkTitleFetcher = LinkTitleFetcher(database.linkPreviewDao())
    val preferences = UserPreferences(
        dataStore = PreferenceDataStoreFactory.create(
            scope = appScope,
            produceFile = { appContext.preferencesDataStoreFile("settings") },
        ),
        defaultCategories = { appContext.resources.getStringArray(R.array.default_categories).toList() },
        onWidgetPrefsChanged = { WidgetUpdater.requestUpdate(appContext, appScope) },
    )
    val repository = NotesRepository(
        db = database,
        mediaManager = mediaStorageManager,
        preferences = preferences,
        exportShareManager = exportShareManager,
        reminderScheduler = reminderScheduler,
        onDataChanged = { WidgetUpdater.requestUpdate(appContext, appScope) },
    )
    val appLockManager = AppLockManager()
    val backupManager = BackupManager(
        context = appContext,
        db = database,
        preferences = preferences,
        mediaManager = mediaStorageManager,
        exportShareManager = exportShareManager,
        reminderScheduler = reminderScheduler,
    )

    /** Inbound share payload from another app, consumed by FeedViewModel. */
    val pendingShare = MutableStateFlow<SharedPayload?>(null)

    /** Draft text picked in TrashScreen to be inserted into FeedViewModel's input. */
    val pendingDraftInsert = MutableStateFlow<String?>(null)

    /** Broadcast when the user wipes or restores all data in Settings so active screens reset transient state. */
    val dataClearedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Set when launched from the Home Screen Widget's "Export" button. */
    val pendingOpenExport = MutableStateFlow(false)

    /** Set when launched from a reminder notification or ChecklistWidget header to scroll to a note. */
    val pendingScrollNoteId = MutableStateFlow<Long?>(null)
}

class SlopNotesApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.reminderScheduler.ensureChannel()
        container.appScope.launch {
            container.repository.purgeExpiredTrash()
        }
    }
}
