package com.slopnotes.app.domain.markdown

import com.slopnotes.app.domain.export.TagParser
import com.slopnotes.app.domain.links.LinkTitleParser

/** Block-level elements parsed from a note's raw text. */
sealed interface MarkdownBlock {
    data class Paragraph(val text: String) : MarkdownBlock
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Blockquote(val text: String) : MarkdownBlock
    data class CodeBlock(val code: String, val language: String?) : MarkdownBlock
    data class ChecklistItem(val lineIndex: Int, val checked: Boolean, val text: String) : MarkdownBlock
}

/** Inline formatting tokens inside paragraphs, headings, blockquotes, and checklist items. */
sealed interface InlineToken {
    data class Plain(val text: String) : InlineToken
    data class Bold(val children: List<InlineToken>) : InlineToken
    data class Italic(val children: List<InlineToken>) : InlineToken
    data class Strikethrough(val children: List<InlineToken>) : InlineToken
    data class Code(val text: String) : InlineToken
    data class Link(val label: String, val url: String) : InlineToken
    data class AutoUrl(val url: String) : InlineToken
    data class Tag(val tag: String) : InlineToken
}

/**
 * Lightweight pure-Kotlin Markdown parser with full compatibility for `#tags`, bare URLs,
 * and interactive `- [ ]` / `- [x]` checklists (preserving original 0-based `lineIndex`).
 */
object MarkdownParser {
    private val CHECKLIST_REGEX = Regex("^- \\[([ xX])\\] (.*)$")
    private val HEADING_REGEX = Regex("^(#{1,3}) (.+)$")
    private val BLOCKQUOTE_REGEX = Regex("^> ?(.*)$")
    private val FENCE_REGEX = Regex("^```([^\\s`]*)\\s*$")
    private val MARKDOWN_LINK_REGEX = Regex("\\[([^\\]\\n]+)\\]\\((https?://[^)\\s]+)\\)")

