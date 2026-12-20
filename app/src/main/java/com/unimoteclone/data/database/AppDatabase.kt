package com.unimoteclone.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.unimoteclone.data.dao.AppSettingsDao
import com.unimoteclone.data.dao.CastingSessionDao
import com.unimoteclone.data.dao.IrCodeSetDao
import com.unimoteclone.data.dao.SavedTvDao
import com.unimoteclone.data.entity.AppSettingsEntity
import com.unimoteclone.data.entity.CastingSessionEntity
import com.unimoteclone.data.entity.IrCodeSetEntity
import com.unimoteclone.data.entity.SavedTvEntity

@Database(
    entities = [
        SavedTvEntity::class,
        IrCodeSetEntity::class,
        CastingSessionEntity::class,
        AppSettingsEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun savedTvDao(): SavedTvDao
    abstract fun irCodeSetDao(): IrCodeSetDao
    abstract fun castingSessionDao(): CastingSessionDao
    abstract fun appSettingsDao(): AppSettingsDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "unimote_db"
                ).fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
