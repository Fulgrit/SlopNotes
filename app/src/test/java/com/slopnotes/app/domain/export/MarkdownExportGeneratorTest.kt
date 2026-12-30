package com.slopnotes.app.domain.export

import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.AttachmentType
import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.db.categoryList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset

class MarkdownExportGeneratorTest {
    private val zone = ZoneOffset.UTC
    private val base = Instant.parse("2026-12-12T10:00:00Z").toEpochMilli()
    private val minute = 60_000L

    private val strings = ExportStrings(
        mainTemplate = "HEAD\n{{CATEGORIES_LIST}}\nExport #{{EXPORT_NUMBER}} {{EXPORT_TIMESTAMP}} count={{NOTES_COUNT}}",
        contextTemplate = "---\nCONTEXT\n{{CONTEXT_NOTES}}",
        notesTemplate = "---\nNEW\n{{NOTES_BODY}}",
        noCategories = "(none)",
        attachmentsLabel = "Attachments",
    )

    private fun note(
        id: Long,
        text: String = "note $id",
        status: NoteStatus = NoteStatus.NEW,
        replyTo: Long? = null,
        minutes: Long = id,
        deleted: Boolean = false,
        categories: List<String> = emptyList(),
        exportedHash: String? = null,
    ) = NoteEntity(
        id = id,
        text = text,
        replyToId = replyTo,
        status = status,
        createdAt = base + minutes * minute,
        updatedAt = base + minutes * minute,
        deletedAt = if (deleted) base else null,
        categories = CategoryCodec.encode(categories),
        exportedHash = exportedHash,
    )

    private fun generate(notes: List<NoteEntity>, tag: String? = null, categories: List<String> = emptyList()) =
        MarkdownExportGenerator.generate(
            allNotes = notes,
            tagFilter = tag,
            exportNumber = 3,
            exportTimeMillis = base,
            categories = categories,
            strings = strings,
            zone = zone,
        )

    @Test
    fun `delta selects only new and modified active notes ordered by createdAt`() {
        val notes = listOf(
            note(1, status = NoteStatus.EXPORTED),
            note(2, status = NoteStatus.SKIPPED),
            note(3, status = NoteStatus.MODIFIED, minutes = 30),
            note(4, status = NoteStatus.NEW, minutes = 10),
            note(5, status = NoteStatus.NEW, deleted = true),
        )
        val result = generate(notes)
        assertEquals(listOf(4L, 3L), result.notes.map { it.id })
        assertEquals(1, result.newCount)
        assertEquals(1, result.modifiedCount)
    }

    @Test
    fun `updated mark only for modified notes`() {
        val result = generate(listOf(note(1, status = NoteStatus.MODIFIED), note(2)))
        assertTrue(result.markdown.contains("- **[#1 | 12.12 10:01 | UPDATED]** note 1"))
        assertTrue(result.markdown.contains("- **[#2 | 12.12 10:02]** note 2"))
    }

    @Test
    fun `optional segments are omitted without empty separators`() {
        val line = MarkdownExportGenerator.formatNote(note(7, text = "plain"), zone, markUpdated = true)
        assertEquals("- **[#7 | 12.12 10:07]** plain", line)
        assertFalse(line.contains("| |"))
    }

    @Test
    fun `all segments are rendered in order`() {
        val n = note(9, text = "Buy #milk and #молоко", status = NoteStatus.MODIFIED, replyTo = 4)
        val line = MarkdownExportGenerator.formatNote(n, zone, markUpdated = true)
        assertEquals("- **[#9 | 12.12 10:09 | #milk #молоко | reply_to: #4 | UPDATED]** Buy #milk and #молоко", line)
    }

    @Test
    fun `multiline notes indent continuation lines by two spaces`() {
        val line = MarkdownExportGenerator.formatNote(note(1, text = "first\nsecond\r\nthird"), zone, true)
        assertEquals("- **[#1 | 12.12 10:01]** first\n  second\n  third", line)
    }

    @Test
    fun `exported parent is pulled into context once`() {
        val notes = listOf(
            note(1, status = NoteStatus.EXPORTED, text = "parent"),
            note(2, replyTo = 1),
            note(3, replyTo = 1),
        )
        val result = generate(notes)
        assertEquals(listOf(1L), result.contextNotes.map { it.id })
        assertEquals(1, Regex("CONTEXT").findAll(result.markdown).count())
        assertEquals(1, result.markdown.split("- **[#1 | ").size - 1)
        assertTrue(result.markdown.indexOf("CONTEXT") < result.markdown.indexOf("NEW"))
    }