    fun parseBlocks(rawText: String): List<MarkdownBlock> {
        if (rawText.isEmpty()) return emptyList()
        val lines = rawText.split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        val paragraphBuf = mutableListOf<String>()
        val quoteBuf = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraphBuf.isNotEmpty()) {
                blocks += MarkdownBlock.Paragraph(paragraphBuf.joinToString("\n"))
                paragraphBuf.clear()
            }
        }

        fun flushQuote() {
            if (quoteBuf.isNotEmpty()) {
                blocks += MarkdownBlock.Blockquote(quoteBuf.joinToString("\n"))
                quoteBuf.clear()
            }
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]

            val fenceMatch = FENCE_REGEX.matchEntire(line)
            if (fenceMatch != null) {
                flushParagraph()
                flushQuote()
                val lang = fenceMatch.groupValues[1].takeIf { it.isNotBlank() }
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size) {
                    if (lines[i].trim() == "```") {
                        i++
                        break
                    }
                    codeLines += lines[i]
                    i++
                }
                blocks += MarkdownBlock.CodeBlock(code = codeLines.joinToString("\n"), language = lang)
                continue
            }

            val checklistMatch = CHECKLIST_REGEX.matchEntire(line)
            if (checklistMatch != null) {
                flushParagraph()
                flushQuote()
                blocks += MarkdownBlock.ChecklistItem(
                    lineIndex = i,
                    checked = checklistMatch.groupValues[1].equals("x", ignoreCase = true),
                    text = checklistMatch.groupValues[2],
                )
                i++
                continue
            }

            val headingMatch = HEADING_REGEX.matchEntire(line)
            if (headingMatch != null) {
                flushParagraph()
                flushQuote()
                blocks += MarkdownBlock.Heading(
                    level = headingMatch.groupValues[1].length,
                    text = headingMatch.groupValues[2],
                )
                i++
                continue
            }

            val quoteMatch = BLOCKQUOTE_REGEX.matchEntire(line)
            if (quoteMatch != null) {
                flushParagraph()
                quoteBuf += quoteMatch.groupValues[1]
                i++
                continue
            }

            flushQuote()
            paragraphBuf += line
            i++
        }

        flushParagraph()
        flushQuote()
        return blocks
    }

    fun parseInline(text: String): List<InlineToken> {
        if (text.isEmpty()) return emptyList()
        val tokens = mutableListOf<InlineToken>()
        val plainBuf = StringBuilder()

        fun flushPlain() {
            if (plainBuf.isNotEmpty()) {
                tokens += InlineToken.Plain(plainBuf.toString())
                plainBuf.setLength(0)
            }
        }

        val urlMatchesByStart = LinkTitleParser.findUrls(text).associateBy { it.range.first }
        val tagMatchesByStart = TagParser.findTags(text).associateBy { it.range.first }

        var i = 0
        val len = text.length
        while (i < len) {
            val c = text[i]

            // Inline code: `...` (content is literal)
            if (c == '`') {
                val close = text.indexOf('`', startIndex = i + 1)
                if (close > i + 1) {
                    flushPlain()
                    tokens += InlineToken.Code(text.substring(i + 1, close))
                    i = close + 1
                    continue
                }
            }

            // Markdown link: [label](https://...)
            if (c == '[') {
                val linkMatch = MARKDOWN_LINK_REGEX.matchAt(text, i)
                if (linkMatch != null) {
                    flushPlain()
                    tokens += InlineToken.Link(
                        label = linkMatch.groupValues[1],
                        url = linkMatch.groupValues[2],
                    )
                    i = linkMatch.range.last + 1
                    continue
                }
            }

            // Bare URL
            val urlMatch = urlMatchesByStart[i]
            if (urlMatch != null) {
                flushPlain()
                tokens += InlineToken.AutoUrl(urlMatch.url)
                i = urlMatch.range.last + 1
                continue
            }

            // Bold: **...**
            if (c == '*' && i + 1 < len && text[i + 1] == '*') {
                val close = findClosingDouble(text, i + 2, '*')
                if (close != -1 && close > i + 2) {
                    flushPlain()
                    tokens += InlineToken.Bold(parseInline(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }

            // Bold: __...__ (require non-word boundary outside)
            if (c == '_' && i + 1 < len && text[i + 1] == '_' && isWordBoundaryBefore(text, i)) {
                val close = findClosingDoubleUnderscore(text, i + 2)
                if (close != -1 && close > i + 2) {
                    flushPlain()
                    tokens += InlineToken.Bold(parseInline(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }

            // Strikethrough: ~~...~~
            if (c == '~' && i + 1 < len && text[i + 1] == '~') {
                val close = findClosingDouble(text, i + 2, '~')
                if (close != -1 && close > i + 2) {
                    flushPlain()
                    tokens += InlineToken.Strikethrough(parseInline(text.substring(i + 2, close)))
                    i = close + 2
                    continue
                }
            }

            // Italic: *...*
            if (c == '*' && (i + 1 < len && !text[i + 1].isWhitespace() && text[i + 1] != '*')) {
                val close = findClosingSingleStar(text, i + 1)
                if (close != -1 && close > i + 1) {
                    flushPlain()
                    tokens += InlineToken.Italic(parseInline(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }

            // Italic: _..._ (require non-word boundaries so snake_case is preserved)
            if (c == '_' && isWordBoundaryBefore(text, i) && i + 1 < len && !text[i + 1].isWhitespace() && text[i + 1] != '_') {
                val close = findClosingSingleUnderscore(text, i + 1)
                if (close != -1 && close > i + 1) {
                    flushPlain()
                    tokens += InlineToken.Italic(parseInline(text.substring(i + 1, close)))
                    i = close + 1
                    continue
                }
            }

            // #tag
            if (c == '#') {
                val tagMatch = tagMatchesByStart[i]
                if (tagMatch != null) {
                    flushPlain()
                    tokens += InlineToken.Tag(text.substring(tagMatch.range))
                    i = tagMatch.range.last + 1
                    continue
                }
            }

            plainBuf.append(c)
            i++
        }

        flushPlain()
        return tokens
    }

    private fun isWordChar(c: Char): Boolean = c.isLetterOrDigit() || c == '_'

    private fun isWordBoundaryBefore(text: String, index: Int): Boolean =
        index == 0 || !isWordChar(text[index - 1])

    private fun isWordBoundaryAfter(text: String, endExclusive: Int): Boolean =
        endExclusive >= text.length || !isWordChar(text[endExclusive])

    private fun findClosingDouble(text: String, from: Int, marker: Char): Int {
        var i = from
        while (i + 1 < text.length) {
            if (text[i] == '`' ) {
                val close = text.indexOf('`', i + 1)
                if (close != -1) {
                    i = close + 1
                    continue
                }
            }
            if (text[i] == marker && text[i + 1] == marker && !text[i - 1].isWhitespace()) {
                return i
            }
            i++
        }
        return -1
    }

    private fun findClosingDoubleUnderscore(text: String, from: Int): Int {
        var i = from
        while (i + 1 < text.length) {
            if (text[i] == '`') {
                val close = text.indexOf('`', i + 1)
                if (close != -1) {
                    i = close + 1
                    continue
                }
            }
            if (text[i] == '_' && text[i + 1] == '_' && !text[i - 1].isWhitespace() && isWordBoundaryAfter(text, i + 2)) {
                return i
            }
            i++
        }
        return -1
    }

    private fun findClosingSingleStar(text: String, from: Int): Int {
        var i = from
        while (i < text.length) {
            if (text[i] == '`') {
                val close = text.indexOf('`', i + 1)
                if (close != -1) {
                    i = close + 1
                    continue
                }
            }
            if (text[i] == '*') {
                // Skip ** pairs inside italic search
                if (i + 1 < text.length && text[i + 1] == '*') {
                    i += 2
                    continue
                }
                if (!text[i - 1].isWhitespace()) {
                    return i
                }
            }
            i++
        }
        return -1
    }

    private fun findClosingSingleUnderscore(text: String, from: Int): Int {
        var i = from
        while (i < text.length) {
            if (text[i] == '`') {
                val close = text.indexOf('`', i + 1)
                if (close != -1) {
                    i = close + 1
                    continue
                }
            }
            if (text[i] == '_') {
                if (i + 1 < text.length && text[i + 1] == '_') {
                    i += 2
                    continue
                }
                if (!text[i - 1].isWhitespace() && isWordBoundaryAfter(text, i + 1)) {
                    return i
                }
            }
            i++
        }
        return -1
    }
}
