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
            // Give up eventually: syncs queued behind this one must not wait forever.
            SyncResult.Busy, is SyncResult.Error -> if (runAttemptCount < 5) Result.retry() else Result.failure()
            // Retrying cannot help until the app is updated.
            SyncResult.UpdateRequired -> Result.success()
        }
    }
}
