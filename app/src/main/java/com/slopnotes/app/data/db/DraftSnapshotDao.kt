package com.slopnotes.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DraftSnapshotDao {
    @Query("SELECT * FROM draft_snapshots ORDER BY savedAt DESC, id DESC")
    fun observeAll(): Flow<List<DraftSnapshotEntity>>

    @Query("SELECT * FROM draft_snapshots ORDER BY savedAt DESC, id DESC LIMIT 1")
    suspend fun getLatest(): DraftSnapshotEntity?

    @Query("SELECT * FROM draft_snapshots ORDER BY id ASC")
    suspend fun getAll(): List<DraftSnapshotEntity>

    @Insert
    suspend fun insert(snapshot: DraftSnapshotEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(snapshots: List<DraftSnapshotEntity>)

    @Query(
        "DELETE FROM draft_snapshots WHERE id NOT IN " +
            "(SELECT id FROM draft_snapshots ORDER BY savedAt DESC, id DESC LIMIT :limit)",
    )
    suspend fun trimToLimit(limit: Int = 50)

    @Query("DELETE FROM draft_snapshots WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM draft_snapshots")
    suspend fun deleteAll()
}
