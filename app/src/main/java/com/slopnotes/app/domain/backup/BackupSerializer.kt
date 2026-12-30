package com.slopnotes.app.domain.backup

import com.slopnotes.app.data.db.AttachmentEntity
import com.slopnotes.app.data.db.AttachmentType
import com.slopnotes.app.data.db.DraftSnapshotEntity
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
import com.slopnotes.app.data.prefs.UserPreferences
import com.slopnotes.app.domain.media.MediaStorageManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class BackupManifest(
    val formatVersion: Int,
    val dbSchemaVersion: Int,
    val createdAt: Long,
    val notesCount: Int,
    val attachmentsCount: Int,
    val exportsCount: Int,
    val draftsCount: Int,
)

data class BackupData(
    val notes: List<NoteEntity>,
    val attachments: List<AttachmentEntity>,
    val exports: List<ExportEntity>,
    val draftSnapshots: List<DraftSnapshotEntity>,
    val linkPreviews: List<LinkPreviewEntity>,
    val preferences: BackupPreferences,
)

/**
 * Pure JSON serializer/deserializer and Zip Slip path validator for local `.zip` backups.
 */
object BackupSerializer {
    const val FORMAT_VERSION = 1
    const val DB_SCHEMA_VERSION = 5
    const val MANIFEST_ENTRY = "backup_manifest.json"
    const val DATA_ENTRY = "data.json"
    const val MEDIA_PREFIX = "media/"
    const val ATTACHMENTS_PREFIX = "attachments/"

    private val FILE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd_HHmm")

