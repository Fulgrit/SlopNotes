package com.slopnotes.app.ui.feed

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.slopnotes.app.R
import com.slopnotes.app.domain.export.ExportMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportBottomSheet(
    exportAll: ExportCounts,
    exportTagged: ExportCounts?,
    tagFilter: String?,
    selectedCount: Int?,
    selectedPhotoCount: Int,
    onDismiss: () -> Unit,
    onExport: (onlyTag: Boolean, mode: ExportMode, action: ExportAction, markAsExported: Boolean) -> Unit,
) {
    var onlyTag by remember { mutableStateOf(true) }
    var mode by remember { mutableStateOf(ExportMode.MD_WITH_PHOTOS) }
    var markAsExported by remember { mutableStateOf(true) }

    val isSelectionExport = selectedCount != null
    val counts = if (!isSelectionExport && tagFilter != null && onlyTag && exportTagged != null) {
        exportTagged
    } else {
        exportAll
    }
    val effectiveTotal = selectedCount ?: counts.total
    val photoCount = if (isSelectionExport) selectedPhotoCount else counts.photoCount

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.export_title), style = MaterialTheme.typography.titleLarge)

            if (!isSelectionExport && tagFilter != null && exportTagged != null) {
                Column(modifier = Modifier.selectableGroup()) {
                    ScopeOption(
                        label = stringResource(R.string.export_only_tag, tagFilter, exportTagged.total),
                        selected = onlyTag,
                        onClick = { onlyTag = true },
                    )
                    ScopeOption(
                        label = stringResource(R.string.export_all_new, exportAll.total),
                        selected = !onlyTag,
                        onClick = { onlyTag = false },
                    )
                }
            }

            if (effectiveTotal == 0) {
                Text(
                    text = stringResource(R.string.export_nothing),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                val summary = if (isSelectionExport) {
                    val notesLabel = pluralStringResource(R.plurals.export_divider_notes, effectiveTotal, effectiveTotal)
                    if (photoCount > 0) {
                        val photosLabel = pluralStringResource(R.plurals.photo_count, photoCount, photoCount)
                        stringResource(R.string.export_selected_summary_with_photos, notesLabel, photosLabel)
                    } else {
                        stringResource(R.string.export_selected_summary, notesLabel)
                    }
                } else if (photoCount > 0) {
                    val photosLabel = pluralStringResource(R.plurals.photo_count, photoCount, photoCount)
                    stringResource(R.string.export_summary_with_photos, counts.newCount, counts.modifiedCount, photosLabel)
                } else {
                    stringResource(R.string.export_summary, counts.newCount, counts.modifiedCount)
                }
                Text(text = summary, style = MaterialTheme.typography.bodyLarge)
            }

            if (effectiveTotal > 0 && photoCount > 0) {
                Text(
                    text = stringResource(R.string.export_mode_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Column(modifier = Modifier.selectableGroup()) {
                    ScopeOption(
                        label = stringResource(R.string.export_mode_md_photos),
                        selected = mode == ExportMode.MD_WITH_PHOTOS,
                        onClick = { mode = ExportMode.MD_WITH_PHOTOS },
                    )
                    ScopeOption(
                        label = stringResource(R.string.export_mode_zip),
                        selected = mode == ExportMode.ZIP,
                        onClick = { mode = ExportMode.ZIP },
                    )
                    ScopeOption(
                        label = stringResource(R.string.export_mode_md_only),
                        selected = mode == ExportMode.MD_ONLY,
                        onClick = { mode = ExportMode.MD_ONLY },
                    )
                }
            }

            if (isSelectionExport && effectiveTotal > 0) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { markAsExported = !markAsExported }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = markAsExported, onCheckedChange = null)
                    Text(
                        text = stringResource(R.string.export_mark_as_exported),
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }

            val chosenMode = if (photoCount > 0) mode else ExportMode.MD_ONLY
            val shouldMark = if (isSelectionExport) markAsExported else true

            Button(
                onClick = { onExport(onlyTag, chosenMode, ExportAction.SHARE, shouldMark); onDismiss() },
                enabled = effectiveTotal > 0,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.IosShare, contentDescription = null)
                Text(stringResource(R.string.export_share), modifier = Modifier.padding(start = 8.dp))
            }
            OutlinedButton(
                onClick = { onExport(onlyTag, ExportMode.MD_ONLY, ExportAction.COPY, shouldMark); onDismiss() },
                enabled = effectiveTotal > 0,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Filled.ContentCopy, contentDescription = null)
                Text(stringResource(R.string.export_copy), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun ScopeOption(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, modifier = Modifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp))
    }
}
