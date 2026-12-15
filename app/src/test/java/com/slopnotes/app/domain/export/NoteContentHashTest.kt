package com.slopnotes.app.domain.export

import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.domain.checklist.ChecklistHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class NoteContentHashTest {

    @Test
    fun `hash is deterministic and insensitive to category and attachment ordering`() {
        val h1 = NoteContentHash.compute(
            text = "Hello world",
            categories = CategoryCodec.encode(listOf("Work", "Ideas")),
            attachmentPaths = listOf("media/b.jpg", "media/a.jpg"),
        )
        val h2 = NoteContentHash.compute(
            text = "Hello world",
            categories = CategoryCodec.encode(listOf("Ideas", "Work")),
            attachmentPaths = listOf("media/a.jpg", "media/b.jpg"),
        )
        assertEquals(h1, h2)
    }

    @Test
    fun `hash changes when text, categories, or attachments change`() {
        val base = NoteContentHash.compute(
            text = "Hello",
            categories = CategoryCodec.encode(listOf("Work")),
            attachmentPaths = listOf("media/a.jpg"),
        )
        assertNotEquals(
            base,
            NoteContentHash.compute("Hello!", CategoryCodec.encode(listOf("Work")), listOf("media/a.jpg")),
        )
        assertNotEquals(
            base,
            NoteContentHash.compute("Hello", CategoryCodec.encode(listOf("Ideas")), listOf("media/a.jpg")),
        )
        assertNotEquals(
            base,
            NoteContentHash.compute("Hello", CategoryCodec.encode(listOf("Work")), listOf("media/b.jpg")),
        )
    }

    @Test
    fun `toggling checklist item back and forth transitions EXPORTED to MODIFIED and back to EXPORTED`() {
        val original = "Groceries\n- [ ] Milk\n- [ ] Bread"
        val categories = CategoryCodec.encode(listOf("Tasks"))
        val attachments = emptyList<String>()
        val exportedHash = NoteContentHash.compute(original, categories, attachments)

        // Toggle line 1: "- [ ] Milk" -> "- [x] Milk"
        val checked = ChecklistHelper.toggleLineCheckbox(original, 1)
        val checkedHash = NoteContentHash.compute(checked, categories, attachments)
        val afterCheck = NoteContentHash.resolveStatusAfterEdit(
            currentStatus = NoteStatus.EXPORTED,
            exportedHash = exportedHash,
            newHash = checkedHash,
        )
        assertEquals(NoteStatus.MODIFIED, afterCheck)

        // Toggle line 1 back: "- [x] Milk" -> "- [ ] Milk"
        val unchecked = ChecklistHelper.toggleLineCheckbox(checked, 1)
        assertEquals(original, unchecked)
        val uncheckedHash = NoteContentHash.compute(unchecked, categories, attachments)
        val afterUncheck = NoteContentHash.resolveStatusAfterEdit(
            currentStatus = afterCheck,
            exportedHash = exportedHash,
            newHash = uncheckedHash,
        )
        assertEquals(NoteStatus.EXPORTED, afterUncheck)
    }

    @Test
    fun `reverting category or text edits restores EXPORTED`() {
        val catsA = CategoryCodec.encode(listOf("Projects"))
        val catsB = CategoryCodec.encode(listOf("Projects", "Ideas"))
        val exportedHash = NoteContentHash.compute("Initial text", catsA, listOf("media/1.jpg"))

        val modifiedHash = NoteContentHash.compute("Initial text", catsB, listOf("media/1.jpg"))
        val status1 = NoteContentHash.resolveStatusAfterEdit(NoteStatus.EXPORTED, exportedHash, modifiedHash)
        assertEquals(NoteStatus.MODIFIED, status1)

        val revertedHash = NoteContentHash.compute("Initial text", catsA, listOf("media/1.jpg"))
        val status2 = NoteContentHash.resolveStatusAfterEdit(status1, exportedHash, revertedHash)
        assertEquals(NoteStatus.EXPORTED, status2)
    }

    @Test
    fun `NEW and SKIPPED statuses are unchanged and MODIFIED with null exportedHash stays MODIFIED`() {
        val hash = NoteContentHash.compute("text", "", emptyList())
        assertEquals(NoteStatus.NEW, NoteContentHash.resolveStatusAfterEdit(NoteStatus.NEW, null, hash))
        assertEquals(NoteStatus.SKIPPED, NoteContentHash.resolveStatusAfterEdit(NoteStatus.SKIPPED, null, hash))
        assertEquals(NoteStatus.MODIFIED, NoteContentHash.resolveStatusAfterEdit(NoteStatus.MODIFIED, null, hash))
    }
}
