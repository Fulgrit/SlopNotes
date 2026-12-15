package com.slopnotes.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "exports")
data class ExportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val exportNumber: Int,
    val createdAt: Long,
    val notesCount: Int,
    /** Pairs `noteId:previousStatus` separated by commas, e.g. `12:NEW,15:MODIFIED`. */
    val rollbackSnapshot: String,
)
