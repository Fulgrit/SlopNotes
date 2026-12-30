package com.slopnotes.app.domain.export

import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.AttachmentType
import com.slopnotes.app.data.db.NoteEntity
import com.slopnotes.app.data.db.NoteStatus
import com.slopnotes.app.data.db.categoryList
import com.slopnotes.app.domain.links.LinkTitleParser
import com.slopnotes.app.domain.media.MediaStorageManager
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Localized pieces of the export file, loaded from string resources. */
data class ExportStrings(
    /** Full template or header block with placeholders like `{{CATEGORIES_LIST}}`, `{{EXPORT_NUMBER}}`, `{{NOTES_BODY}}`. */
    val mainTemplate: String,
    /** Contains `{{CONTEXT_NOTES}}`; used only when there are context notes. */
    val contextTemplate: String,
    /** Contains `{{NOTES_BODY}}`. */
    val notesTemplate: String,
    /** Replacement for `{{CATEGORIES_LIST}}` when the user has no categories. */
    val noCategories: String,
    /** Localized label before canonical attachment names (e.g. "Attachments" / "Вложения"). */
    val attachmentsLabel: String = "Attachments",
    /** Localized label for exported voice notes. */
    val voiceNoteLabel: String = "Voice note",
    /** Localized label for exported video attachments. */
    val videoLabel: String = "Video",
    /** Optional fallback metadata block appended if a custom template omits both `{{NOTES_BODY}}` and metadata placeholders. */
    val metadataFallbackTemplate: String = "",
)

data class ExportedAttachment(
    val localPath: String,
    /** Canonical name inside the export package, e.g. `note_22_1.jpg`. */
    val canonicalName: String,
)

data class SnapshotEntry(
    val noteId: Long,
    val status: NoteStatus,
    val previousExportedHash: String?,
)

data class ExportResult(
    val markdown: String,
    /** Notes that go into this export, `createdAt ASC`. */
    val notes: List<NoteEntity>,
    /** Already exported / skipped parents added only for understanding replies. */
    val contextNotes: List<NoteEntity>,
    /** `noteId:previousStatus` (or `noteId:previousStatus:previousHash`) pairs, comma separated. */
    val rollbackSnapshot: String,
    /** Canonical attachment descriptors across context and exported notes, in order. */
    val attachments: List<ExportedAttachment> = emptyList(),
) {
    val newCount: Int get() = notes.count { it.status == NoteStatus.NEW }
    val modifiedCount: Int get() = notes.count { it.status == NoteStatus.MODIFIED }
}

object MarkdownExportGenerator {
    private val LINE_FORMAT = DateTimeFormatter.ofPattern("dd.MM HH:mm")
    private val META_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val FILE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    private val PLACEHOLDER = Regex("\\{\\{(\\w+)\\}\\}")

    /**
     * Selects notes for export: active `NEW`/`MODIFIED` notes by `createdAt ASC`,
     * optionally restricted to those containing [tagFilter].
     */
    fun selectNotes(allNotes: List<NoteEntity>, tagFilter: String? = null): List<NoteEntity> {
        val normalized = tagFilter?.let(TagParser::normalize)
        return allNotes
            .filter { it.deletedAt == null }
            .filter { it.status == NoteStatus.NEW || it.status == NoteStatus.MODIFIED }
            .filter { normalized == null || normalized in TagParser.extractTags(it.text) }
            .sortedWith(compareBy({ it.createdAt }, { it.id }))
    }

    /** Parents of [selected] notes that exist, are not deleted and are not part of the export themselves. */
    fun resolveContext(allNotes: List<NoteEntity>, selected: List<NoteEntity>): List<NoteEntity> {
        val byId = allNotes.filter { it.deletedAt == null }.associateBy { it.id }
        val selectedIds = selected.mapTo(HashSet()) { it.id }
        return selected
            .mapNotNull { it.replyToId }
            .distinct()
            .filter { it !in selectedIds }
            .mapNotNull { byId[it] }
            .sortedWith(compareBy({ it.createdAt }, { it.id }))
    }

