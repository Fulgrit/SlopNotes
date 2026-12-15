package com.slopnotes.app.ui.feed

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.slopnotes.app.R
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.domain.export.TagParser
import com.slopnotes.app.domain.media.MediaStorageManager

private const val EXPAND_MIN_LINES = 3
private const val EXPAND_MIN_CHARS = 120
private const val MAX_SUGGESTIONS = 15

/** Attachment staged in the composer (either existing when editing or newly imported). */
data class PendingAttachment(
    val existingId: Long?,
    val localPath: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
)

/** Whether the "expand to full screen" button should be shown for [text]. */
internal fun shouldOfferExpand(text: String): Boolean =
    text.count { it == '\n' } + 1 >= EXPAND_MIN_LINES || text.length > EXPAND_MIN_CHARS

@Composable
fun InputBar(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    tagCounts: List<Pair<String, Int>>,
    replyTarget: NoteEntity?,
    isEditing: Boolean,
    pendingAttachments: List<PendingAttachment>,
    mediaManager: MediaStorageManager,
    onCancelBanner: () -> Unit,
    onAttachPhoto: () -> Unit,
    onRemoveAttachment: (PendingAttachment) -> Unit,
    onToggleChecklist: () -> Unit,
    onSend: () -> Unit,
    onExpand: () -> Unit,
    onTagSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val query = if (value.selection.collapsed) TagParser.tagQueryAt(value.text, value.selection.start) else null
    val suggestions = remember(query?.prefix, tagCounts) {
        if (query == null) {
            emptyList()
        } else {
            val typed = "#" + query.prefix.lowercase()
            tagCounts.map { it.first }.filter { it.startsWith(typed) && it != typed }.take(MAX_SUGGESTIONS)
        }
    }
    val canSend = value.text.isNotBlank() || pendingAttachments.isNotEmpty()

    Surface(modifier = modifier, color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 2.dp) {
        Column(modifier = Modifier.navigationBarsPadding().imePadding()) {
            AnimatedVisibility(
                visible = suggestions.isNotEmpty(),
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(suggestions, key = { it }) { tag ->
                        SuggestionChip(onClick = { onTagSuggestion(tag) }, label = { Text(tag) })
                    }
                }
            }

            if (pendingAttachments.isNotEmpty()) {
                AttachmentPreviewStrip(
                    attachments = pendingAttachments,
                    mediaManager = mediaManager,
                    onRemove = onRemoveAttachment,
                )
            }

            if (replyTarget != null || isEditing) {
                ComposerBanner(replyTarget = replyTarget, onCancel = onCancelBanner)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(onClick = onAttachPhoto, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Filled.AttachFile,
                        contentDescription = stringResource(R.string.action_attach_photo),
                    )
                }
                IconButton(onClick = onToggleChecklist, modifier = Modifier.size(40.dp)) {
                    Icon(
                        imageVector = Icons.Filled.CheckBox,
                        contentDescription = stringResource(R.string.action_checklist),
                    )
                }

                val showExpand = shouldOfferExpand(value.text)
                Box(modifier = Modifier.weight(1f)) {
                    TextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(R.string.input_hint)) },
                        minLines = 1,
                        maxLines = 6,
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                        ),
                        trailingIcon = if (showExpand) {
                            { Spacer(Modifier.width(28.dp)) }
                        } else {
                            null
                        },
                    )
                    if (showExpand) {
                        IconButton(
                            onClick = onExpand,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(top = 4.dp, end = 8.dp)
                                .size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.OpenInFull,
                                contentDescription = stringResource(R.string.input_expand),
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
                FilledIconButton(onClick = onSend, enabled = canSend) {
                    Icon(
                        imageVector = if (isEditing) Icons.Filled.Check else Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(if (isEditing) R.string.input_save else R.string.input_send),
                    )
                }
            }
        }
    }
}

@Composable
internal fun AttachmentPreviewStrip(
    attachments: List<PendingAttachment>,
    mediaManager: MediaStorageManager,
    onRemove: (PendingAttachment) -> Unit,
) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(attachments, key = { it.localPath }) { att ->
            val file = remember(att.localPath) { mediaManager.resolveFile(att.localPath) }
            Box(modifier = Modifier.size(64.dp)) {
                AsyncImage(
                    model = file,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(10.dp)),
                )
                IconButton(
                    onClick = { onRemove(att) },
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(2.dp)
                        .size(20.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_remove_photo),
                        tint = Color.White,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun ComposerBanner(replyTarget: NoteEntity?, onCancel: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = if (replyTarget != null) Icons.AutoMirrored.Filled.Reply else Icons.Filled.Edit,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(if (replyTarget != null) R.string.banner_replying else R.string.banner_editing),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (replyTarget != null) {
                Text(
                    text = replyTarget.text.ifBlank { stringResource(R.string.note_photo_only_preview) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IconButton(onClick = onCancel) {
            Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.banner_cancel))
        }
    }
}
