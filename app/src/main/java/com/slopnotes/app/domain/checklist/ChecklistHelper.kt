package com.slopnotes.app.domain.checklist

/** Result of a programmatic text change together with the updated cursor offset. */
data class TextEdit(val text: String, val cursor: Int)

/** A parsed line of a note body. */
sealed interface NoteLine {
    val lineIndex: Int

    data class Plain(override val lineIndex: Int, val text: String) : NoteLine
    data class Checklist(override val lineIndex: Int, val checked: Boolean, val text: String) : NoteLine
}

object ChecklistHelper {
    const val UNCHECKED_PREFIX = "- [ ] "
    const val CHECKED_PREFIX = "- [x] "
    private val CHECKLIST_REGEX = Regex("^- \\[([ xX])\\] (.*)$")

    /**
     * Toggles the `- [ ] ` prefix on the line containing [cursor].
     * Strips `- [ ] ` or `- [x] ` if already present; otherwise prepends `- [ ] `.
     */
    fun toggleChecklistOnCurrentLine(text: String, cursor: Int): TextEdit {
        val safeCursor = cursor.coerceIn(0, text.length)
        val lineStart = text.lastIndexOf('\n', startIndex = (safeCursor - 1).coerceAtLeast(0))
            .let { if (safeCursor == 0 || it < 0) 0 else it + 1 }
        val lineEnd = text.indexOf('\n', startIndex = lineStart).let { if (it < 0) text.length else it }
        val line = text.substring(lineStart, lineEnd)

        return if (CHECKLIST_REGEX.matches(line)) {
            val prefixLen = UNCHECKED_PREFIX.length
            val newText = text.removeRange(lineStart, lineStart + prefixLen)
            val newCursor = when {
                safeCursor <= lineStart -> lineStart
                safeCursor < lineStart + prefixLen -> lineStart
                else -> safeCursor - prefixLen
            }
            TextEdit(newText, newCursor)
        } else {
            val newText = text.substring(0, lineStart) + UNCHECKED_PREFIX + text.substring(lineStart)
            TextEdit(newText, safeCursor + UNCHECKED_PREFIX.length)
        }
    }

    /**
     * Inspects a single-newline insertion from ([oldText], [oldCursor]) to ([newText], [newCursor]).
     * Returns an adjusted [TextEdit] when continuing or exiting a checklist, or `null` otherwise.
     */
    fun handleInputChange(
        oldText: String,
        oldCursor: Int,
        newText: String,
        newCursor: Int,
    ): TextEdit? {
        if (newText.length != oldText.length + 1) return null
        val insertPos = newCursor - 1
        if (insertPos < 0 || insertPos >= newText.length || newText[insertPos] != '\n') return null
        // Verify this edit was a pure insertion of '\n' at insertPos.
        if (oldText.substring(0, insertPos) != newText.substring(0, insertPos)) return null
        if (oldText.substring(insertPos) != newText.substring(insertPos + 1)) return null

        val prevLineStart = newText.lastIndexOf('\n', startIndex = (insertPos - 1).coerceAtLeast(0))
            .let { if (insertPos == 0 || it < 0) 0 else it + 1 }
        val prevLine = newText.substring(prevLineStart, insertPos)
        val match = CHECKLIST_REGEX.matchEntire(prevLine) ?: return null
        val itemBody = match.groupValues[2]

        return if (itemBody.isEmpty()) {
            // Empty checklist item: strip the prefix and the inserted newline, leaving a plain empty line.
            val cleaned = newText.removeRange(prevLineStart, insertPos + 1)
            TextEdit(cleaned, prevLineStart)
        } else {
            // Non-empty checklist item: automatically start the next item on the new line.
            val updated = newText.substring(0, newCursor) + UNCHECKED_PREFIX + newText.substring(newCursor)
            TextEdit(updated, newCursor + UNCHECKED_PREFIX.length)
        }
    }

    fun parseLines(text: String): List<NoteLine> {
        if (text.isEmpty()) return emptyList()
        return text.split('\n').mapIndexed { index, raw ->
            val match = CHECKLIST_REGEX.matchEntire(raw)
            if (match != null) {
                NoteLine.Checklist(
                    lineIndex = index,
                    checked = match.groupValues[1].equals("x", ignoreCase = true),
                    text = match.groupValues[2],
                )
            } else {
                NoteLine.Plain(index, raw)
            }
        }
    }

    /** Toggles `- [ ] ` <-> `- [x] ` on [lineIndex] and returns the updated text. */
    fun toggleLineCheckbox(text: String, lineIndex: Int): String {
        val lines = text.split('\n').toMutableList()
        if (lineIndex !in lines.indices) return text
        val match = CHECKLIST_REGEX.matchEntire(lines[lineIndex]) ?: return text
        val nextPrefix = if (match.groupValues[1].equals("x", ignoreCase = true)) {
            UNCHECKED_PREFIX
        } else {
            CHECKED_PREFIX
        }
        lines[lineIndex] = nextPrefix + match.groupValues[2]
        return lines.joinToString("\n")
    }
}
