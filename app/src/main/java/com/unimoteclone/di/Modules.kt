package com.unimoteclone.di

import android.content.Context
import com.unimoteclone.data.database.AppDatabase
import com.unimoteclone.data.dao.AppSettingsDao
import com.unimoteclone.data.dao.CastingSessionDao
import com.unimoteclone.data.dao.IrCodeSetDao
import com.unimoteclone.data.dao.SavedTvDao
import com.unimoteclone.data.repository.CastingRepositoryImpl
import com.unimoteclone.data.repository.IrRepositoryImpl
import com.unimoteclone.data.repository.SettingsRepositoryImpl
import com.unimoteclone.data.repository.TvRepositoryImpl
import com.unimoteclone.domain.repository.CastingRepository
import com.unimoteclone.domain.repository.IrRepository
import com.unimoteclone.domain.repository.SettingsRepository
import com.unimoteclone.domain.repository.TvRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getDatabase(context)
    }

    @Provides
    fun provideSavedTvDao(db: AppDatabase): SavedTvDao = db.savedTvDao()

    @Provides
    fun provideIrCodeSetDao(db: AppDatabase): IrCodeSetDao = db.irCodeSetDao()

    @Provides
    fun provideCastingSessionDao(db: AppDatabase): CastingSessionDao = db.castingSessionDao()

    @Provides
    fun provideAppSettingsDao(db: AppDatabase): AppSettingsDao = db.appSettingsDao()
}

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideTvRepository(impl: TvRepositoryImpl): TvRepository = impl

    @Provides
    @Singleton
    fun provideIrRepository(impl: IrRepositoryImpl): IrRepository = impl

    @Provides
    @Singleton
    fun provideCastingRepository(impl: CastingRepositoryImpl): CastingRepository = impl

    @Provides
    @Singleton
    fun provideSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository = impl
}