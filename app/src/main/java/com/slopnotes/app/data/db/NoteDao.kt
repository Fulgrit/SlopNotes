package com.slopnotes.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NoteDao {
    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY createdAt ASC, id ASC")
    fun observeActive(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL ORDER BY createdAt ASC, id ASC")
    suspend fun getActive(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE id = :id AND deletedAt IS NULL")
    suspend fun getById(id: Long): NoteEntity?

    @Query("SELECT * FROM notes WHERE id IN (:ids) AND deletedAt IS NULL")
    suspend fun getByIds(ids: List<Long>): List<NoteEntity>

    @Query("SELECT * FROM notes ORDER BY id ASC")
    suspend fun getAll(): List<NoteEntity>

    @Insert
    suspend fun insert(note: NoteEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(notes: List<NoteEntity>)

    @Update
    suspend fun update(note: NoteEntity)

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL ORDER BY deletedAt DESC, id DESC")
    fun observeDeleted(): Flow<List<NoteEntity>>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL")
    suspend fun getDeleted(): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE deletedAt IS NOT NULL AND deletedAt < :cutoffMillis")
    suspend fun getDeletedBefore(cutoffMillis: Long): List<NoteEntity>

    @Query("UPDATE notes SET deletedAt = :deletedAt, isPinned = 0 WHERE id = :id")
    suspend fun softDelete(id: Long, deletedAt: Long)

    @Query("UPDATE notes SET deletedAt = :deletedAt, isPinned = 0 WHERE id IN (:ids)")
    suspend fun softDeleteByIds(ids: List<Long>, deletedAt: Long)

    @Query("UPDATE notes SET deletedAt = NULL WHERE id = :id")
    suspend fun restore(id: Long)

    @Query("UPDATE notes SET deletedAt = NULL WHERE id IN (:ids)")
    suspend fun restoreByIds(ids: List<Long>)

    @Query("DELETE FROM notes WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM notes WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM notes")
    suspend fun deleteAll()

    @Query("UPDATE notes SET isPinned = :isPinned WHERE id = :id")
    suspend fun setPinned(id: Long, isPinned: Boolean)

    @Query("UPDATE notes SET status = :status, exportId = :exportId WHERE id = :id")
    suspend fun setStatusAndExport(id: Long, status: NoteStatus, exportId: Long?)

    @Query("UPDATE notes SET status = :status, exportId = :exportId, exportedHash = :exportedHash WHERE id = :id")
    suspend fun setStatusExportAndHash(id: Long, status: NoteStatus, exportId: Long?, exportedHash: String?)

    @Query("UPDATE notes SET status = :status WHERE id = :id")
    suspend fun setStatus(id: Long, status: NoteStatus)

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND reminderAt IS NOT NULL AND reminderDismissed = 0 AND reminderAt > :nowMillis ORDER BY reminderAt ASC")
    suspend fun getUpcomingReminders(nowMillis: Long): List<NoteEntity>

    @Query("SELECT * FROM notes WHERE deletedAt IS NULL AND reminderAt IS NOT NULL AND reminderDismissed = 0")
    suspend fun getActiveReminders(): List<NoteEntity>

    @Query("UPDATE notes SET reminderAt = :reminderAt, reminderDismissed = :dismissed WHERE id = :id")
    suspend fun setReminder(id: Long, reminderAt: Long?, dismissed: Boolean)
}
