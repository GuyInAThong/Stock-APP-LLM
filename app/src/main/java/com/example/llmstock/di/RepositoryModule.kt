package com.example.llmstock.di

import com.example.llmstock.data.local.ItemDao
import com.example.llmstock.data.local.LocationDao
import com.example.llmstock.data.repository.LocationRepository
import com.example.llmstock.data.repository.StockRepository
import com.example.llmstock.data.sync.B2SyncManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {

    @Provides
    @Singleton
    fun provideStockRepository(
        itemDao: ItemDao,
        b2SyncManager: B2SyncManager
    ): StockRepository {
        return StockRepository(itemDao, b2SyncManager)
    }

    @Provides
    @Singleton
    fun provideLocationRepository(
        locationDao: LocationDao
    ): LocationRepository {
        return LocationRepository(locationDao)
    }
}
