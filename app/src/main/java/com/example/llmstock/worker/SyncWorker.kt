package com.example.llmstock.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.llmstock.data.sync.B2SyncManager
import com.example.llmstock.data.sync.SyncResult
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val b2SyncManager: B2SyncManager
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return when (b2SyncManager.sync()) {
            is SyncResult.Success -> Result.success()
            SyncResult.MissingCredentials -> Result.success()
            is SyncResult.Error -> Result.retry()
        }
    }
}
