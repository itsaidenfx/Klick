package com.unimoteclone.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Delete
import com.unimoteclone.data.entity.CastingSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CastingSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: CastingSessionEntity): Long

    @Update
    suspend fun update(session: CastingSessionEntity): Int

    @Delete
    suspend fun delete(session: CastingSessionEntity): Int

    @Query("SELECT * FROM casting_session WHERE tv_id = :tvId ORDER BY started_at DESC")
    fun getByTvId(tvId: Long): Flow<List<CastingSessionEntity>>

    @Query("SELECT * FROM casting_session WHERE id = :id")
    fun getById(id: Long): Flow<CastingSessionEntity?>

    @Query("SELECT * FROM casting_session WHERE status IN ('active', 'buffering')")
    fun getActiveSessions(): Flow<List<CastingSessionEntity>>

    @Query("DELETE FROM casting_session WHERE tv_id = :tvId AND status IN ('active', 'buffering')")
    suspend fun endActiveSessionsForTv(tvId: Long): Int
}