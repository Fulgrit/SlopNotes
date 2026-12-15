package com.slopnotes.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AttachmentDao {
    @Query("SELECT * FROM attachments ORDER BY sortOrder ASC, id ASC")
    fun observeAll(): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments ORDER BY sortOrder ASC, id ASC")
    suspend fun getAll(): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE noteId = :noteId ORDER BY sortOrder ASC, id ASC")
    suspend fun getForNote(noteId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments WHERE noteId IN (:noteIds) ORDER BY sortOrder ASC, id ASC")
    suspend fun getForNotes(noteIds: List<Long>): List<AttachmentEntity>

    @Insert
    suspend fun insertAll(attachments: List<AttachmentEntity>)

    @Query("DELETE FROM attachments WHERE noteId = :noteId")
    suspend fun deleteForNote(noteId: Long)

    @Query("DELETE FROM attachments WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("UPDATE attachments SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    @Query("DELETE FROM attachments")
    suspend fun deleteAll()
}
