package com.slopnotes.app.ui.settings

import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.slopnotes.app.R
import com.slopnotes.app.data.prefs.AppIconPreset
import com.slopnotes.app.data.prefs.AppLockTimeout
import com.slopnotes.app.data.prefs.BubbleAlignment
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.data.prefs.ExportPromptLanguage
import com.slopnotes.app.data.prefs.ThemeMode
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.domain.backup.BackupSerializer
import com.slopnotes.app.domain.security.AppLockManager
import com.slopnotes.app.ui.common.labelRes
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    appLockManager: AppLockManager,
    onOpenPromptTemplate: () -> Unit,
    onOpenTrash: () -> Unit,
    onBack: () -> Unit,
) {
    val state by viewModel.prefsState.collectAsStateWithLifecycle()
    val backupBusy by viewModel.backupBusy.collectAsStateWithLifecycle()
    val pendingRestore by viewModel.pendingRestore.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var newCategory by remember { mutableStateOf("") }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showCreateBackupDialog by remember { mutableStateOf(false) }
    var includeVideosInBackup by remember { mutableStateOf(true) }
    var showClearAllDialog by remember { mutableStateOf(false) }
    var confirmKeywordInput by remember { mutableStateOf("") }

    val addCategory = {
        viewModel.addCategory(newCategory)
        newCategory = ""
    }

    val createBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip"),
        onResult = { uri -> if (uri != null) viewModel.createBackup(uri, includeVideos = includeVideosInBackup) },
    )
    val restoreBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = { uri -> if (uri != null) viewModel.inspectBackupForRestore(uri) },
    )

    LaunchedEffect(viewModel) {
        viewModel.events.collect { resId ->
            snackbarHostState.showSnackbar(context.getString(resId))
        }
    }

    // Persist any pending (debounced) app title edit when leaving the screen.
    DisposableEffect(viewModel) {
        onDispose { viewModel.flushCustomTitle() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (backupBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            // AI Preset & Export Template
            Surface(
                onClick = onOpenPromptTemplate,
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Tune,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_ai_template),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        val presetName = stringResource(state.aiPreset.labelRes())
                        Text(
                            text = stringResource(
                                if (state.customPromptTemplate.isBlank()) {
                                    R.string.settings_ai_template_hint
                                } else {
                                    R.string.settings_ai_template_custom_hint
                                },
                                presetName,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // App Language
            val activeLocaleTag = AppCompatDelegate.getApplicationLocales()
                .takeIf { !it.isEmpty }
                ?.get(0)
                ?.language
            val activeLangOption = ExportPromptLanguage.entries
                .firstOrNull { it != ExportPromptLanguage.FOLLOW_APP && it.languageTag == activeLocaleTag }
            Surface(
                onClick = { showLanguageDialog = true },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Language,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(R.string.settings_language),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = stringResource(activeLangOption?.labelRes() ?: R.string.language_system),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Theme
            Text(
                text = stringResource(R.string.settings_theme),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 4.dp),
            )
            Column(modifier = Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    RadioOption(mode.labelRes(), mode, state.themeMode, viewModel::setThemeMode)
                }
            }

            // Extended Appearance & Dyslexia Mode
            HorizontalDivider()
            Text(
                text = stringResource(R.string.settings_appearance),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )

            SwitchRow(
                title = stringResource(R.string.settings_dyslexia_mode),
                subtitle = stringResource(R.string.settings_dyslexia_hint),
                checked = state.dyslexiaMode,
                onCheckedChange = viewModel::setDyslexiaMode,
            )

            // Font Scale slider (85%..140%, step 5%) + live preview bubble
            val scalePercent = (state.fontScale * 100f).roundToInt()
            Text(
                text = stringResource(R.string.settings_font_scale, scalePercent),
                style = MaterialTheme.typography.titleSmall,
            )
            Slider(
                value = state.fontScale,
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    viewModel.setFontScale(stepped)
                },
                valueRange = UserPreferences.MIN_FONT_SCALE..UserPreferences.MAX_FONT_SCALE,
                steps = 10,
            )
            val previewPaddingV = when (state.bubbleDensity) {
                BubbleDensity.COMPACT -> 6.dp
                BubbleDensity.NORMAL -> 10.dp
                BubbleDensity.SPACIOUS -> 14.dp
            }
            val previewPaddingH = when (state.bubbleDensity) {
                BubbleDensity.COMPACT -> 10.dp
                BubbleDensity.NORMAL -> 12.dp
                BubbleDensity.SPACIOUS -> 16.dp
            }
            Surface(
                shape = RoundedCornerShape(16.dp, 16.dp, 4.dp, 16.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = stringResource(R.string.settings_font_preview_sample),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(horizontal = previewPaddingH, vertical = previewPaddingV),
                )
            }

            // Bubble density
            Text(
                text = stringResource(R.string.settings_bubble_density),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                BubbleDensity.entries.forEach { density ->
                    FilterChip(
                        selected = state.bubbleDensity == density,
                        onClick = { viewModel.setBubbleDensity(density) },
                        label = { Text(stringResource(density.labelRes())) },
                    )
                }
            }

            // Message alignment
            Text(
                text = stringResource(R.string.settings_alignment),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 4.dp),
            )
            Column(modifier = Modifier.selectableGroup()) {
                RadioOption(R.string.alignment_left, BubbleAlignment.LEFT, state.bubbleAlignment, viewModel::setBubbleAlignment)
                RadioOption(R.string.alignment_right, BubbleAlignment.RIGHT, state.bubbleAlignment, viewModel::setBubbleAlignment)
            }

            SwitchRow(
                title = stringResource(R.string.settings_reduce_motion),
                subtitle = stringResource(R.string.settings_reduce_motion_hint),
                checked = state.reduceMotion,
                onCheckedChange = viewModel::setReduceMotion,
            )

            // Categories
            HorizontalDivider()
            Text(
                text = stringResource(R.string.settings_categories),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_categories_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.categories.forEach { category ->
                    InputChip(
                        selected = false,
                        onClick = { viewModel.removeCategory(category) },
                        label = { Text(category) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.category_remove, category),
                                modifier = Modifier.size(18.dp),
                            )
                        },
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = newCategory,
                    onValueChange = { newCategory = it },
                    modifier = Modifier.weight(1f),
                    singleLine = true,
                    label = { Text(stringResource(R.string.category_hint)) },
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { addCategory() }),
                )
                Button(onClick = { addCategory() }, enabled = newCategory.isNotBlank()) {
                    Text(stringResource(R.string.category_add))
                }
            }

            // Privacy & App Lock
            HorizontalDivider()
            Text(
                text = stringResource(R.string.settings_privacy),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            SwitchRow(
                title = stringResource(R.string.settings_app_lock),
                subtitle = stringResource(R.string.settings_app_lock_hint),
                checked = state.appLockEnabled,
                onCheckedChange = { enable ->
                    if (!enable) {
                        val activity = context.findFragmentActivity()
                        if (activity != null && appLockManager.canAuthenticate(context)) {
                            appLockManager.authenticate(
                                activity = activity,
                                title = context.getString(R.string.lock_disable_prompt_title),
                                subtitle = context.getString(R.string.lock_disable_prompt_subtitle),
                                onSuccess = { viewModel.setAppLockEnabled(false) },
                            )
                        } else {
                            // No usable device credential/biometrics anymore: allow disabling directly.
                            viewModel.setAppLockEnabled(false)
                        }
                    } else {
                        val activity = context.findFragmentActivity()
                        if (activity == null || !appLockManager.canAuthenticate(context)) {
                            viewModel.notifyLockNotAvailable()
                        } else {
                            appLockManager.authenticate(
                                activity = activity,
                                title = context.getString(R.string.lock_setup_prompt_title),
                                subtitle = context.getString(R.string.lock_setup_prompt_subtitle),
                                onSuccess = { viewModel.setAppLockEnabled(true) },
                            )
                        }
                    }
                },
            )
            if (state.appLockEnabled) {
                Text(
                    text = stringResource(R.string.settings_lock_timeout),
                    style = MaterialTheme.typography.titleSmall,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AppLockTimeout.entries.forEach { timeout ->
                        FilterChip(
                            selected = state.appLockTimeout == timeout,
                            onClick = { viewModel.setAppLockTimeout(timeout) },
                            label = { Text(stringResource(timeout.labelRes())) },
                        )
                    }
                }
            }

            // App Icon & Custom Title
            HorizontalDivider()
            Text(
                text = stringResource(R.string.settings_icon_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_icon_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            IconPresetGrid(
                selected = state.appIconPreset,
                onSelect = { preset -> viewModel.setAppIconPreset(context, preset) },
            )
            OutlinedTextField(
                value = viewModel.customTitleInput,
                onValueChange = viewModel::onCustomTitleChange,
                singleLine = true,
                label = { Text(stringResource(R.string.settings_custom_title_label)) },
                supportingText = { Text(stringResource(R.string.settings_custom_title_hint)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focus -> if (!focus.isFocused) viewModel.flushCustomTitle() },
            )

            // Trash & Draft History
            HorizontalDivider()
            Text(
                text = stringResource(R.string.settings_trash_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = onOpenTrash,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.DeleteSweep, contentDescription = null)
                Text(stringResource(R.string.settings_trash), modifier = Modifier.padding(start = 8.dp))
            }

            // Local Backup & Restore
            HorizontalDivider()
            Text(
                text = stringResource(R.string.settings_backup_section),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = stringResource(R.string.settings_backup_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = { showCreateBackupDialog = true },
                enabled = !backupBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Backup, contentDescription = null)
                Text(stringResource(R.string.settings_backup_create), modifier = Modifier.padding(start = 8.dp))
            }
            OutlinedButton(
                onClick = {
                    restoreBackupLauncher.launch(arrayOf("application/zip", "application/octet-stream"))
                },
                enabled = !backupBusy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.Restore, contentDescription = null)
                Text(stringResource(R.string.settings_backup_restore), modifier = Modifier.padding(start = 8.dp))
            }

            // Danger Zone
            HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
            Text(
                text = stringResource(R.string.settings_danger_zone),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error,
            )
            OutlinedButton(
                onClick = {
                    confirmKeywordInput = ""
                    showClearAllDialog = true
                },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 24.dp),
            ) {
                Icon(Icons.Filled.DeleteForever, contentDescription = null)
                Text(stringResource(R.string.settings_clear_all), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }

    if (showLanguageDialog) {
        val currentTag = AppCompatDelegate.getApplicationLocales()
            .takeIf { !it.isEmpty }
            ?.get(0)
            ?.language
        val options = remember {
            listOf<String?>(null) + ExportPromptLanguage.entries
                .filter { it != ExportPromptLanguage.FOLLOW_APP }
                .map { it.languageTag }
        }
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.settings_language)) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(options, key = { it ?: "system" }) { tag ->
                        val isSelected = if (tag == null) currentTag == null else currentTag == tag
                        val label = if (tag == null) {
                            stringResource(R.string.language_system)
                        } else {
                            val match = ExportPromptLanguage.entries.first { it.languageTag == tag }
                            stringResource(match.labelRes())
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLanguageDialog = false
                                    val locales = if (tag == null) {
                                        LocaleListCompat.getEmptyLocaleList()
                                    } else {
                                        LocaleListCompat.forLanguageTags(tag)
                                    }
                                    AppCompatDelegate.setApplicationLocales(locales)
                                    viewModel.onAppLanguageChanged(context)
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = isSelected, onClick = null)
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) {
                    Text(stringResource(R.string.action_close))
                }
            },
        )
    }

    if (showCreateBackupDialog) {
        AlertDialog(
            onDismissRequest = { showCreateBackupDialog = false },
            title = { Text(stringResource(R.string.backup_options_title)) },
            text = {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { includeVideosInBackup = !includeVideosInBackup }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Checkbox(
                        checked = includeVideosInBackup,
                        onCheckedChange = { includeVideosInBackup = it },
                    )
                    Text(
                        text = stringResource(R.string.backup_include_videos),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCreateBackupDialog = false
                        val fileName = BackupSerializer.backupFileName(System.currentTimeMillis())
                        createBackupLauncher.launch(fileName)
                    },
                ) {
                    Text(stringResource(R.string.backup_create_button))
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateBackupDialog = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    pendingRestore?.let { restore ->
        val m = restore.manifest
        AlertDialog(
            onDismissRequest = viewModel::dismissPendingRestore,
            title = { Text(stringResource(R.string.restore_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.restore_confirm_message,
                        m.notesCount,
                        m.attachmentsCount,
                        m.exportsCount,
                        m.draftsCount,
                    ),
                )
            },
            confirmButton = {
                Button(onClick = viewModel::confirmRestoreBackup) {
                    Text(stringResource(R.string.restore_confirm_button))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissPendingRestore) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showClearAllDialog) {
        val keyword = stringResource(R.string.clear_all_keyword)
        val isConfirmed = confirmKeywordInput.trim().equals(keyword, ignoreCase = true)
        AlertDialog(
            onDismissRequest = {
                showClearAllDialog = false
                confirmKeywordInput = ""
            },
            title = { Text(stringResource(R.string.clear_all_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.clear_all_message))
                    OutlinedTextField(
                        value = confirmKeywordInput,
                        onValueChange = { confirmKeywordInput = it },
                        singleLine = true,
                        label = { Text(stringResource(R.string.clear_all_keyword_hint, keyword)) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAllData()
                        showClearAllDialog = false
                        confirmKeywordInput = ""
                    },
                    enabled = isConfirmed,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(stringResource(R.string.clear_all_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showClearAllDialog = false
                        confirmKeywordInput = ""
                    },
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

@Composable
private fun SwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun IconPresetGrid(
    selected: AppIconPreset,
    onSelect: (AppIconPreset) -> Unit,
) {
    val rows = remember { AppIconPreset.entries.chunked(3) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { preset ->
                    val isSelected = preset == selected
                    val (bgRes, fgRes) = preset.previewDrawables()
                    Surface(
                        onClick = { onSelect(preset) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = if (isSelected) 2.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            ) {
                                Image(
                                    painter = painterResource(bgRes),
                                    contentDescription = null,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Image(
                                    painter = painterResource(fgRes),
                                    contentDescription = null,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .scale(1.45f),
                                )
                            }
                            Text(
                                text = stringResource(preset.labelRes()),
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun AppIconPreset.previewDrawables(): Pair<Int, Int> = when (this) {
    AppIconPreset.SLOPNOTES -> R.drawable.ic_icon_slopnotes_bg to R.drawable.ic_icon_slopnotes_fg
    AppIconPreset.NOTES -> R.drawable.ic_icon_notes_bg to R.drawable.ic_icon_notes_fg
    AppIconPreset.INBOX -> R.drawable.ic_icon_inbox_bg to R.drawable.ic_icon_inbox_fg
    AppIconPreset.MEMO -> R.drawable.ic_icon_memo_bg to R.drawable.ic_icon_memo_fg
    AppIconPreset.LOG -> R.drawable.ic_icon_log_bg to R.drawable.ic_icon_log_fg
    AppIconPreset.DRAFTS -> R.drawable.ic_icon_drafts_bg to R.drawable.ic_icon_drafts_fg
}

@Composable
private fun <T> RadioOption(
    labelRes: Int,
    value: T,
    current: T,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = value == current, onClick = { onSelect(value) }, role = Role.RadioButton)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = value == current, onClick = null)
        Text(text = stringResource(labelRes), modifier = Modifier.padding(start = 16.dp))
    }
}

private tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