    @Test
    fun `skipped parent goes to context but parent in the same export does not`() {
        val notes = listOf(
            note(1, status = NoteStatus.SKIPPED),
            note(2),
            note(3, replyTo = 1),
            note(4, replyTo = 2),
        )
        val result = generate(notes)
        assertEquals(listOf(1L), result.contextNotes.map { it.id })
    }

    @Test
    fun `deleted or missing parent is ignored`() {
        val notes = listOf(
            note(1, status = NoteStatus.EXPORTED, deleted = true),
            note(2, replyTo = 1),
            note(3, replyTo = 99),
        )
        assertTrue(generate(notes).contextNotes.isEmpty())
    }

    @Test
    fun `context notes are sorted by createdAt and have no updated mark`() {
        val notes = listOf(
            note(1, status = NoteStatus.EXPORTED, minutes = 50),
            note(2, status = NoteStatus.EXPORTED, minutes = 5),
            note(3, replyTo = 1, minutes = 60),
            note(4, replyTo = 2, minutes = 61),
        )
        val result = generate(notes)
        assertEquals(listOf(2L, 1L), result.contextNotes.map { it.id })
    }

    @Test
    fun `context block is omitted when empty`() {
        val result = generate(listOf(note(1)))
        assertFalse(result.markdown.contains("CONTEXT"))
        assertTrue(result.markdown.contains("---\nNEW\n- **[#1"))
    }

    @Test
    fun `tag filter keeps only matching notes and keeps other parents as context`() {
        val notes = listOf(
            note(1, text = "alpha #work"),
            note(2, text = "beta #home"),
            note(3, text = "reply #work", replyTo = 2),
        )
        val result = generate(notes, tag = "#Work")
        assertEquals(listOf(1L, 3L), result.notes.map { it.id })
        assertEquals(listOf(2L), result.contextNotes.map { it.id })
    }

    @Test
    fun `rollback snapshot stores previous statuses in order`() {
        val notes = listOf(
            note(12, status = NoteStatus.NEW, minutes = 1),
            note(15, status = NoteStatus.MODIFIED, minutes = 2),
            note(20, status = NoteStatus.EXPORTED, minutes = 3),
        )
        val result = generate(notes)
        assertEquals("12:NEW,15:MODIFIED", result.rollbackSnapshot)
        assertEquals(
            listOf(12L to NoteStatus.NEW, 15L to NoteStatus.MODIFIED),
            MarkdownExportGenerator.parseSnapshot(result.rollbackSnapshot),
        )
    }

    @Test
    fun `snapshot parsing ignores garbage`() {
        assertEquals(listOf(1L to NoteStatus.NEW), MarkdownExportGenerator.parseSnapshot("1:NEW,x:NEW,2:BAD,3"))
        assertTrue(MarkdownExportGenerator.parseSnapshot("").isEmpty())
    }

    @Test
    fun `placeholders are filled`() {
        val result = generate(listOf(note(1)), categories = listOf("Ideas", "Идеи"))
        assertTrue(result.markdown.contains("- Ideas\n- Идеи"))
        assertTrue(result.markdown.contains("Export #3 2026-12-12 10:00 count=1"))
    }

    @Test
    fun `empty categories use the placeholder text`() {
        assertTrue(generate(listOf(note(1))).markdown.contains("HEAD\n(none)\n"))
    }

    @Test
    fun `note text containing placeholders is not substituted`() {
        val result = generate(listOf(note(1, text = "{{NOTES_COUNT}} stays")))
        assertTrue(result.markdown.contains("{{NOTES_COUNT}} stays"))
    }

    @Test
    fun `nothing to export yields an empty selection`() {
        val result = generate(listOf(note(1, status = NoteStatus.EXPORTED)))
        assertTrue(result.notes.isEmpty())
        assertEquals("", result.rollbackSnapshot)
    }

    @Test
    fun `categories are rendered between date and tags`() {
        val n = note(12, text = "Plan #tag", categories = listOf("Проекты", "Идеи"))
        assertEquals(
            "- **[#12 | 12.12 10:12 | cat: Проекты, Идеи | #tag]** Plan #tag",
            MarkdownExportGenerator.formatNote(n, zone, markUpdated = true),
        )
    }

