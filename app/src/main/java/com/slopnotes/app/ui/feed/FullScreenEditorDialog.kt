package com.slopnotes.app.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.slopnotes.app.R
import com.slopnotes.app.domain.media.MediaStorageManager

/** Full-screen editor sharing its text and pending attachments state with the [InputBar]. */
@Composable
fun FullScreenEditorDialog(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    isEditing: Boolean,
    pendingAttachments: List<PendingAttachment>,
    mediaManager: MediaStorageManager,
    onAttachPhoto: () -> Unit,
    onAttachVideo: () -> Unit,
    onAttachFile: () -> Unit,
    onRemoveAttachment: (PendingAttachment) -> Unit,
    onToggleChecklist: () -> Unit,
    onInsertHash: () -> Unit,
    onSaveDraft: () -> Unit,
    onSend: () -> Unit,
    onDismiss: () -> Unit,
) {
    val canSend = value.text.isNotBlank() || pendingAttachments.isNotEmpty()
    var attachMenuOpen by remember { mutableStateOf(false) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.action_close))
                    }
                    Button(
                        onClick = {
                            onSend()
                            onDismiss()
                        },
                        enabled = canSend,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        Text(stringResource(if (isEditing) R.string.input_save else R.string.input_send))
                    }
                }

                if (pendingAttachments.isNotEmpty()) {
                    AttachmentPreviewStrip(
                        attachments = pendingAttachments,
                        mediaManager = mediaManager,
                        onRemove = onRemoveAttachment,
                    )
                }

                val focusRequester = remember { FocusRequester() }
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                TextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    placeholder = { Text(stringResource(R.string.input_hint)) },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box {
                        IconButton(onClick = { attachMenuOpen = true }) {
                            Icon(
                                imageVector = Icons.Filled.AttachFile,
                                contentDescription = stringResource(R.string.action_attach_menu),
                            )
                        }
                        AttachmentPickerMenu(
                            expanded = attachMenuOpen,
                            onDismiss = { attachMenuOpen = false },
                            onPhoto = { attachMenuOpen = false; onAttachPhoto() },
                            onVideo = { attachMenuOpen = false; onAttachVideo() },
                            onFile = { attachMenuOpen = false; onAttachFile() },
                        )
                    }
                    IconButton(onClick = onToggleChecklist) {
                        Icon(
                            imageVector = Icons.Filled.CheckBox,
                            contentDescription = stringResource(R.string.action_checklist),
                        )
                    }
                    TextButton(onClick = onInsertHash) {
                        Text(stringResource(R.string.editor_insert_hash))
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            onSaveDraft()
                            onDismiss()
                        },
                        enabled = value.text.isNotBlank(),
                    ) {
                        Text(stringResource(R.string.editor_save_draft))
                    }
                }
            }
        }
    }
}
