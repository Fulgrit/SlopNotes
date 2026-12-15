package com.slopnotes.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface LinkPreviewDao {
    @Query("SELECT * FROM link_previews WHERE url = :url")
    suspend fun getByUrl(url: String): LinkPreviewEntity?

    @Query("SELECT * FROM link_previews")
    suspend fun getAll(): List<LinkPreviewEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preview: LinkPreviewEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(previews: List<LinkPreviewEntity>)

    @Query("DELETE FROM link_previews")
    suspend fun deleteAll()
}