    fun generate(
        allNotes: List<NoteEntity>,
        tagFilter: String?,
        exportNumber: Int,
        exportTimeMillis: Long,
        categories: List<String>,
        strings: ExportStrings,
        zone: ZoneId = ZoneId.systemDefault(),
        explicitNotes: List<NoteEntity>? = null,
        attachmentsByNote: Map<Long, List<AttachmentEntity>> = emptyMap(),
        linkTitles: Map<String, String> = emptyMap(),
    ): ExportResult {
        val notes = explicitNotes
            ?.filter { it.deletedAt == null }
            ?.sortedWith(compareBy({ it.createdAt }, { it.id }))
            ?: selectNotes(allNotes, tagFilter)
        val context = resolveContext(allNotes, notes)

        val exportedAttachments = mutableListOf<ExportedAttachment>()
        val usedExportNames = mutableSetOf<String>()
        val imageNamesByNote = mutableMapOf<Long, List<String>>()
        val extraAttachmentLinesByNote = mutableMapOf<Long, List<String>>()

        fun registerAttachments(noteId: Long) {
            val list = attachmentsByNote[noteId]
                ?.sortedWith(compareBy({ it.sortOrder }, { it.id }))
                .orEmpty()
            if (list.isEmpty()) return
            val imageNames = mutableListOf<String>()
            val extraLines = mutableListOf<String>()
            var imgIdx = 0
            var otherIdx = 0
            for (att in list) {
                when (att.type) {
                    AttachmentType.IMAGE -> {
                        imgIdx++
                        val canonical = canonicalAttachmentName(noteId, imgIdx)
                        usedExportNames += canonical
                        exportedAttachments += ExportedAttachment(localPath = att.localPath, canonicalName = canonical)
                        imageNames += canonical
                    }
                    AttachmentType.AUDIO -> {
                        otherIdx++
                        val exportName = canonicalNonImageName(noteId, otherIdx, att, usedExportNames)
                        exportedAttachments += ExportedAttachment(localPath = att.localPath, canonicalName = exportName)
                        val dur = MediaStorageManager.formatDuration(att.durationMs)
                        extraLines += "🎙 ${strings.voiceNoteLabel} ($dur) — $exportName"
                    }
                    AttachmentType.VIDEO -> {
                        otherIdx++
                        val exportName = canonicalNonImageName(noteId, otherIdx, att, usedExportNames)
                        exportedAttachments += ExportedAttachment(localPath = att.localPath, canonicalName = exportName)
                        val dur = MediaStorageManager.formatDuration(att.durationMs)
                        extraLines += "🎬 ${strings.videoLabel} ($dur) — $exportName"
                    }
                    AttachmentType.FILE -> {
                        otherIdx++
                        val exportName = canonicalNonImageName(noteId, otherIdx, att, usedExportNames)
                        exportedAttachments += ExportedAttachment(localPath = att.localPath, canonicalName = exportName)
                        val size = MediaStorageManager.formatFileSize(att.fileSizeBytes)
                        extraLines += "📎 $exportName ($size)"
                    }
                }
            }
            if (imageNames.isNotEmpty()) imageNamesByNote[noteId] = imageNames
            if (extraLines.isNotEmpty()) extraAttachmentLinesByNote[noteId] = extraLines
        }

        context.forEach { registerAttachments(it.id) }
        notes.forEach { registerAttachments(it.id) }

        val categoriesList = if (categories.isEmpty()) {
            strings.noCategories
        } else {
            categories.joinToString("\n") { "- $it" }
        }
        val contextSection = if (context.isEmpty()) {
            ""
        } else {
            val body = context.joinToString("\n") {
                formatNote(
                    note = it,
                    zone = zone,
                    markUpdated = false,
                    attachmentNames = imageNamesByNote[it.id].orEmpty(),
                    attachmentsLabel = strings.attachmentsLabel,
                    linkTitles = linkTitles,
                    extraAttachmentLines = extraAttachmentLinesByNote[it.id].orEmpty(),
                )
            }
            fill(strings.contextTemplate, mapOf("CONTEXT_NOTES" to body))
        }
        val notesBody = notes.joinToString("\n") {
            formatNote(
                note = it,
                zone = zone,
                markUpdated = true,
                attachmentNames = imageNamesByNote[it.id].orEmpty(),
                attachmentsLabel = strings.attachmentsLabel,
                linkTitles = linkTitles,
                extraAttachmentLines = extraAttachmentLinesByNote[it.id].orEmpty(),
            )
        }

        val timestamp = META_FORMAT.format(Instant.ofEpochMilli(exportTimeMillis).atZone(zone))
        val hasNotesBodyPlaceholder = "{{NOTES_BODY}}" in strings.mainTemplate
        val hasContextPlaceholder = "{{CONTEXT_BLOCK}}" in strings.mainTemplate
        val baseValues = mapOf(
            "CATEGORIES_LIST" to categoriesList,
            "EXPORT_NUMBER" to exportNumber.toString(),
            "EXPORT_TIMESTAMP" to timestamp,
            "NOTES_COUNT" to notes.size.toString(),
            "CONTEXT_BLOCK" to contextSection,
        )

        val markdown = if (hasNotesBodyPlaceholder) {
            val templateValues = baseValues + ("NOTES_BODY" to notesBody)
            var rendered = fill(strings.mainTemplate, templateValues)
            if (contextSection.isEmpty() && hasContextPlaceholder) {
                rendered = rendered.replace(Regex("\n{3,}"), "\n\n")
            } else if (contextSection.isNotEmpty() && !hasContextPlaceholder) {
                rendered = rendered.trimEnd() + "\n\n" + contextSection
            }
            rendered.trimEnd() + "\n"
        } else {
            val renderedMain = fill(strings.mainTemplate, baseValues).let { text ->
                if (contextSection.isEmpty() && hasContextPlaceholder) text.replace(Regex("\n{3,}"), "\n\n") else text
            }
            val sections = mutableListOf(renderedMain.trimEnd())
            val hasMetadata = "{{EXPORT_NUMBER}}" in strings.mainTemplate ||
                "{{NOTES_COUNT}}" in strings.mainTemplate ||
                "{{EXPORT_TIMESTAMP}}" in strings.mainTemplate
            if (!hasMetadata && strings.metadataFallbackTemplate.isNotBlank()) {
                sections += fill(strings.metadataFallbackTemplate, baseValues)
            }
            if (contextSection.isNotEmpty() && !hasContextPlaceholder) {
                sections += contextSection
            }
            sections += fill(strings.notesTemplate, mapOf("NOTES_BODY" to notesBody))
            sections.joinToString("\n") + "\n"
        }

        return ExportResult(
            markdown = markdown,
            notes = notes,
            contextNotes = context,
            rollbackSnapshot = notes.joinToString(",") {
                if (it.status != NoteStatus.NEW && !it.exportedHash.isNullOrBlank()) {
                    "${it.id}:${it.status.name}:${it.exportedHash}"
                } else {
                    "${it.id}:${it.status.name}"
                }
            },
            attachments = exportedAttachments,
        )
    }

