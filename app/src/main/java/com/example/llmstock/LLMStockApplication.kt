package com.example.llmstock

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.WorkManager
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.example.llmstock.di.ApiModule
import okhttp3.OkHttpClient
import com.example.llmstock.data.SettingsManager
import com.example.llmstock.data.model.FreshnessDefaults
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import com.example.llmstock.worker.AutoSync
import com.example.llmstock.worker.ExpiryNotificationScheduler
import com.example.llmstock.worker.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LLMStockApplication : Application(), Configuration.Provider, ImageLoaderFactory {

    /** Used by every AsyncImage. Identifies the app, which Wikimedia requires for picture downloads. */
    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .okHttpClient {
            OkHttpClient.Builder()
                .addInterceptor { chain ->
                    chain.proceed(
                        chain.request().newBuilder().header("User-Agent", ApiModule.USER_AGENT).build()
                    )
                }
                .build()
        }
        .build()

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var settingsManager: SettingsManager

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
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            settingsManager.categoryFreshDaysFlow
                .catch { Log.e("LLMStockApp", "Failed to read category periods", it) }
                .collect { FreshnessDefaults.overrides = it }
        }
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

