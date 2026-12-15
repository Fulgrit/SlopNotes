package com.slopnotes.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ExportDao {
    @Query("SELECT * FROM exports ORDER BY createdAt ASC, id ASC")
    fun observeAll(): Flow<List<ExportEntity>>

    @Query("SELECT * FROM exports ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun getLatest(): ExportEntity?

    @Query("SELECT COALESCE(MAX(exportNumber), 0) FROM exports")
    suspend fun getMaxNumber(): Int

    @Query("SELECT * FROM exports ORDER BY id ASC")
    suspend fun getAll(): List<ExportEntity>

    @Insert
    suspend fun insert(export: ExportEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(exports: List<ExportEntity>)

    @Query("DELETE FROM exports WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM exports")
    suspend fun deleteAll()
}
