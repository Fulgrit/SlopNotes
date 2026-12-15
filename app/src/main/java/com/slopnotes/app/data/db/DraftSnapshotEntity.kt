package com.slopnotes.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

object DraftSnapshotReason {
    const val CLEARED = "CLEARED"
    const val OVERWRITTEN = "OVERWRITTEN"
    const val EDIT_CANCELLED = "EDIT_CANCELLED"
    const val MANUAL = "MANUAL"
}

@Entity(tableName = "draft_snapshots")
data class DraftSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val text: String,
    val savedAt: Long,
    val reason: String,
)