    /** `- **[#ID | DD.MM HH:mm | cat: A, B | #tag1 #tag2 | reply_to: #PARENT | Attachments: note_ID_1.jpg | UPDATED]** text` */
    fun formatNote(
        note: NoteEntity,
        zone: ZoneId,
        markUpdated: Boolean,
        attachmentNames: List<String> = emptyList(),
        attachmentsLabel: String = "Attachments",
        linkTitles: Map<String, String> = emptyMap(),
        extraAttachmentLines: List<String> = emptyList(),
    ): String {
        val segments = mutableListOf(
            "#${note.id}",
            LINE_FORMAT.format(Instant.ofEpochMilli(note.createdAt).atZone(zone)),
        )
        val categories = note.categoryList
        if (categories.isNotEmpty()) segments += "cat: ${categories.joinToString(", ")}"
        val tags = TagParser.extractTags(note.text)
        if (tags.isNotEmpty()) segments += tags.joinToString(" ")
        note.replyToId?.let { segments += "reply_to: #$it" }
        if (attachmentNames.isNotEmpty()) segments += "$attachmentsLabel: ${attachmentNames.joinToString(", ")}"
        if (markUpdated && note.status == NoteStatus.MODIFIED) segments += "UPDATED"

        val trimmed = note.text.replace("\r\n", "\n").replace('\r', '\n').trim()
        val header = "- **[${segments.joinToString(" | ")}]**"
        val bodyLines = mutableListOf<String>()
        if (trimmed.isNotEmpty()) {
            val enriched = LinkTitleParser.replaceBareUrls(trimmed, linkTitles)
            bodyLines += enriched.split('\n')
        }
        bodyLines += extraAttachmentLines
        if (bodyLines.isEmpty()) return header

        val text = bodyLines.mapIndexed { i, line -> if (i == 0) line else "  $line" }.joinToString("\n")
        return "$header $text"
    }

