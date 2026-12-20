package com.unimoteclone.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import androidx.room.Delete
import com.unimoteclone.data.entity.AppSettingsEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AppSettingsDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(setting: AppSettingsEntity): Long

    @Update
    suspend fun update(setting: AppSettingsEntity): Int

    @Delete
    suspend fun delete(setting: AppSettingsEntity): Int

    @Query("SELECT * FROM app_settings WHERE key = :key")
    fun getByKey(key: String): Flow<AppSettingsEntity?>

    @Query("SELECT * FROM app_settings")
    fun getAll(): Flow<List<AppSettingsEntity>>

    @Query("DELETE FROM app_settings WHERE key = :key")
    suspend fun deleteByKey(key: String): Int
}