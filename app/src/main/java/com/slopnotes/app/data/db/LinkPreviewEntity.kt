package com.slopnotes.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "link_previews")
data class LinkPreviewEntity(
    @PrimaryKey val url: String,
    val title: String,
    val fetchedAt: Long,
)