    fun backupFileName(timeMillis: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        "SlopNotes_backup_${FILE_DATE_FORMAT.format(Instant.ofEpochMilli(timeMillis).atZone(zone))}.zip"

    fun encodeManifest(manifest: BackupManifest): String = JSONObject().apply {
        put("formatVersion", manifest.formatVersion)
        put("dbSchemaVersion", manifest.dbSchemaVersion)
        put("createdAt", manifest.createdAt)
        put("notesCount", manifest.notesCount)
        put("attachmentsCount", manifest.attachmentsCount)
        put("exportsCount", manifest.exportsCount)
        put("draftsCount", manifest.draftsCount)
    }.toString(2)

    fun decodeManifest(json: String): BackupManifest {
        val obj = runCatching { JSONObject(json) }.getOrElse {
            throw IllegalArgumentException("Malformed backup manifest", it)
        }
        if (!obj.has("formatVersion") || !obj.has("dbSchemaVersion") || !obj.has("createdAt")) {
            throw IllegalArgumentException("Missing required manifest fields")
        }
        val formatVersion = obj.getInt("formatVersion")
        val dbSchemaVersion = obj.getInt("dbSchemaVersion")
        if (formatVersion !in 1..FORMAT_VERSION) {
            throw IllegalArgumentException("Unsupported backup formatVersion: $formatVersion")
        }
        if (dbSchemaVersion !in 1..DB_SCHEMA_VERSION) {
            throw IllegalArgumentException("Unsupported backup dbSchemaVersion: $dbSchemaVersion")
        }
        val notesCount = obj.optInt("notesCount", -1)
        val attachmentsCount = obj.optInt("attachmentsCount", -1)
        val exportsCount = obj.optInt("exportsCount", -1)
        val draftsCount = obj.optInt("draftsCount", -1)
        if (notesCount < 0 || attachmentsCount < 0 || exportsCount < 0 || draftsCount < 0) {
            throw IllegalArgumentException("Invalid counts in backup manifest")
        }
        return BackupManifest(
            formatVersion = formatVersion,
            dbSchemaVersion = dbSchemaVersion,
            createdAt = obj.getLong("createdAt"),
            notesCount = notesCount,
            attachmentsCount = attachmentsCount,
            exportsCount = exportsCount,
            draftsCount = draftsCount,
        )
    }

    fun encodeData(data: BackupData): String = JSONObject().apply {
        put("notes", JSONArray().apply {
            data.notes.forEach { n ->
                put(JSONObject().apply {
                    put("id", n.id)
                    put("text", n.text)
                    put("replyToId", n.replyToId ?: JSONObject.NULL)
                    put("status", n.status.name)
                    put("isPinned", n.isPinned)
                    put("createdAt", n.createdAt)
                    put("updatedAt", n.updatedAt)
                    put("deletedAt", n.deletedAt ?: JSONObject.NULL)
                    put("exportId", n.exportId ?: JSONObject.NULL)
                    put("exportedHash", n.exportedHash ?: JSONObject.NULL)
                    put("categories", n.categories)
                    put("reminderAt", n.reminderAt ?: JSONObject.NULL)
                    put("reminderDismissed", n.reminderDismissed)
                })
            }
        })
        put("attachments", JSONArray().apply {
            data.attachments.forEach { a ->
                put(JSONObject().apply {
                    put("id", a.id)
                    put("noteId", a.noteId)
                    put("localPath", a.localPath)
                    put("mimeType", a.mimeType)
                    put("width", a.width)
                    put("height", a.height)
                    put("sortOrder", a.sortOrder)
                    put("createdAt", a.createdAt)
                    put("type", a.type.name)
                    put("displayName", a.displayName)
                    put("fileSizeBytes", a.fileSizeBytes)
                    put("durationMs", a.durationMs)
                    put("thumbnailPath", a.thumbnailPath ?: JSONObject.NULL)
                })
            }
        })
        put("exports", JSONArray().apply {
            data.exports.forEach { e ->
                put(JSONObject().apply {
                    put("id", e.id)
                    put("exportNumber", e.exportNumber)
                    put("createdAt", e.createdAt)
                    put("notesCount", e.notesCount)
                    put("rollbackSnapshot", e.rollbackSnapshot)
                })
            }
        })
        put("draft_snapshots", JSONArray().apply {
            data.draftSnapshots.forEach { d ->
                put(JSONObject().apply {
                    put("id", d.id)
                    put("text", d.text)
                    put("savedAt", d.savedAt)
                    put("reason", d.reason)
                })
            }
        })
        put("link_previews", JSONArray().apply {
            data.linkPreviews.forEach { l ->
                put(JSONObject().apply {
                    put("url", l.url)
                    put("title", l.title)
                    put("fetchedAt", l.fetchedAt)
                })
            }
        })
        put("preferences", JSONObject().apply {
            val p = data.preferences
            put("themeMode", p.themeMode.name)
            put("bubbleAlignment", p.bubbleAlignment.name)
            put("categories", JSONArray(p.categories))
            put("aiPreset", p.aiPreset.name)
            put("customPromptTemplate", p.customPromptTemplate)
            put("exportPromptLanguage", p.exportPromptLanguage.name)
            put("dyslexiaMode", p.dyslexiaMode)
            put("fontScale", p.fontScale.toDouble())
            put("bubbleDensity", p.bubbleDensity.name)
            put("reduceMotion", p.reduceMotion)
            put("customAppTitle", p.customAppTitle)
        })
    }.toString(2)

    fun decodeData(json: String): BackupData {
        val root = runCatching { JSONObject(json) }.getOrElse {
            throw IllegalArgumentException("Malformed backup data", it)
        }
        val notes = root.optJSONArray("notes").mapObjects { o ->
            NoteEntity(
                id = o.getLong("id"),
                text = o.getString("text"),
                replyToId = o.optNullableLong("replyToId"),
                status = enumOrDefault(o.optString("status"), NoteStatus.NEW),
                isPinned = o.optBoolean("isPinned", false),
                createdAt = o.getLong("createdAt"),
                updatedAt = o.getLong("updatedAt"),
                deletedAt = o.optNullableLong("deletedAt"),
                exportId = o.optNullableLong("exportId"),
                exportedHash = o.optNullableString("exportedHash"),
                categories = o.optString("categories", ""),
                reminderAt = o.optNullableLong("reminderAt"),
                reminderDismissed = o.optBoolean("reminderDismissed", false),
            )
        }
        val attachments = root.optJSONArray("attachments").mapObjects { o ->
            AttachmentEntity(
                id = o.getLong("id"),
                noteId = o.getLong("noteId"),
                localPath = o.getString("localPath"),
                mimeType = o.optString("mimeType", "image/jpeg"),
                width = o.optInt("width", 0),
                height = o.optInt("height", 0),
                sortOrder = o.optInt("sortOrder", 0),
                createdAt = o.getLong("createdAt"),
                type = enumOrDefault(o.optString("type"), AttachmentType.IMAGE),
                displayName = o.optString("displayName", ""),
                fileSizeBytes = o.optLong("fileSizeBytes", 0L),
                durationMs = o.optLong("durationMs", 0L),
                thumbnailPath = o.optNullableString("thumbnailPath"),
            )
        }
        val exports = root.optJSONArray("exports").mapObjects { o ->
            ExportEntity(
                id = o.getLong("id"),
                exportNumber = o.getInt("exportNumber"),
                createdAt = o.getLong("createdAt"),
                notesCount = o.getInt("notesCount"),
                rollbackSnapshot = o.optString("rollbackSnapshot", ""),
            )
        }
        val drafts = root.optJSONArray("draft_snapshots").mapObjects { o ->
            DraftSnapshotEntity(
                id = o.getLong("id"),
                text = o.getString("text"),
                savedAt = o.getLong("savedAt"),
                reason = o.getString("reason"),
            )
        }
        val linkPreviews = root.optJSONArray("link_previews").mapObjects { o ->
            LinkPreviewEntity(
                url = o.getString("url"),
                title = o.getString("title"),
                fetchedAt = o.getLong("fetchedAt"),
            )
        }
        val prefsObj = root.optJSONObject("preferences")
        val prefs = if (prefsObj == null) {
            BackupPreferences()
        } else {
            val cats = mutableListOf<String>()
            val catsArr = prefsObj.optJSONArray("categories")
            if (catsArr != null) {
                for (i in 0 until catsArr.length()) {
                    val value = catsArr.optString(i, "").trim()
                    if (value.isNotEmpty()) cats += value
                }
            }
            BackupPreferences(
                themeMode = enumOrDefault(prefsObj.optString("themeMode"), ThemeMode.SYSTEM),
                bubbleAlignment = enumOrDefault(prefsObj.optString("bubbleAlignment"), BubbleAlignment.RIGHT),
                categories = cats,
                aiPreset = enumOrDefault(prefsObj.optString("aiPreset"), AiPreset.GEMINI),
                customPromptTemplate = prefsObj.optString("customPromptTemplate", ""),
                exportPromptLanguage = enumOrDefault(
                    prefsObj.optString("exportPromptLanguage"),
                    ExportPromptLanguage.FOLLOW_APP,
                ),
                dyslexiaMode = prefsObj.optBoolean("dyslexiaMode", false),
                fontScale = prefsObj.optDouble("fontScale", UserPreferences.DEFAULT_FONT_SCALE.toDouble())
                    .toFloat()
                    .coerceIn(UserPreferences.MIN_FONT_SCALE, UserPreferences.MAX_FONT_SCALE),
                bubbleDensity = enumOrDefault(prefsObj.optString("bubbleDensity"), BubbleDensity.NORMAL),
                reduceMotion = prefsObj.optBoolean("reduceMotion", false),
                customAppTitle = prefsObj.optString("customAppTitle", ""),
            )
        }
        return BackupData(
            notes = notes,
            attachments = attachments,
            exports = exports,
            draftSnapshots = drafts,
            linkPreviews = linkPreviews,
            preferences = prefs,
        )
    }

    /**
     * Validates [entryName] against Zip Slip and returns the resolved canonical target file inside [targetDir].
     * Throws [SecurityException] if the path attempts directory traversal or escapes [targetDir].
     */
    fun validateZipEntryPath(entryName: String, targetDir: File): File {
        if (entryName.isBlank() ||
            entryName.startsWith("/") ||
            entryName.startsWith("\\") ||
            entryName.contains('\\') ||
            entryName.contains(':')
        ) {
            throw SecurityException("Unsafe zip entry path: $entryName")
        }
        val segments = entryName.split('/')
        if (segments.any { it == ".." || it == "." }) {
            throw SecurityException("Path traversal in zip entry: $entryName")
        }
        val canonicalRoot = targetDir.canonicalFile
        val resolved = File(canonicalRoot, entryName).canonicalFile
        val rootPrefix = canonicalRoot.path.trimEnd(File.separatorChar) + File.separatorChar
        if (!resolved.path.startsWith(rootPrefix)) {
            throw SecurityException("Zip entry escapes target directory: $entryName")
        }
        return resolved
    }

    fun isSafeMediaEntry(entryName: String): Boolean {
        if (entryName.contains('\\') || entryName.contains("..") || entryName.contains(':')) return false
        if (entryName.startsWith(MEDIA_PREFIX)) {
            val fileName = entryName.removePrefix(MEDIA_PREFIX)
            return fileName.isNotBlank() && !fileName.contains('/') && fileName != "."
        }
        if (entryName.startsWith(ATTACHMENTS_PREFIX)) {
            val parts = entryName.removePrefix(ATTACHMENTS_PREFIX).split('/')
            if (parts.size != 2) return false
            val (subdir, fileName) = parts
            return subdir in MediaStorageManager.ATTACHMENT_SUBDIRS &&
                fileName.isNotBlank() &&
                fileName != "."
        }
        return false
    }

    private inline fun <T> JSONArray?.mapObjects(transform: (JSONObject) -> T): List<T> {
        if (this == null) return emptyList()
        val out = ArrayList<T>(length())
        for (i in 0 until length()) {
            out += transform(getJSONObject(i))
        }
        return out
    }

    private fun JSONObject.optNullableLong(key: String): Long? =
        if (!has(key) || isNull(key)) null else getLong(key)

    private fun JSONObject.optNullableString(key: String): String? =
        if (!has(key) || isNull(key)) null else getString(key)

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, default: T): T =
        raw?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
}
