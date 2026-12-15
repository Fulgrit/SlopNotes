package com.slopnotes.app.domain.export

/** A `#tag` occurrence inside a text. [range] includes the leading `#`; [tag] is normalized (lowercase, with `#`). */
data class TagMatch(val range: IntRange, val tag: String)

/**
 * The tag currently being typed at the cursor: [start] is the index of `#`,
 * [end] is the exclusive end of the whole tag word, [prefix] is the text between `#` and the cursor.
 */
data class TagQuery(val start: Int, val end: Int, val prefix: String)

object TagParser {
    private val TAG_REGEX = Regex("(?<![\\p{L}\\p{N}_])#[\\p{L}\\p{N}_-]+")

    fun normalize(tag: String): String = "#" + tag.removePrefix("#").lowercase()

    fun findTags(text: String): List<TagMatch> =
        TAG_REGEX.findAll(text).map { TagMatch(it.range, normalize(it.value)) }.toList()

    /** Distinct normalized tags in order of first appearance. */
    fun extractTags(text: String): List<String> = findTags(text).map { it.tag }.distinct()

    private fun isTagChar(c: Char) = c.isLetterOrDigit() || c == '_' || c == '-'

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '_'

    /** Returns the tag being typed when [cursor] is inside a word that starts with `#`, otherwise null. */
    fun tagQueryAt(text: String, cursor: Int): TagQuery? {
        if (cursor < 0 || cursor > text.length) return null
        var i = cursor
        while (i > 0 && isTagChar(text[i - 1])) i--
        if (i == 0 || text[i - 1] != '#') return null
        val hashIndex = i - 1
        if (hashIndex > 0 && isWordChar(text[hashIndex - 1])) return null
        var end = cursor
        while (end < text.length && isTagChar(text[end])) end++
        return TagQuery(hashIndex, end, text.substring(i, cursor))
    }

    /**
     * Replaces the tag word at the cursor with [tag] followed by a space.
     * Returns the new text and the new cursor position, or null if the cursor is not in a tag.
     */
    fun applySuggestion(text: String, cursor: Int, tag: String): Pair<String, Int>? {
        val query = tagQueryAt(text, cursor) ?: return null
        val insertion = "$tag "
        val newText = text.substring(0, query.start) + insertion + text.substring(query.end)
        return newText to (query.start + insertion.length)
    }
}
