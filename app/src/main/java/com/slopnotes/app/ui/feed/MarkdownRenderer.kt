package com.slopnotes.app.ui.feed

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.slopnotes.app.domain.export.TagParser
import com.slopnotes.app.domain.markdown.InlineToken
import com.slopnotes.app.domain.markdown.MarkdownBlock
import com.slopnotes.app.domain.markdown.MarkdownParser
import com.slopnotes.app.ui.theme.LocalDyslexiaMode

@Composable
internal fun MarkdownNoteBody(
    text: String,
    selectionMode: Boolean,
    onTagClick: (String) -> Unit,
    onToggleChecklistLine: (Int) -> Unit,
) {
    val blocks = remember(text) { MarkdownParser.parseBlocks(text) }
    val dyslexiaMode = LocalDyslexiaMode.current

    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Paragraph -> MarkdownInlineText(
                    text = block.text,
                    baseStyle = MaterialTheme.typography.bodyLarge,
                    onTagClick = onTagClick,
                    linksEnabled = !selectionMode,
                )
                is MarkdownBlock.Heading -> {
                    val headingStyle = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        2 -> MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        else -> MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                    }
                    MarkdownInlineText(
                        text = block.text,
                        baseStyle = headingStyle,
                        onTagClick = onTagClick,
                        linksEnabled = !selectionMode,
                    )
                }
                is MarkdownBlock.Blockquote -> {
                    val barColor = MaterialTheme.colorScheme.outline
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min)
                            .padding(vertical = 2.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .fillMaxHeight()
                                .background(barColor, RoundedCornerShape(2.dp)),
                        )
                        MarkdownInlineText(
                            text = block.text,
                            baseStyle = MaterialTheme.typography.bodyMedium.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontStyle = if (dyslexiaMode) FontStyle.Normal else FontStyle.Italic,
                            ),
                            onTagClick = onTagClick,
                            linksEnabled = !selectionMode,
                            modifier = Modifier.padding(start = 8.dp, top = 1.dp, bottom = 1.dp),
                        )
                    }
                }
                is MarkdownBlock.CodeBlock -> {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                    ) {
                        Text(
                            text = block.code,
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurface,
                            ),
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                        )
                    }
                }
                is MarkdownBlock.ChecklistItem -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .then(
                                if (!selectionMode) {
                                    Modifier.clickable { onToggleChecklistLine(block.lineIndex) }
                                } else {
                                    Modifier
                                },
                            )
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Checkbox(
                            checked = block.checked,
                            onCheckedChange = if (!selectionMode) {
                                { _ -> onToggleChecklistLine(block.lineIndex) }
                            } else {
                                null
                            },
                            modifier = Modifier.size(20.dp),
                        )
                        MarkdownInlineText(
                            text = block.text,
                            baseStyle = MaterialTheme.typography.bodyLarge,
                            onTagClick = onTagClick,
                            struckThrough = block.checked,
                            linksEnabled = !selectionMode,
                            modifier = Modifier
                                .weight(1f)
                                .alpha(if (block.checked) 0.6f else 1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun MarkdownInlineText(
    text: String,
    baseStyle: TextStyle,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    struckThrough: Boolean = false,
    linksEnabled: Boolean = true,
) {
    val tagColor = MaterialTheme.colorScheme.primary
    val linkColor = MaterialTheme.colorScheme.tertiary
    val codeBgColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.85f)
    val dyslexiaMode = LocalDyslexiaMode.current
    val uriHandler = LocalUriHandler.current
    val currentOnTagClick = rememberUpdatedState(onTagClick)

    val annotated = remember(text, tagColor, linkColor, codeBgColor, dyslexiaMode, linksEnabled) {
        val tokens = MarkdownParser.parseInline(text)
        buildAnnotatedString {
            appendTokens(
                tokens = tokens,
                tagColor = tagColor,
                linkColor = linkColor,
                codeBgColor = codeBgColor,
                dyslexiaMode = dyslexiaMode,
                linksEnabled = linksEnabled,
                onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                onTagClick = { raw -> currentOnTagClick.value(TagParser.normalize(raw)) },
            )
        }
    }

    Text(
        text = annotated,
        style = baseStyle.copy(
            letterSpacing = if (dyslexiaMode) baseStyle.letterSpacing else 0.sp,
            textDecoration = if (struckThrough) TextDecoration.LineThrough else TextDecoration.None,
        ),
        modifier = modifier,
    )
}

private fun AnnotatedString.Builder.appendTokens(
    tokens: List<InlineToken>,
    tagColor: Color,
    linkColor: Color,
    codeBgColor: Color,
    dyslexiaMode: Boolean,
    linksEnabled: Boolean,
    onOpenUrl: (String) -> Unit,
    onTagClick: (String) -> Unit,
) {
    for (token in tokens) {
        when (token) {
            is InlineToken.Plain -> append(token.text)
            is InlineToken.Bold -> {
                val start = length
                appendTokens(token.children, tagColor, linkColor, codeBgColor, dyslexiaMode, linksEnabled, onOpenUrl, onTagClick)
                addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, length)
            }
            is InlineToken.Italic -> {
                val start = length
                appendTokens(token.children, tagColor, linkColor, codeBgColor, dyslexiaMode, linksEnabled, onOpenUrl, onTagClick)
                if (!dyslexiaMode) {
                    addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
                }
            }
            is InlineToken.Strikethrough -> {
                val start = length
                appendTokens(token.children, tagColor, linkColor, codeBgColor, dyslexiaMode, linksEnabled, onOpenUrl, onTagClick)
                addStyle(SpanStyle(textDecoration = TextDecoration.LineThrough), start, length)
            }
            is InlineToken.Code -> {
                val start = length
                append(token.text)
                addStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = codeBgColor,
                    ),
                    start,
                    length,
                )
            }
            is InlineToken.Link -> {
                val start = length
                append(token.label)
                val style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                if (linksEnabled) {
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = token.url,
                            styles = TextLinkStyles(style),
                            linkInteractionListener = { onOpenUrl(token.url) },
                        ),
                        start = start,
                        end = length,
                    )
                } else {
                    addStyle(style, start, length)
                }
            }
            is InlineToken.AutoUrl -> {
                val start = length
                append(token.url)
                val style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)
                if (linksEnabled) {
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = token.url,
                            styles = TextLinkStyles(style),
                            linkInteractionListener = { onOpenUrl(token.url) },
                        ),
                        start = start,
                        end = length,
                    )
                } else {
                    addStyle(style, start, length)
                }
            }
            is InlineToken.Tag -> {
                val start = length
                append(token.tag)
                val style = SpanStyle(color = tagColor, fontWeight = FontWeight.Medium)
                if (linksEnabled) {
                    addLink(
                        LinkAnnotation.Clickable(
                            tag = token.tag,
                            styles = TextLinkStyles(style),
                            linkInteractionListener = { onTagClick(token.tag) },
                        ),
                        start = start,
                        end = length,
                    )
                } else {
                    addStyle(style, start, length)
                }
            }
        }
    }
}