    @Test
    fun `categories keep their position with reply and updated segments`() {
        val n = note(3, text = "x #a", status = NoteStatus.MODIFIED, replyTo = 1, categories = listOf("Work"))
        assertEquals(
            "- **[#3 | 12.12 10:03 | cat: Work | #a | reply_to: #1 | UPDATED]** x #a",
            MarkdownExportGenerator.formatNote(n, zone, markUpdated = true),
        )
    }

    @Test
    fun `category segment is omitted when there are none`() {
        val line = MarkdownExportGenerator.formatNote(note(5, text = "a #t"), zone, markUpdated = true)
        assertEquals("- **[#5 | 12.12 10:05 | #t]** a #t", line)
        assertFalse(line.contains("cat:"))
    }

    @Test
    fun `category names with commas and spaces survive the codec`() {
        val n = note(1, categories = listOf("Home, garden", "Side project"))
        assertEquals(listOf("Home, garden", "Side project"), n.categoryList)
    }

    @Test
    fun `context notes also show their categories`() {
        val notes = listOf(
            note(1, status = NoteStatus.EXPORTED, categories = listOf("Ideas")),
            note(2, replyTo = 1),
        )
        assertTrue(generate(notes).markdown.contains("- **[#1 | 12.12 10:01 | cat: Ideas]** note 1"))
    }

    @Test
    fun `codec sanitizes names and drops duplicates`() {
        assertEquals("A b\u001FC", CategoryCodec.encode(listOf(" A\n b ", "C", "C", "  ")))
        assertTrue(CategoryCodec.decode("").isEmpty())
        assertEquals(listOf("A", "B"), CategoryCodec.decode("A\u001FB"))
    }

    private fun attachment(id: Long, noteId: Long, sortOrder: Int, path: String = "media/att_$id.jpg") =
        AttachmentEntity(
            id = id,
            noteId = noteId,
            localPath = path,
            mimeType = "image/jpeg",
            width = 800,
            height = 600,
            sortOrder = sortOrder,
            createdAt = base,
        )

