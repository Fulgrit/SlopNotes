package com.slopnotes.app.domain.export

import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.NoteStatus
import java.security.MessageDigest

/**
 * Computes a deterministic SHA-256 hash of a note's exportable content (`text`, `categories`, `attachments`)
 * and resolves status transitions on edits.
 */
object NoteContentHash {

    fun compute(
        text: String,
        categories: String,
        attachmentPaths: List<String>,
    ): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun feed(chunk: String) {
            val bytes = chunk.toByteArray(Charsets.UTF_8)
            digest.update(bytes)
            digest.update(0)
        }
        feed(text)
        feed("CATS")
        CategoryCodec.decode(categories).sorted().forEach(::feed)
        feed("ATTS")
        attachmentPaths.sorted().forEach(::feed)
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /**
     * Resolves the note's status after an edit:
     * - `EXPORTED` becomes `MODIFIED` when the content hash differs from [exportedHash].
     * - `MODIFIED` reverts to `EXPORTED` when [exportedHash] is known and [newHash] matches it again.
     * - `NEW` and `SKIPPED` keep their status.
     */
    fun resolveStatusAfterEdit(
        currentStatus: NoteStatus,
        exportedHash: String?,
        newHash: String,
    ): NoteStatus = when (currentStatus) {
        NoteStatus.EXPORTED -> if (newHash != exportedHash) NoteStatus.MODIFIED else NoteStatus.EXPORTED
        NoteStatus.MODIFIED -> if (exportedHash != null && newHash == exportedHash) NoteStatus.EXPORTED else NoteStatus.MODIFIED
        NoteStatus.NEW, NoteStatus.SKIPPED -> currentStatus
    }
}
