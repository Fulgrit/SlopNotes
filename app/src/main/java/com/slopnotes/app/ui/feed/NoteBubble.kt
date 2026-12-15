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
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.slopnotes.app.R
import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.prefs.BubbleAlignment
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.domain.checklist.ChecklistHelper
import com.slopnotes.app.domain.checklist.NoteLine
import com.slopnotes.app.domain.export.TagParser
import com.slopnotes.app.domain.links.LinkTitleParser
import com.slopnotes.app.domain.media.MediaStorageManager
import com.slopnotes.app.ui.theme.LocalBubbleDensity
import com.slopnotes.app.ui.theme.LocalDyslexiaMode
import com.slopnotes.app.ui.theme.LocalReduceMotion
import com.slopnotes.app.ui.theme.StatusModified
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteBubble(
    note: NoteEntity,
    parent: NoteEntity?,
    attachments: List<AttachmentEntity>,
    mediaManager: MediaStorageManager,
    highlighted: Boolean,
    isFresh: Boolean,
    alignment: BubbleAlignment,
    categories: List<String>,
    selectionMode: Boolean,
    isSelected: Boolean,
    onTagClick: (String) -> Unit,
    onQuoteClick: (NoteEntity) -> Unit,
    onImageClick: (Int) -> Unit,
    onToggleChecklistLine: (Int) -> Unit,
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

    // Enter animation for a just-sent note: slides up from below in ~180 ms (skipped when reduceMotion is on).
    val enter = remember { Animatable(if (isFresh && !reduceMotion) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (enter.value > 0f) enter.animateTo(0f, tween(durationMillis = 180))
    }

    // Reply swipe goes toward the screen center: right for LEFT-aligned bubbles, left for RIGHT-aligned ones.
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
                            clickable = !selectionMode,
                            onImageClick = onImageClick,
                        )
                    }
                    if (note.text.isNotBlank()) {
                        NoteBody(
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
    clickable: Boolean,
    onImageClick: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (attachments.size == 1) {
            val att = attachments.first()
            val file = remember(att.localPath) { mediaManager.resolveFile(att.localPath) }
            AsyncImage(
                model = file,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 220.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .then(if (clickable) Modifier.clickable { onImageClick(0) } else Modifier),
            )
        } else {
            val rows = remember(attachments) { attachments.withIndex().chunked(2) }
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
                                .then(if (clickable) Modifier.clickable { onImageClick(index) } else Modifier),
                        )
                    }
                    if (row.size == 1) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private sealed interface BodyBlock {
    data class TextBlock(val text: String) : BodyBlock
    data class ChecklistBlock(val line: NoteLine.Checklist) : BodyBlock
}

@Composable
private fun NoteBody(
    text: String,
    selectionMode: Boolean,
    onTagClick: (String) -> Unit,
    onToggleChecklistLine: (Int) -> Unit,
) {
    val blocks = remember(text) {
        val parsed = ChecklistHelper.parseLines(text)
        val out = mutableListOf<BodyBlock>()
        val plainBuffer = mutableListOf<String>()
        fun flushPlain() {
            if (plainBuffer.isNotEmpty()) {
                out += BodyBlock.TextBlock(plainBuffer.joinToString("\n"))
                plainBuffer.clear()
            }
        }
        for (line in parsed) {
            when (line) {
                is NoteLine.Plain -> plainBuffer += line.text
                is NoteLine.Checklist -> {
                    flushPlain()
                    out += BodyBlock.ChecklistBlock(line)
                }
            }
        }
        flushPlain()
        out
    }

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        blocks.forEach { block ->
            when (block) {
                is BodyBlock.TextBlock -> NoteRichText(
                    text = block.text,
                    onTagClick = onTagClick,
                    linksEnabled = !selectionMode,
                )
                is BodyBlock.ChecklistBlock -> ChecklistRow(
                    line = block.line,
                    enabled = !selectionMode,
                    onToggle = { onToggleChecklistLine(block.line.lineIndex) },
                    onTagClick = onTagClick,
                )
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    line: NoteLine.Checklist,
    enabled: Boolean,
    onToggle: () -> Unit,
    onTagClick: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .then(if (enabled) Modifier.clickable(onClick = onToggle) else Modifier)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Checkbox(
            checked = line.checked,
            onCheckedChange = if (enabled) { _ -> onToggle() } else null,
            modifier = Modifier.size(20.dp),
        )
        NoteRichText(
            text = line.text,
            onTagClick = onTagClick,
            struckThrough = line.checked,
            linksEnabled = enabled,
            modifier = Modifier
                .weight(1f)
                .alpha(if (line.checked) 0.6f else 1f),
        )
    }
}

@Composable
private fun NoteRichText(
    text: String,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    struckThrough: Boolean = false,
    linksEnabled: Boolean = true,
) {
    val tagColor = MaterialTheme.colorScheme.primary
    val linkColor = MaterialTheme.colorScheme.tertiary
    val uriHandler = LocalUriHandler.current
    val currentOnTagClick by rememberUpdatedState(onTagClick)

    val annotated = remember(text, tagColor, linkColor, linksEnabled) {
        val urlMatches = LinkTitleParser.findUrls(text)
        val tagMatches = TagParser.findTags(text).filter { tagMatch ->
            urlMatches.none { urlMatch ->
                tagMatch.range.first >= urlMatch.range.first && tagMatch.range.last <= urlMatch.range.last
            }
        }
        buildAnnotatedString {
            append(text)
            urlMatches.forEach { match ->
                val urlStyle = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                if (linksEnabled) {
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = match.url,
                            styles = TextLinkStyles(urlStyle),
                            linkInteractionListener = { runCatching { uriHandler.openUri(match.url) } },
                        ),
                        start = match.range.first,
                        end = match.range.last + 1,
                    )
                } else {
                    addStyle(urlStyle, start = match.range.first, end = match.range.last + 1)
                }
            }
            tagMatches.forEach { match ->
                val tagStyle = SpanStyle(color = tagColor, fontWeight = FontWeight.Medium)
                if (linksEnabled) {
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = match.tag,
                            styles = TextLinkStyles(tagStyle),
                            linkInteractionListener = { currentOnTagClick(match.tag) },
                        ),
                        start = match.range.first,
                        end = match.range.last + 1,
                    )
                } else {
                    addStyle(tagStyle, start = match.range.first, end = match.range.last + 1)
                }
            }
        }
    }
    val dyslexiaMode = LocalDyslexiaMode.current
    val bodyStyle = MaterialTheme.typography.bodyLarge
    Text(
        text = annotated,
        style = bodyStyle.copy(
            letterSpacing = if (dyslexiaMode) bodyStyle.letterSpacing else 0.sp,
            textDecoration = if (struckThrough) TextDecoration.LineThrough else TextDecoration.None,
        ),
        modifier = modifier,
    )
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
            text = parent?.let { it.text.ifBlank { stringResource(R.string.note_photo_only_preview) } }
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
