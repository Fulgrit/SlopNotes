package com.slopnotes.app.domain.backup

import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.AttachmentType
import com.slopnotes.app.data.db.CategoryCodec
import com.slopnotes.app.data.db.DraftSnapshotEntity
import com.slopnotes.app.data.db.DraftSnapshotReason
import com.slopnotes.app.data.db.ExportEntity
import com.slopnotes.app.data.db.LinkPreviewEntity
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.prefs.AiPreset
import com.slopnotes.app.data.prefs.BackupPreferences
import com.slopnotes.app.data.prefs.BubbleAlignment
import com.slopnotes.app.data.prefs.BubbleDensity
import com.slopnotes.app.data.prefs.ExportPromptLanguage
import com.slopnotes.app.data.prefs.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Instant
import java.time.ZoneOffset

class BackupSerializerTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `manifest round-trip preserves all fields`() {
        val original = BackupManifest(
            formatVersion = BackupSerializer.FORMAT_VERSION,
            dbSchemaVersion = BackupSerializer.DB_SCHEMA_VERSION,
            createdAt = 1_765_600_000_000L,
            notesCount = 42,
            attachmentsCount = 7,
            exportsCount = 3,
            draftsCount = 5,
        )
        val json = BackupSerializer.encodeManifest(original)
        val decoded = BackupSerializer.decodeManifest(json)
        assertEquals(original, decoded)
    }

    @Test
    fun `full data and preferences round-trip preserves all 5 tables and excludes app lock`() {
        val data = BackupData(
            notes = listOf(
                NoteEntity(
                    id = 1L,
                    text = "Parent note #work",
                    replyToId = null,
                    status = NoteStatus.EXPORTED,
                    isPinned = true,
                    createdAt = 1000L,
                    updatedAt = 2000L,
                    deletedAt = null,
                    exportId = 10L,
                    exportedHash = "deadbeef",
                    categories = CategoryCodec.encode(listOf("Work", "Home, garden")),
                ),
                NoteEntity(
                    id = 2L,
                    text = "Soft deleted reply",
                    replyToId = 1L,
                    status = NoteStatus.MODIFIED,
                    isPinned = false,
                    createdAt = 3000L,
                    updatedAt = 4000L,
                    deletedAt = 5000L,
                    exportId = null,
                    exportedHash = null,
                    categories = "",
                ),
            ),
            attachments = listOf(
                AttachmentEntity(
                    id = 11L,
                    noteId = 1L,
                    localPath = "media/att_1.jpg",
                    mimeType = "image/jpeg",
                    width = 1600,
                    height = 1200,
                    sortOrder = 0,
                    createdAt = 1000L,
                ),
            ),
            exports = listOf(
                ExportEntity(
                    id = 10L,
                    exportNumber = 1,
                    createdAt = 2500L,
                    notesCount = 1,
                    rollbackSnapshot = "1:NEW",
                ),
            ),
            draftSnapshots = listOf(
                DraftSnapshotEntity(
                    id = 21L,
                    text = "Saved manual draft text",
                    savedAt = 6000L,
                    reason = DraftSnapshotReason.MANUAL,
                ),
            ),
            linkPreviews = listOf(
                LinkPreviewEntity(
                    url = "https://example.com/",
                    title = "Example Domain",
                    fetchedAt = 7000L,
                ),
            ),
            preferences = BackupPreferences(
                themeMode = ThemeMode.SEPIA,
                bubbleAlignment = BubbleAlignment.LEFT,
                categories = listOf("Projects", "Ideas"),
                aiPreset = AiPreset.OBSIDIAN,
                customPromptTemplate = "Custom template {{NOTES_BODY}}",
                exportPromptLanguage = ExportPromptLanguage.RU,
                dyslexiaMode = true,
                fontScale = 1.25f,
                bubbleDensity = BubbleDensity.SPACIOUS,
                reduceMotion = true,
                customAppTitle = "My Field Log",
            ),
        )

        val encoded = BackupSerializer.encodeData(data)
        assertFalse("appLockEnabled must never be stored in backup", encoded.contains("appLockEnabled"))

        val decoded = BackupSerializer.decodeData(encoded)
        assertEquals(data, decoded)
    }

    @Test
    fun `validateZipEntryPath blocks Zip Slip and accepts safe entries`() {
        val root = tempFolder.newFolder("restore_root")

        val manifestTarget = BackupSerializer.validateZipEntryPath("backup_manifest.json", root)
        assertTrue(manifestTarget.canonicalPath.startsWith(root.canonicalPath))

        val mediaTarget = BackupSerializer.validateZipEntryPath("media/att_123.jpg", root)
        assertTrue(mediaTarget.canonicalPath.startsWith(root.canonicalPath))
        assertTrue(BackupSerializer.isSafeMediaEntry("media/att_123.jpg"))

        val badPaths = listOf(
            "../evil.txt",
            "media/../../outside.jpg",
            "/etc/passwd",
            "\\windows\\system32\\cmd.exe",
            "media\\att_1.jpg",
            "C:/temp/evil.txt",
            "./backup_manifest.json",
            "",
        )
        for (bad in badPaths) {
            assertThrows("Expected SecurityException for '$bad'", SecurityException::class.java) {
                BackupSerializer.validateZipEntryPath(bad, root)
            }
            assertFalse("Expected unsafe media entry for '$bad'", BackupSerializer.isSafeMediaEntry(bad))
        }
    }

    @Test
    fun `decodeManifest rejects corrupt, missing-field, or unsupported-version manifests`() {
        val invalidManifests = listOf(
            "not json at all",
            "{}",
            """{"formatVersion": 99, "dbSchemaVersion": 4, "createdAt": 1000, "notesCount": 0, "attachmentsCount": 0, "exportsCount": 0, "draftsCount": 0}""",
            """{"formatVersion": 0, "dbSchemaVersion": 4, "createdAt": 1000, "notesCount": 0, "attachmentsCount": 0, "exportsCount": 0, "draftsCount": 0}""",
            """{"formatVersion": 1, "dbSchemaVersion": 6, "createdAt": 1000, "notesCount": 0, "attachmentsCount": 0, "exportsCount": 0, "draftsCount": 0}""",
            """{"formatVersion": 1, "dbSchemaVersion": 4, "createdAt": 1000, "notesCount": -1, "attachmentsCount": 0, "exportsCount": 0, "draftsCount": 0}""",
        )
        for (raw in invalidManifests) {
            assertThrows("Expected IllegalArgumentException for '$raw'", IllegalArgumentException::class.java) {
                BackupSerializer.decodeManifest(raw)
            }
        }
    }

    @Test
    fun `backupFileName formats timestamp cleanly`() {
        val ts = Instant.parse("2026-12-13T09:05:00Z").toEpochMilli()
        assertEquals("SlopNotes_backup_2026-12-13_0905.zip", BackupSerializer.backupFileName(ts, ZoneOffset.UTC))
    }

    @Test
    fun `v1_0_0 schema 4 backup decodes cleanly with v5 defaults`() {
        val v4Manifest = """
            {"formatVersion": 1, "dbSchemaVersion": 4, "createdAt": 1765600000000, "notesCount": 1, "attachmentsCount": 1, "exportsCount": 0, "draftsCount": 0}
        """.trimIndent()
        val manifest = BackupSerializer.decodeManifest(v4Manifest)
        assertEquals(4, manifest.dbSchemaVersion)

        val v4Data = """
            {
              "notes": [
                {
                  "id": 1,
                  "text": "Old note",
                  "replyToId": null,
                  "status": "NEW",
                  "isPinned": false,
                  "createdAt": 1000,
                  "updatedAt": 1000,
                  "deletedAt": null,
                  "exportId": null,
                  "exportedHash": null,
                  "categories": ""
                }
              ],
              "attachments": [
                {
                  "id": 10,
                  "noteId": 1,
                  "localPath": "media/att_old.jpg",
                  "mimeType": "image/jpeg",
                  "width": 800,
                  "height": 600,
                  "sortOrder": 0,
                  "createdAt": 1000
                }
              ],
              "exports": [],
              "draft_snapshots": [],
              "link_previews": [],
              "preferences": { "themeMode": "LIGHT" }
            }
        """.trimIndent()

        val decoded = BackupSerializer.decodeData(v4Data)
        assertEquals(1, decoded.notes.size)
        assertEquals(null, decoded.notes.first().reminderAt)
        assertFalse(decoded.notes.first().reminderDismissed)
        val att = decoded.attachments.first()
        assertEquals(AttachmentType.IMAGE, att.type)
        assertEquals("", att.displayName)
        assertEquals(0L, att.fileSizeBytes)
        assertEquals(0L, att.durationMs)
        assertEquals(null, att.thumbnailPath)
    }

    @Test
    fun `v5 backup round-trip preserves universal attachments and reminders and validates paths`() {
        val data = BackupData(
            notes = listOf(
                NoteEntity(
                    id = 1L,
                    text = "With reminder",
                    createdAt = 1000L,
                    updatedAt = 2000L,
                    reminderAt = 9_999_999L,
                    reminderDismissed = false,
                ),
            ),
            attachments = listOf(
                AttachmentEntity(
                    id = 1L,
                    noteId = 1L,
                    localPath = "attachments/audio/voice_1.m4a",
                    mimeType = "audio/mp4",
                    width = 0,
                    height = 0,
                    sortOrder = 0,
                    createdAt = 1000L,
                    type = AttachmentType.AUDIO,
                    displayName = "voice_1.m4a",
                    fileSizeBytes = 12345L,
                    durationMs = 42_000L,
                    thumbnailPath = null,
                ),
                AttachmentEntity(
                    id = 2L,
                    noteId = 1L,
                    localPath = "attachments/video/vid_1.mp4",
                    mimeType = "video/mp4",
                    width = 1920,
                    height = 1080,
                    sortOrder = 1,
                    createdAt = 1000L,
                    type = AttachmentType.VIDEO,
                    displayName = "clip.mp4",
                    fileSizeBytes = 5_000_000L,
                    durationMs = 15_000L,
                    thumbnailPath = "attachments/thumbs/thumb_1.jpg",
                ),
            ),
            exports = emptyList(),
            draftSnapshots = emptyList(),
            linkPreviews = emptyList(),
            preferences = BackupPreferences(),
        )
        val decoded = BackupSerializer.decodeData(BackupSerializer.encodeData(data))
        assertEquals(data, decoded)

        assertTrue(BackupSerializer.isSafeMediaEntry("attachments/audio/voice_1.m4a"))
        assertTrue(BackupSerializer.isSafeMediaEntry("attachments/video/vid_1.mp4"))
        assertTrue(BackupSerializer.isSafeMediaEntry("attachments/files/doc.pdf"))
        assertTrue(BackupSerializer.isSafeMediaEntry("attachments/thumbs/thumb_1.jpg"))
        assertFalse(BackupSerializer.isSafeMediaEntry("attachments/unknown/x.bin"))
        assertFalse(BackupSerializer.isSafeMediaEntry("attachments/audio/sub/x.m4a"))
        assertFalse(BackupSerializer.isSafeMediaEntry("attachments/../evil.txt"))
    }

    @Test
    fun `backup preferences round-trip supports all 10 exportPromptLanguage values`() {
        for (lang in ExportPromptLanguage.entries) {
            val data = BackupData(
                notes = emptyList(),
                attachments = emptyList(),
                exports = emptyList(),
                draftSnapshots = emptyList(),
                linkPreviews = emptyList(),
                preferences = BackupPreferences(exportPromptLanguage = lang),
            )
            val decoded = BackupSerializer.decodeData(BackupSerializer.encodeData(data))
            assertEquals(lang, decoded.preferences.exportPromptLanguage)
        }
    }
}
