package com.slopnotes.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "attachments",
    foreignKeys = [
        ForeignKey(
            entity = NoteEntity::class,
            parentColumns = ["id"],
            childColumns = ["noteId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("noteId")],
)
data class AttachmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val noteId: Long,
    /** Relative path inside `context.filesDir`, e.g. `media/att_1734012345_ab12cd34.jpg`. */
    val localPath: String,
    val mimeType: String,
    val width: Int,
    val height: Int,
    val sortOrder: Int,
    val createdAt: Long,
    val type: AttachmentType = AttachmentType.IMAGE,
    val displayName: String = "",
    val fileSizeBytes: Long = 0L,
    val durationMs: Long = 0L,
    val thumbnailPath: String? = null,
)
