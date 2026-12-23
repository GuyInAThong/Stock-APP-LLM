package com.example.llmstock.di

import android.content.Context
import com.example.llmstock.data.local.AppDatabase
import com.example.llmstock.data.local.ItemDao
import com.example.llmstock.data.local.LocationDao
import com.example.llmstock.data.local.SyncBaselineDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return AppDatabase.getDatabase(context)
    }

    @Provides
    @Singleton
    fun provideItemDao(database: AppDatabase): ItemDao {
        return database.itemDao()
    }

    @Provides
    @Singleton
    fun provideLocationDao(database: AppDatabase): LocationDao {
        return database.locationDao()
    }

    @Provides
    @Singleton
    fun provideSyncBaselineDao(database: AppDatabase): SyncBaselineDao {
        return database.syncBaselineDao()
    }
}
