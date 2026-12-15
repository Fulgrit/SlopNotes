package com.slopnotes.app.domain.links

data class UrlMatch(val range: IntRange, val url: String)

object LinkTitleParser {
    private val URL_REGEX = Regex("https?://[^\\s<>\"'\\]\\)]+(?:\\([^\\s<>\"'\\)]*\\)[^\\s<>\"'\\]\\)]*)*")
    private val MARKDOWN_LINK_URL_REGEX = Regex("\\[[^\\]]*\\]\\((https?://[^)\\s]+)\\)")
    private val TITLE_REGEX = Regex("<title\\b[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val NUMERIC_ENTITY_REGEX = Regex("&#(x?[0-9a-fA-F]+);")
    private val TRAILING_PUNCTUATION = setOf('.', ',', '!', '?', ';', ':')

    fun findUrls(text: String): List<UrlMatch> =
        URL_REGEX.findAll(text).mapNotNull { match ->
            var end = match.range.last
            var candidate = match.value
            while (candidate.isNotEmpty() && candidate.last() in TRAILING_PUNCTUATION) {
                candidate = candidate.dropLast(1)
                end--
            }
            if (candidate.isEmpty()) null else UrlMatch(match.range.first..end, candidate)
        }.toList()

    fun extractUrls(text: String): List<String> = findUrls(text).map { it.url }.distinct()

    /** Extracts `<title>...</title>` from an HTML document, decodes basic entities and collapses whitespace. */
    fun extractTitle(html: String): String? {
        val raw = TITLE_REGEX.find(html)?.groupValues?.get(1) ?: return null
        val decoded = decodeHtmlEntities(raw).replace(Regex("\\s+"), " ").trim()
        return decoded.takeIf { it.isNotEmpty() }
    }

    /**
     * Replaces bare URLs in [text] with `[Title](url)` whenever [titles] contains a non-blank title for the URL.
     * URLs already wrapped in Markdown `[label](url)` syntax are left untouched.
     * When the same title already appears immediately before the URL (on the same line or on the
     * immediately preceding non-empty line, compared trimmed and case-insensitively), it is merged
     * into the single `[Title](url)` link instead of being duplicated.
     */
    fun replaceBareUrls(text: String, titles: Map<String, String>): String {
        if (titles.isEmpty()) return text
        val wrappedRanges = MARKDOWN_LINK_URL_REGEX.findAll(text).map { it.groups[1]!!.range }.toList()
        val matches = findUrls(text).filter { urlMatch ->
            val title = titles[urlMatch.url]
            !title.isNullOrBlank() && wrappedRanges.none { wrapped ->
                urlMatch.range.first >= wrapped.first && urlMatch.range.last <= wrapped.last
            }
        }
        if (matches.isEmpty()) return text

        val sb = StringBuilder(text.length)
        var cursor = 0
        for (match in matches) {
            val rawTitle = titles.getValue(match.url)
            val replaceStart = findDeduplicatedStart(text, cursor, match.range.first, rawTitle)
            sb.append(text, cursor, replaceStart)
            val safeTitle = rawTitle
                .replace("[", "\\[")
                .replace("]", "\\]")
            sb.append('[').append(safeTitle).append("](").append(match.url).append(')')
            cursor = match.range.last + 1
        }
        sb.append(text, cursor, text.length)
        return sb.toString()
    }

    private fun findDeduplicatedStart(
        text: String,
        cursor: Int,
        urlStart: Int,
        rawTitle: String,
    ): Int {
        val normalizedTitle = normalizeTitle(rawTitle)
        if (normalizedTitle.isEmpty() || urlStart <= cursor) return urlStart

        val lineStart = if (urlStart == 0) {
            0
        } else {
            val prevNewline = text.lastIndexOf('\n', urlStart - 1)
            if (prevNewline < cursor) cursor else prevNewline + 1
        }

        val beforeOnLine = text.substring(lineStart, urlStart)
        if (beforeOnLine.isNotBlank()) {
            val wordsPattern = normalizedTitle.split(' ').joinToString("\\s+") { Regex.escape(it) }
            val trailingTitleRegex = Regex("(?:^|\\s)($wordsPattern)\\s*$", RegexOption.IGNORE_CASE)
            val titleMatch = trailingTitleRegex.find(beforeOnLine)
            if (titleMatch != null) {
                val group = titleMatch.groups[1]
                if (group != null) return lineStart + group.range.first
            }
            return urlStart
        }

        var scanEnd = lineStart - 1
        while (scanEnd > cursor) {
            val prevNewline = text.lastIndexOf('\n', scanEnd - 1)
            val prevLineStart = if (prevNewline < cursor) cursor else prevNewline + 1
            val prevLine = text.substring(prevLineStart, scanEnd)
            if (prevLine.isNotBlank()) {
                if (normalizeTitle(prevLine).equals(normalizedTitle, ignoreCase = true)) {
                    var nonWs = prevLineStart
                    while (nonWs < scanEnd && text[nonWs].isWhitespace()) nonWs++
                    return nonWs
                }
                return urlStart
            }
            scanEnd = prevLineStart - 1
        }
        return urlStart
    }

    private fun normalizeTitle(value: String): String =
        value.replace(Regex("\\s+"), " ").trim()

    private fun decodeHtmlEntities(raw: String): String {
        val named = raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
        return NUMERIC_ENTITY_REGEX.replace(named) { m ->
            val token = m.groupValues[1]
            val code = if (token.startsWith("x", ignoreCase = true)) {
                token.drop(1).toIntOrNull(16)
            } else {
                token.toIntOrNull(10)
            }
            if (code != null && Character.isValidCodePoint(code)) {
                String(Character.toChars(code))
            } else {
                m.value
            }
        }
    }
}