    @Test
    fun `attachments get canonical names sorted by sortOrder`() {
        val n = note(22, text = "Sketch")
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(n),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = base,
            categories = emptyList(),
            strings = strings,
            zone = zone,
            attachmentsByNote = mapOf(
                22L to listOf(
                    attachment(10, 22, sortOrder = 1, path = "media/second.jpg"),
                    attachment(9, 22, sortOrder = 0, path = "media/first.jpg"),
                ),
            ),
        )
        assertTrue(result.markdown.contains("- **[#22 | 12.12 10:22 | Attachments: note_22_1.jpg, note_22_2.jpg]** Sketch"))
        assertEquals(
            listOf(
                ExportedAttachment("media/first.jpg", "note_22_1.jpg"),
                ExportedAttachment("media/second.jpg", "note_22_2.jpg"),
            ),
            result.attachments,
        )
    }

    @Test
    fun `photo only note has no trailing space after header`() {
        val n = note(7, text = "   ")
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(n),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = base,
            categories = emptyList(),
            strings = strings,
            zone = zone,
            attachmentsByNote = mapOf(7L to listOf(attachment(1, 7, 0))),
        )
        assertTrue(result.markdown.contains("- **[#7 | 12.12 10:07 | Attachments: note_7_1.jpg]**\n"))
    }

    @Test
    fun `context note attachments are included in export attachments`() {
        val parent = note(1, status = NoteStatus.EXPORTED, text = "Ref")
        val reply = note(2, replyTo = 1, text = "Follow-up")
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(parent, reply),
            tagFilter = null,
            exportNumber = 2,
            exportTimeMillis = base,
            categories = emptyList(),
            strings = strings,
            zone = zone,
            attachmentsByNote = mapOf(1L to listOf(attachment(5, 1, 0, "media/ctx.jpg"))),
        )
        assertTrue(result.markdown.contains("- **[#1 | 12.12 10:01 | Attachments: note_1_1.jpg]** Ref"))
        assertEquals(listOf(ExportedAttachment("media/ctx.jpg", "note_1_1.jpg")), result.attachments)
    }

    @Test
    fun `link titles are substituted for bare urls in exported markdown`() {
        val n = note(4, text = "Check https://example.com/guide please")
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(n),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = base,
            categories = emptyList(),
            strings = strings,
            zone = zone,
            linkTitles = mapOf("https://example.com/guide" to "Example Guide"),
        )
        assertTrue(result.markdown.contains("Check [Example Guide](https://example.com/guide) please"))
    }

    @Test
    fun `browser share with title line above url does not duplicate title in export`() {
        val n = note(5, text = "Amazon.pl: Zakupy online\nhttps://www.amazon.pl/")
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(n),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = base,
            categories = emptyList(),
            strings = strings,
            zone = zone,
            linkTitles = mapOf("https://www.amazon.pl/" to "Amazon.pl: Zakupy online"),
        )
        assertTrue(result.markdown.contains("- **[#5 | 12.12 10:05]** [Amazon.pl: Zakupy online](https://www.amazon.pl/)\n"))
    }

    @Test
    fun `rollback snapshot preserves exportedHash for modified notes and parses both formats`() {
        val notes = listOf(
            note(12, status = NoteStatus.NEW, minutes = 1),
            note(15, status = NoteStatus.MODIFIED, minutes = 2, exportedHash = "abc123"),
        )
        val result = generate(notes)
        assertEquals("12:NEW,15:MODIFIED:abc123", result.rollbackSnapshot)
        assertEquals(
            listOf(
                SnapshotEntry(12L, NoteStatus.NEW, null),
                SnapshotEntry(15L, NoteStatus.MODIFIED, "abc123"),
            ),
            MarkdownExportGenerator.parseSnapshotEntries(result.rollbackSnapshot),
        )
        assertEquals(
            listOf(12L to NoteStatus.NEW, 15L to NoteStatus.MODIFIED),
            MarkdownExportGenerator.parseSnapshot(result.rollbackSnapshot),
        )
    }

    @Test
    fun `explicit notes export exports selected notes regardless of status`() {
        val parent = note(1, status = NoteStatus.EXPORTED, text = "Parent")
        val selected = note(2, status = NoteStatus.EXPORTED, replyTo = 1, text = "Child")
        val ignored = note(3, status = NoteStatus.NEW, text = "Unselected")
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(parent, selected, ignored),
            tagFilter = null,
            exportNumber = 4,
            exportTimeMillis = base,
            categories = emptyList(),
            strings = strings,
            zone = zone,
            explicitNotes = listOf(selected),
        )
        assertEquals(listOf(2L), result.notes.map { it.id })
        assertEquals(listOf(1L), result.contextNotes.map { it.id })
        assertFalse(result.markdown.contains("Unselected"))
    }

    @Test
    fun `non-image attachments are formatted clearly and packaged in export`() {
        val n = note(10, text = "Meeting materials")
        val audio = AttachmentEntity(
            id = 1,
            noteId = 10,
            localPath = "attachments/audio/voice_1.m4a",
            mimeType = "audio/mp4",
            width = 0,
            height = 0,
            sortOrder = 0,
            createdAt = base,
            type = AttachmentType.AUDIO,
            displayName = "voice_1.m4a",
            fileSizeBytes = 200_000L,
            durationMs = 42_000L,
        )
        val video = AttachmentEntity(
            id = 2,
            noteId = 10,
            localPath = "attachments/video/clip.mp4",
            mimeType = "video/mp4",
            width = 1280,
            height = 720,
            sortOrder = 1,
            createdAt = base,
            type = AttachmentType.VIDEO,
            displayName = "clip.mp4",
            fileSizeBytes = 3_000_000L,
            durationMs = 15_000L,
        )
        val pdf = AttachmentEntity(
            id = 3,
            noteId = 10,
            localPath = "attachments/files/file_3.pdf",
            mimeType = "application/pdf",
            width = 0,
            height = 0,
            sortOrder = 2,
            createdAt = base,
            type = AttachmentType.FILE,
            displayName = "report.pdf",
            fileSizeBytes = 1_500_000L,
        )
        val result = MarkdownExportGenerator.generate(
            allNotes = listOf(n),
            tagFilter = null,
            exportNumber = 1,
            exportTimeMillis = base,
            categories = emptyList(),
            strings = strings,
            zone = zone,
            attachmentsByNote = mapOf(10L to listOf(audio, video, pdf)),
        )
        assertTrue(result.markdown.contains("🎙 Voice note (0:42) — voice_1.m4a"))
        assertTrue(result.markdown.contains("🎬 Video (0:15) — clip.mp4"))
        assertTrue(result.markdown.contains("📎 report.pdf (1.4 MB)"))
        assertEquals(3, result.attachments.size)
    }

    @Test
    fun `file name contains number and date`() {
        assertEquals("SlopNotes_export_#5_2026-12-12.md", MarkdownExportGenerator.fileName(5, base, zone))
        assertEquals("SlopNotes_export_#5_2026-12-12.zip", MarkdownExportGenerator.zipFileName(5, base, zone))
    }
}
