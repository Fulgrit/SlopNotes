package com.slopnotes.app.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "notes",
    indices = [Index("replyToId")],
)
data class NoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val replyToId: Long? = null,
    val status: NoteStatus = NoteStatus.NEW,
    /** Reserved for Stage 2. */
    val isPinned: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    /** Reserved for Stage 2; all Stage 1 queries filter `deletedAt IS NULL`. */
    val deletedAt: Long? = null,
    val exportId: Long? = null,
    val exportedHash: String? = null,
    /** Assigned categories, serialized with [CategoryCodec]. */
    val categories: String = "",
    val reminderAt: Long? = null,
    val reminderDismissed: Boolean = false,
)
