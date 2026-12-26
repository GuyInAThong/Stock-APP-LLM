package com.example.llmstock

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import com.example.llmstock.worker.AutoSync
import com.example.llmstock.worker.ExpiryNotificationScheduler
import com.example.llmstock.worker.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LLMStockApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var autoSync: AutoSync

    @Inject
    lateinit var expiryNotificationScheduler: ExpiryNotificationScheduler

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        try {
            WorkManager.initialize(this, workManagerConfiguration)
            syncScheduler.schedulePeriodicSync()
            expiryNotificationScheduler.scheduleDaily()
            autoSync.start()
            // Fetch what other devices changed as soon as the app opens.
            syncScheduler.triggerImmediateSync()
        } catch (e: Exception) {
            Log.e("LLMStockApp", "Failed to initialize or schedule WorkManager", e)
        }
    }
}

