package com.slopnotes.app.ui.feed

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.slopnotes.app.R
import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.AttachmentType
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.prefs.BubbleAlignment
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.domain.media.AudioPlaybackState
import com.slopnotes.app.domain.media.MediaStorageManager
import com.slopnotes.app.ui.theme.LocalBubbleDensity
import com.slopnotes.app.ui.theme.LocalDyslexiaMode
import com.slopnotes.app.ui.theme.LocalReduceMotion
import com.slopnotes.app.ui.theme.StatusModified
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val REMINDER_BADGE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM HH:mm")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteBubble(
    note: NoteEntity,
    parent: NoteEntity?,
    attachments: List<AttachmentEntity>,
    mediaManager: MediaStorageManager,
    audioState: AudioPlaybackState,
    highlighted: Boolean,
    isFresh: Boolean,
    alignment: BubbleAlignment,
    categories: List<String>,
    selectionMode: Boolean,
    isSelected: Boolean,
    onTagClick: (String) -> Unit,
    onQuoteClick: (NoteEntity) -> Unit,
    onImageClick: (List<AttachmentEntity>, Int) -> Unit,
    onOpenAttachment: (AttachmentEntity) -> Unit,
    onToggleAudio: (AttachmentEntity) -> Unit,
    onSeekAudio: (AttachmentEntity, Long) -> Unit,
    onCycleAudioSpeed: () -> Unit,
    onToggleChecklistLine: (Int) -> Unit,
    onReminderClick: () -> Unit,
    onToggleSelect: () -> Unit,
    onStartSelect: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onCategories: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleSkipped: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val reduceMotion = LocalReduceMotion.current
    val bubbleDensity = LocalBubbleDensity.current
    val thresholdPx = with(density) { REPLY_THRESHOLD.toPx() }
    val maxDragPx = thresholdPx * 1.5f
    val slideInPx = with(density) { 48.dp.toPx() }

    val outerVerticalPadding = when (bubbleDensity) {
        BubbleDensity.COMPACT -> 1.dp
        BubbleDensity.NORMAL -> 2.dp
        BubbleDensity.SPACIOUS -> 5.dp
    }
    val innerHorizontalPadding = when (bubbleDensity) {
        BubbleDensity.COMPACT -> 10.dp
        BubbleDensity.NORMAL -> 12.dp
        BubbleDensity.SPACIOUS -> 16.dp
    }
    val innerVerticalPadding = when (bubbleDensity) {
        BubbleDensity.COMPACT -> 5.dp
        BubbleDensity.NORMAL -> 8.dp
        BubbleDensity.SPACIOUS -> 12.dp
    }

    var dragOffset by remember { mutableFloatStateOf(0f) }
    var crossed by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    val enter = remember { Animatable(if (isFresh && !reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (enter.value > 0f) enter.animateTo(0f, tween(durationMillis = 180))
    }

    val isRight = alignment == BubbleAlignment.RIGHT
    val direction = if (isRight) -1f else 1f
    val bubbleShape = RoundedCornerShape(
        topStart = 16.dp,
        topEnd = 16.dp,
        bottomStart = if (isRight) 16.dp else 4.dp,
        bottomEnd = if (isRight) 4.dp else 16.dp,
    )

    val dragState = rememberDraggableState { delta ->
        val next = (dragOffset + delta * direction).coerceIn(0f, maxDragPx)
        dragOffset = next
        if (!crossed && next >= thresholdPx) {
            crossed = true
            haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
        } else if (crossed && next < thresholdPx) {
            crossed = false
        }
    }
    val currentOnReply by rememberUpdatedState(onReply)

    val containerColor by animateColorAsState(
        targetValue = when {
            isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
            highlighted -> MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = if (reduceMotion) snap() else tween(durationMillis = 300),
        label = "bubbleColor",
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = outerVerticalPadding)
            .graphicsLayer {
                translationY = enter.value * slideInPx
                alpha = 1f - enter.value
            },
    ) {
        val maxBubbleWidth = maxWidth * (if (selectionMode) 0.86f else 0.92f)

        if (!selectionMode) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.Reply,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(if (isRight) Alignment.CenterEnd else Alignment.CenterStart)
                    .padding(horizontal = 8.dp)
                    .alpha((dragOffset / thresholdPx).coerceIn(0f, 1f)),
            )
        } else {
            Icon(
                imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                contentDescription = null,
                tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(if (isRight) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 4.dp)
                    .clickable { onToggleSelect() },
            )
        }

        Box(
            modifier = Modifier
                .align(if (isRight) Alignment.TopEnd else Alignment.TopStart)
                .offset { IntOffset((dragOffset * direction).roundToInt(), 0) }
                .widthIn(max = maxBubbleWidth)
                .alpha(if (note.status == NoteStatus.SKIPPED) 0.55f else 1f)
                .draggable(
                    state = dragState,
                    enabled = !selectionMode,
                    orientation = Orientation.Horizontal,
                    onDragStopped = {
                        if (crossed) currentOnReply()
                        crossed = false
                        if (reduceMotion) {
                            dragOffset = 0f
                        } else {
                            animate(dragOffset, 0f, animationSpec = spring()) { value, _ -> dragOffset = value }
                        }
                    },
                ),
        ) {
            Surface(
                shape = bubbleShape,
                color = containerColor,
                border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier
                    .clip(bubbleShape)
                    .combinedClickable(
                        onClick = { if (selectionMode) onToggleSelect() },
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            if (selectionMode) onToggleSelect() else menuOpen = true
                        },
                    ),
            ) {
                Column(modifier = Modifier.padding(horizontal = innerHorizontalPadding, vertical = innerVerticalPadding)) {
                    if (note.replyToId != null) {
                        QuoteBlock(
                            parent = parent,
                            clickable = !selectionMode && parent != null,
                            onClick = { parent?.let(onQuoteClick) },
                        )
                    }
                    if (attachments.isNotEmpty()) {
                        BubbleAttachments(
                            attachments = attachments,
                            mediaManager = mediaManager,
                            audioState = audioState,
                            clickable = !selectionMode,
                            onImageClick = onImageClick,
                            onOpenAttachment = onOpenAttachment,
                            onToggleAudio = onToggleAudio,
                            onSeekAudio = onSeekAudio,
                            onCycleAudioSpeed = onCycleAudioSpeed,
                        )
                    }
                    if (note.text.isNotBlank()) {
                        MarkdownNoteBody(
                            text = note.text,
                            selectionMode = selectionMode,
                            onTagClick = onTagClick,
                            onToggleChecklistLine = { lineIndex ->
                                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
                                onToggleChecklistLine(lineIndex)
                            },
                        )
                    }
                    if (categories.isNotEmpty()) CategoryChips(categories)
                    val activeReminderAt = note.reminderAt?.takeIf { !note.reminderDismissed }
                    if (activeReminderAt != null) {
                        ReminderBadge(
                            reminderAt = activeReminderAt,
                            clickable = !selectionMode,
                            onClick = onReminderClick,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .align(Alignment.End)
                            .padding(top = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (note.isPinned) {
                            Icon(
                                imageVector = Icons.Filled.PushPin,
                                contentDescription = stringResource(R.string.status_pinned),
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        val time = remember(note.createdAt) {
                            TIME_FORMAT.format(Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault()))
                        }
                        Text(
                            text = time,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        StatusIndicator(note.status)
                    }
                }
            }
            NoteMenu(
                expanded = menuOpen,
                isPinned = note.isPinned,
                isSkipped = note.status == NoteStatus.SKIPPED,
                onDismiss = { menuOpen = false },
                onReply = onReply,
                onEdit = onEdit,
                onCategories = onCategories,
                onRemind = onReminderClick,
                onTogglePin = onTogglePin,
                onStartSelect = onStartSelect,
                onToggleSkipped = onToggleSkipped,
                onCopy = onCopy,
                onDelete = onDelete,
            )
        }
    }
}

@Composable
private fun BubbleAttachments(
    attachments: List<AttachmentEntity>,
    mediaManager: MediaStorageManager,
    audioState: AudioPlaybackState,
    clickable: Boolean,
    onImageClick: (List<AttachmentEntity>, Int) -> Unit,
    onOpenAttachment: (AttachmentEntity) -> Unit,
    onToggleAudio: (AttachmentEntity) -> Unit,
    onSeekAudio: (AttachmentEntity, Long) -> Unit,
    onCycleAudioSpeed: () -> Unit,
) {
    val images = remember(attachments) { attachments.filter { it.type == AttachmentType.IMAGE } }
    val videos = remember(attachments) { attachments.filter { it.type == AttachmentType.VIDEO } }
    val audios = remember(attachments) { attachments.filter { it.type == AttachmentType.AUDIO } }
    val files = remember(attachments) { attachments.filter { it.type == AttachmentType.FILE } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (images.isNotEmpty()) {
            if (images.size == 1) {
                val att = images.first()
                val file = remember(att.localPath) { mediaManager.resolveFile(att.localPath) }
                AsyncImage(
                    model = file,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 120.dp, max = 220.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .then(if (clickable) Modifier.clickable { onImageClick(images, 0) } else Modifier),
                )
            } else {
                val rows = remember(images) { images.withIndex().chunked(2) }
                rows.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        row.forEach { (index, att) ->
                            val file = remember(att.localPath) { mediaManager.resolveFile(att.localPath) }
                            AsyncImage(
                                model = file,
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .then(if (clickable) Modifier.clickable { onImageClick(images, index) } else Modifier),
                            )
                        }
                        if (row.size == 1) {
                            Box(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        videos.forEach { att ->
            VideoAttachmentCard(
                attachment = att,
                mediaManager = mediaManager,
                clickable = clickable,
                onClick = { onOpenAttachment(att) },
            )
        }

        audios.forEach { att ->
            AudioPlayerCard(
                attachment = att,
                audioState = audioState,
                enabled = clickable,
                onTogglePlay = { onToggleAudio(att) },
                onSeek = { pos -> onSeekAudio(att, pos) },
                onCycleSpeed = onCycleAudioSpeed,
            )
        }

        files.forEach { att ->
            FileAttachmentCard(
                attachment = att,
                clickable = clickable,
                onClick = { onOpenAttachment(att) },
            )
        }
    }
}

@Composable
private fun VideoAttachmentCard(
    attachment: AttachmentEntity,
    mediaManager: MediaStorageManager,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    val thumbFile = remember(attachment.thumbnailPath) {
        attachment.thumbnailPath?.let { mediaManager.resolveFile(it) }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1A1F1D))
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        if (thumbFile != null) {
            AsyncImage(
                model = thumbFile,
                contentDescription = attachment.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Filled.Videocam,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.5f),
                modifier = Modifier
                    .size(48.dp)
                    .align(Alignment.Center),
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .align(Alignment.Center)
                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Filled.PlayArrow,
                contentDescription = stringResource(R.string.video_play),
                tint = Color.White,
                modifier = Modifier.size(30.dp),
            )
        }
        if (attachment.durationMs > 0L) {
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                shape = RoundedCornerShape(6.dp),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp),
            ) {
                Text(
                    text = MediaStorageManager.formatDuration(attachment.durationMs),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun AudioPlayerCard(
    attachment: AttachmentEntity,
    audioState: AudioPlaybackState,
    enabled: Boolean,
    onTogglePlay: () -> Unit,
    onSeek: (Long) -> Unit,
    onCycleSpeed: () -> Unit,
) {
    val isActive = audioState.activePath == attachment.localPath
    val isPlaying = isActive && audioState.isPlaying
    val totalMs = if (isActive && audioState.durationMs > 0L) {
        audioState.durationMs
    } else {
        attachment.durationMs.coerceAtLeast(1L)
    }
    val currentMs = if (isActive) audioState.positionMs.coerceIn(0L, totalMs) else 0L
    val speedLabel = when {
        audioState.speed < 1.25f -> "1x"
        audioState.speed < 1.75f -> "1.5x"
        else -> "2x"
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(
                onClick = onTogglePlay,
                enabled = enabled,
                modifier = Modifier.size(38.dp),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(if (isPlaying) R.string.audio_pause else R.string.audio_play),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Slider(
                    value = currentMs.toFloat(),
                    onValueChange = { pos -> if (enabled && isActive) onSeek(pos.toLong()) },
                    valueRange = 0f..totalMs.toFloat(),
                    enabled = enabled && isActive,
                    modifier = Modifier.height(24.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "${MediaStorageManager.formatDuration(currentMs)} / ${MediaStorageManager.formatDuration(totalMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .then(if (enabled) Modifier.clickable(onClick = onCycleSpeed) else Modifier),
            ) {
                Text(
                    text = speedLabel,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 5.dp),
                )
            }
        }
    }
}

@Composable
private fun FileAttachmentCard(
    attachment: AttachmentEntity,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    val name = attachment.displayName.ifBlank { attachment.localPath.substringAfterLast('/') }
    val lowerMime = attachment.mimeType.lowercase(Locale.ROOT)
    val lowerName = name.lowercase(Locale.ROOT)
    val icon = when {
        lowerMime == "application/pdf" || lowerName.endsWith(".pdf") -> Icons.Filled.PictureAsPdf
        lowerMime.contains("zip") || lowerMime.contains("rar") || lowerMime.contains("7z") ||
            lowerName.endsWith(".zip") || lowerName.endsWith(".rar") || lowerName.endsWith(".7z") ->
            Icons.Filled.FolderZip
        lowerMime.startsWith("text/") || lowerName.endsWith(".doc") || lowerName.endsWith(".docx") ||
            lowerName.endsWith(".txt") || lowerName.endsWith(".md") -> Icons.Filled.Description
        else -> Icons.Filled.InsertDriveFile
    }

    Surface(
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (attachment.fileSizeBytes > 0L) {
                    Text(
                        text = MediaStorageManager.formatFileSize(attachment.fileSizeBytes),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ReminderBadge(
    reminderAt: Long,
    clickable: Boolean,
    onClick: () -> Unit,
) {
    val isOverdue = remember(reminderAt) { reminderAt <= System.currentTimeMillis() }
    val bgColor = if (isOverdue) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)
    }
    val fgColor = if (isOverdue) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer
    }
    val formatted = remember(reminderAt) {
        REMINDER_BADGE_FORMAT.format(Instant.ofEpochMilli(reminderAt).atZone(ZoneId.systemDefault()))
    }
    Surface(
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = Modifier
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(50))
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Alarm,
                contentDescription = null,
                tint = fgColor,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = formatted,
                style = MaterialTheme.typography.labelSmall,
                color = fgColor,
            )
        }
    }
}

@Composable
private fun QuoteBlock(parent: NoteEntity?, clickable: Boolean, onClick: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val dyslexiaMode = LocalDyslexiaMode.current
    Row(
        modifier = Modifier
            .padding(bottom = 6.dp)
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(6.dp))
            .background(accent.copy(alpha = 0.10f))
            .then(if (clickable) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .fillMaxHeight()
                .background(accent),
        )
        Text(
            text = parent?.let { it.text.ifBlank { stringResource(R.string.note_attachment_only_preview) } }
                ?: stringResource(R.string.note_original_deleted),
            style = MaterialTheme.typography.bodySmall,
            fontStyle = if (parent == null && !dyslexiaMode) FontStyle.Italic else FontStyle.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CategoryChips(categories: List<String>) {
    FlowRow(
        modifier = Modifier.padding(top = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        categories.forEach { name ->
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun StatusIndicator(status: NoteStatus) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
    val (icon, tint, description) = when (status) {
        NoteStatus.NEW -> Triple(Icons.Filled.Check, MaterialTheme.colorScheme.primary, R.string.status_new)
        NoteStatus.EXPORTED -> Triple(Icons.Filled.DoneAll, muted, R.string.status_exported)
        NoteStatus.MODIFIED -> Triple(Icons.Filled.Refresh, StatusModified, R.string.status_modified)
        NoteStatus.SKIPPED -> Triple(Icons.Filled.VisibilityOff, muted, R.string.status_skipped)
    }
    Icon(
        imageVector = icon,
        contentDescription = stringResource(description),
        tint = tint,
        modifier = Modifier.size(14.dp),
    )
}

@Composable
private fun NoteMenu(
    expanded: Boolean,
    isPinned: Boolean,
    isSkipped: Boolean,
    onDismiss: () -> Unit,
    onReply: () -> Unit,
    onEdit: () -> Unit,
    onCategories: () -> Unit,
    onRemind: () -> Unit,
    onTogglePin: () -> Unit,
    onStartSelect: () -> Unit,
    onToggleSkipped: () -> Unit,
    onCopy: () -> Unit,
    onDelete: () -> Unit,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        MenuItem(R.string.menu_reply, Icons.AutoMirrored.Filled.Reply) { onDismiss(); onReply() }
        MenuItem(R.string.menu_edit, Icons.Filled.Edit) { onDismiss(); onEdit() }
        MenuItem(R.string.menu_categories, Icons.Filled.Category) { onDismiss(); onCategories() }
        MenuItem(R.string.menu_remind, Icons.Filled.NotificationsActive) { onDismiss(); onRemind() }
        MenuItem(
            if (isPinned) R.string.menu_unpin else R.string.menu_pin,
            Icons.Filled.PushPin,
        ) { onDismiss(); onTogglePin() }
        MenuItem(R.string.menu_select, Icons.Filled.Checklist) { onDismiss(); onStartSelect() }
        MenuItem(
            if (isSkipped) R.string.menu_include else R.string.menu_exclude,
            if (isSkipped) Icons.Filled.Visibility else Icons.Filled.VisibilityOff,
        ) { onDismiss(); onToggleSkipped() }
        MenuItem(R.string.menu_copy, Icons.Filled.ContentCopy) { onDismiss(); onCopy() }
        MenuItem(R.string.menu_delete, Icons.Filled.Delete) { onDismiss(); onDelete() }
    }
}

@Composable
private fun MenuItem(
    labelRes: Int,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(labelRes)) },
        leadingIcon = { Icon(icon, contentDescription = null) },
        onClick = onClick,
    )
}

private val REPLY_THRESHOLD = 64.dp
