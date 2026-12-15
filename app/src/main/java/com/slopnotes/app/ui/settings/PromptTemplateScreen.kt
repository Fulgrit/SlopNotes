package com.slopnotes.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.slopnotes.app.R
import com.slopnotes.app.data.prefs.AiPreset
import com.slopnotes.app.data.prefs.ExportPromptLanguage
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.domain.export.ExportShareManager
import com.slopnotes.app.domain.export.PromptTemplateProvider
import com.slopnotes.app.ui.common.labelRes
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PromptTemplateScreen(
    preferences: UserPreferences,
    shareManager: ExportShareManager,
    dyslexiaMode: Boolean,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var loaded by remember { mutableStateOf(false) }
    var selectedPreset by remember { mutableStateOf(AiPreset.GEMINI) }
    var selectedLanguage by remember { mutableStateOf(ExportPromptLanguage.FOLLOW_APP) }
    var editorValue by remember { mutableStateOf(TextFieldValue("")) }
    var pendingPresetSwitch by remember { mutableStateOf<AiPreset?>(null) }
    var showLanguageDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val state = preferences.readState()
        selectedPreset = state.aiPreset
        selectedLanguage = state.exportPromptLanguage
        val initialText = state.customPromptTemplate.ifBlank {
            shareManager.defaultTemplate(state.aiPreset, state.exportPromptLanguage)
        }
        editorValue = TextFieldValue(initialText, TextRange(initialText.length))
        loaded = true
    }

    val currentDefault = remember(selectedPreset, selectedLanguage) {
        shareManager.defaultTemplate(selectedPreset, selectedLanguage)
    }
    val hasCustomEdits = loaded && editorValue.text.trim() != currentDefault.trim()

    val applyPreset = { preset: AiPreset ->
        selectedPreset = preset
        val nextDefault = shareManager.defaultTemplate(preset, selectedLanguage)
        editorValue = TextFieldValue(nextDefault, TextRange(nextDefault.length))
        scope.launch {
            preferences.setAiPreset(preset)
            preferences.setCustomPromptTemplate("")
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.template_editor_title)) },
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
        bottomBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedButton(
                    onClick = {
                        val defaultText = shareManager.defaultTemplate(selectedPreset, selectedLanguage)
                        editorValue = TextFieldValue(defaultText, TextRange(defaultText.length))
                        scope.launch {
                            preferences.setCustomPromptTemplate("")
                            snackbarHostState.showSnackbar(context.getString(R.string.template_reset_done))
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.template_reset))
                }
                Button(
                    onClick = {
                        val text = editorValue.text
                        val matchesDefault = text.trim() == shareManager.defaultTemplate(selectedPreset, selectedLanguage).trim()
                        scope.launch {
                            preferences.setAiPreset(selectedPreset)
                            preferences.setExportPromptLanguage(selectedLanguage)
                            preferences.setCustomPromptTemplate(if (matchesDefault) "" else text)
                            snackbarHostState.showSnackbar(context.getString(R.string.template_saved))
                        }
                    },
                    enabled = loaded && editorValue.text.isNotBlank(),
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.template_save))
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = stringResource(R.string.template_preset_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AiPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = selectedPreset == preset,
                        onClick = {
                            if (preset == selectedPreset) return@FilterChip
                            if (hasCustomEdits) {
                                pendingPresetSwitch = preset
                            } else {
                                applyPreset(preset)
                            }
                        },
                        label = { Text(stringResource(preset.labelRes())) },
                    )
                }
            }

            Text(
                text = stringResource(R.string.export_lang_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Surface(
                onClick = { showLanguageDialog = true },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(selectedLanguage.labelRes()),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Icon(
                        imageVector = Icons.Filled.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Text(
                text = stringResource(R.string.template_variables_label),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                PromptTemplateProvider.AVAILABLE_PLACEHOLDERS.forEach { placeholder ->
                    AssistChip(
                        onClick = {
                            val current = editorValue
                            val start = current.selection.min
                            val end = current.selection.max
                            val updated = current.text.replaceRange(start, end, placeholder)
                            editorValue = TextFieldValue(updated, TextRange(start + placeholder.length))
                        },
                        label = { Text(placeholder) },
                    )
                }
            }

            OutlinedTextField(
                value = editorValue,
                onValueChange = { editorValue = it },
                label = { Text(stringResource(R.string.template_field_label)) },
                textStyle = if (dyslexiaMode) {
                    MaterialTheme.typography.bodyMedium
                } else {
                    MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 280.dp)
                    .padding(bottom = 12.dp),
            )
        }
    }

    pendingPresetSwitch?.let { targetPreset ->
        AlertDialog(
            onDismissRequest = { pendingPresetSwitch = null },
            title = { Text(stringResource(R.string.template_overwrite_title)) },
            text = { Text(stringResource(R.string.template_overwrite_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        applyPreset(targetPreset)
                        pendingPresetSwitch = null
                    },
                ) {
                    Text(stringResource(R.string.template_overwrite_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingPresetSwitch = null }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(stringResource(R.string.export_lang_label)) },
            text = {
                LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                    items(ExportPromptLanguage.entries, key = { it.name }) { lang ->
                        val selected = lang == selectedLanguage
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showLanguageDialog = false
                                    if (lang != selectedLanguage) {
                                        val wasDefault = !hasCustomEdits
                                        selectedLanguage = lang
                                        scope.launch { preferences.setExportPromptLanguage(lang) }
                                        if (wasDefault) {
                                            val nextDefault = shareManager.defaultTemplate(selectedPreset, lang)
                                            editorValue = TextFieldValue(nextDefault, TextRange(nextDefault.length))
                                        }
                                    }
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = selected, onClick = null)
                            Text(
                                text = stringResource(lang.labelRes()),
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
}