    fun canonicalAttachmentName(noteId: Long, oneBasedIndex: Int): String = "note_${noteId}_$oneBasedIndex.jpg"

    private fun canonicalNonImageName(
        noteId: Long,
        oneBasedIndex: Int,
        att: AttachmentEntity,
        usedNames: MutableSet<String>,
    ): String {
        val sanitized = att.displayName
            .replace(Regex("[/\\\\:*?\"<>|]"), "_")
            .trim()
        val fallbackExt = att.localPath.substringAfterLast('.', "").takeIf { it.isNotBlank() } ?: when (att.type) {
            AttachmentType.AUDIO -> "m4a"
            AttachmentType.VIDEO -> "mp4"
            AttachmentType.FILE -> "bin"
            AttachmentType.IMAGE -> "jpg"
        }
        val base = sanitized.ifBlank { "note_${noteId}_$oneBasedIndex.$fallbackExt" }
        var candidate = base
        if (!usedNames.add(candidate)) {
            candidate = "note_${noteId}_${oneBasedIndex}_$base"
            var suffix = 2
            while (!usedNames.add(candidate)) {
                candidate = "note_${noteId}_${oneBasedIndex}_${suffix}_$base"
                suffix++
            }
        }
        return candidate
    }

    fun fileName(exportNumber: Int, exportTimeMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "SlopNotes_export_#${exportNumber}_${FILE_DATE_FORMAT.format(Instant.ofEpochMilli(exportTimeMillis).atZone(zone))}.md"

    fun zipFileName(exportNumber: Int, exportTimeMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "SlopNotes_export_#${exportNumber}_${FILE_DATE_FORMAT.format(Instant.ofEpochMilli(exportTimeMillis).atZone(zone))}.zip"

    /** Parses `noteId:status` or `noteId:status:previousHash` entries produced by [generate]. */
    fun parseSnapshotEntries(snapshot: String): List<SnapshotEntry> =
        snapshot.split(',').mapNotNull { part ->
            val pieces = part.trim().split(':')
            if (pieces.size !in 2..3) return@mapNotNull null
            val id = pieces[0].toLongOrNull() ?: return@mapNotNull null
            val status = runCatching { NoteStatus.valueOf(pieces[1]) }.getOrNull() ?: return@mapNotNull null
            val hash = pieces.getOrNull(2)?.takeIf { it.isNotBlank() }
            SnapshotEntry(noteId = id, status = status, previousExportedHash = hash)
        }

    /** Parses `noteId:status` pairs produced by [generate]. */
    fun parseSnapshot(snapshot: String): List<Pair<Long, NoteStatus>> =
        parseSnapshotEntries(snapshot).map { it.noteId to it.status }

    private fun fill(template: String, values: Map<String, String>): String =
        PLACEHOLDER.replace(template) { match -> values[match.groupValues[1]] ?: match.value }
}
