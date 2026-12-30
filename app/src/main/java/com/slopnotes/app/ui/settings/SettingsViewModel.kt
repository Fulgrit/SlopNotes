package com.slopnotes.app.ui.settings

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.slopnotes.app.R
import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.prefs.AppIconPreset
import com.slopnotes.app.data.prefs.AppLockTimeout
import com.slopnotes.app.data.prefs.AppPreferencesState
import com.slopnotes.app.data.prefs.BubbleAlignment
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.data.prefs.ThemeMode
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.data.repository.NotesRepository
import com.slopnotes.app.domain.backup.BackupManager
import com.slopnotes.app.domain.backup.BackupManifest
import com.slopnotes.app.domain.icon.AppIconManager
import com.slopnotes.app.domain.security.AppLockManager
import com.slopnotes.app.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class PendingRestore(
    val uri: Uri,
    val manifest: BackupManifest,
)

class SettingsViewModel(
    private val preferences: UserPreferences,
    private val repository: NotesRepository,
    private val backupManager: BackupManager,
    private val appLockManager: AppLockManager,
    private val dataClearedEvents: MutableSharedFlow<Unit>,
    private val appScope: CoroutineScope,
) : ViewModel() {

    /**
     * Editable app title, kept synchronously in Compose state so DataStore echoes never reset the cursor.
     * Synced from DataStore only on first load and after a backup restore.
     */
    var customTitleInput by mutableStateOf("")
        private set

    private var titleDirty = false
    private var titleTouched = false
    private var titleDebounceJob: Job? = null

    init {
        viewModelScope.launch { loadCustomTitleFromPrefs(force = false) }
    }

    private suspend fun loadCustomTitleFromPrefs(force: Boolean) {
        val saved = preferences.readState().customAppTitle
        if (force || !titleTouched) {
            customTitleInput = saved
            titleDirty = false
            titleTouched = false
        }
    }

    fun onCustomTitleChange(value: String) {
        customTitleInput = value
        titleTouched = true
        titleDirty = true
        titleDebounceJob?.cancel()
        titleDebounceJob = viewModelScope.launch {
            delay(TITLE_DEBOUNCE_MS)
            persistCustomTitle()
        }
    }

    /** Immediately persists a pending title edit (focus lost / leaving the screen). */
    fun flushCustomTitle() {
        if (!titleDirty) return
        titleDebounceJob?.cancel()
        val value = customTitleInput
        titleDirty = false
        appScope.launch { preferences.setCustomAppTitle(value) }
    }

    private suspend fun persistCustomTitle() {
        if (!titleDirty) return
        titleDirty = false
        preferences.setCustomAppTitle(customTitleInput)
    }

    override fun onCleared() {
        flushCustomTitle()
        super.onCleared()
    }

    val prefsState: StateFlow<AppPreferencesState> =
        preferences.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AppPreferencesState())

    private val _backupBusy = MutableStateFlow(false)
    val backupBusy: StateFlow<Boolean> = _backupBusy.asStateFlow()

    private val _pendingRestore = MutableStateFlow<PendingRestore?>(null)
    val pendingRestore: StateFlow<PendingRestore?> = _pendingRestore.asStateFlow()

    private val _events = Channel<Int>(Channel.BUFFERED)
    val events: Flow<Int> = _events.receiveAsFlow()

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setBubbleAlignment(alignment: BubbleAlignment) {
        viewModelScope.launch { preferences.setBubbleAlignment(alignment) }
    }

    fun setDyslexiaMode(enabled: Boolean) {
        viewModelScope.launch { preferences.setDyslexiaMode(enabled) }
    }

    fun setFontScale(scale: Float) {
        viewModelScope.launch { preferences.setFontScale(scale) }
    }

    fun setBubbleDensity(density: BubbleDensity) {
        viewModelScope.launch { preferences.setBubbleDensity(density) }
    }

    fun setReduceMotion(enabled: Boolean) {
        viewModelScope.launch { preferences.setReduceMotion(enabled) }
    }

    fun setAppLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferences.setAppLockEnabled(enabled)
            appLockManager.onLockEnabledChanged(enabled)
        }
    }

    fun setAppLockTimeout(timeout: AppLockTimeout) {
        viewModelScope.launch { preferences.setAppLockTimeout(timeout) }
    }

    fun setAppIconPreset(context: Context, preset: AppIconPreset) {
        viewModelScope.launch {
            preferences.setAppIconPreset(preset)
            AppIconManager.applyIconPreset(context.applicationContext, preset)
        }
    }

    fun setCustomAppTitle(title: String) {
        onCustomTitleChange(title)
    }

    fun onAppLanguageChanged(context: Context) {
        WidgetUpdater.requestUpdate(context, appScope)
    }

    fun notifyLockNotAvailable() {
        viewModelScope.launch { _events.send(R.string.lock_not_available) }
    }

    fun addCategory(name: String) {
        val trimmed = CategoryCodec.sanitize(name)
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val current = preferences.categories.first()
            if (current.none { it.equals(trimmed, ignoreCase = true) }) {
                preferences.setCategories(current + trimmed)
            }
        }
    }

    fun removeCategory(name: String) {
        viewModelScope.launch {
            preferences.setCategories(preferences.categories.first().filterNot { it == name })
        }
    }

    fun createBackup(uri: Uri, includeVideos: Boolean = true) {
        if (_backupBusy.value) return
        viewModelScope.launch {
            _backupBusy.value = true
            try {
                backupManager.createBackup(uri, includeVideos = includeVideos)
                _events.send(R.string.backup_created)
            } catch (_: Exception) {
                _events.send(R.string.backup_failed)
            } finally {
                _backupBusy.value = false
            }
        }
    }

    fun inspectBackupForRestore(uri: Uri) {
        if (_backupBusy.value) return
        viewModelScope.launch {
            _backupBusy.value = true
            try {
                val manifest = backupManager.inspectBackup(uri)
                _pendingRestore.value = PendingRestore(uri, manifest)
            } catch (_: Exception) {
                _events.send(R.string.restore_invalid)
            } finally {
                _backupBusy.value = false
            }
        }
    }

    fun dismissPendingRestore() {
        _pendingRestore.value = null
    }

    fun confirmRestoreBackup() {
        val target = _pendingRestore.value ?: return
        if (_backupBusy.value) return
        _pendingRestore.value = null
        viewModelScope.launch {
            _backupBusy.value = true
            try {
                backupManager.restoreBackup(target.uri)
                loadCustomTitleFromPrefs(force = true)
                dataClearedEvents.tryEmit(Unit)
                _events.send(R.string.restore_done)
            } catch (_: Exception) {
                _events.send(R.string.restore_failed)
            } finally {
                _backupBusy.value = false
            }
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
            dataClearedEvents.tryEmit(Unit)
            _events.send(R.string.clear_all_done)
        }
    }

    private companion object {
        const val TITLE_DEBOUNCE_MS = 350L
    }
}
