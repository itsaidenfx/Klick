package com.unimoteclone.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Delete
import com.unimoteclone.data.entity.SavedTvEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedTvDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(tv: SavedTvEntity): Long

    @Update
    suspend fun update(tv: SavedTvEntity): Int

    @Delete
    suspend fun delete(tv: SavedTvEntity): Int

    @Query("DELETE FROM saved_tv WHERE id = :id")
    suspend fun deleteById(id: Long): Int

    @Query("SELECT * FROM saved_tv ORDER BY sort_order ASC, last_connected_at DESC")
    fun getAll(): Flow<List<SavedTvEntity>>

    @Query("SELECT * FROM saved_tv WHERE id = :id")
    fun getById(id: Long): Flow<SavedTvEntity?>

    @Query("SELECT * FROM saved_tv WHERE connection_type = :type ORDER BY sort_order ASC")
    fun getByConnectionType(type: String): Flow<List<SavedTvEntity>>

    @Query("SELECT * FROM saved_tv WHERE auto_reconnect = 1 ORDER BY last_connected_at DESC LIMIT 1")
    fun getAutoReconnectCandidate(): Flow<SavedTvEntity?>

    @Query("SELECT * FROM saved_tv WHERE ip_address = :ip AND mac_address = :mac")
    fun findByIpAndMac(ip: String, mac: String): Flow<SavedTvEntity?>

    @Query("UPDATE saved_tv SET last_connected_at = :time, updated_at = :time WHERE id = :id")
    suspend fun updateLastConnected(id: Long, time: Long): Int

    @Query("UPDATE saved_tv SET sort_order = :order WHERE id = :id")
    suspend fun updateSortOrder(id: Long, order: Int): Int
}