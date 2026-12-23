package com.example.llmstock.worker

import com.example.llmstock.data.local.SyncBaselineDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Queues a sync once edits have been quiet for a while. */
@Singleton
class AutoSync @Inject constructor(
    private val dao: SyncBaselineDao,
    private val scheduler: SyncScheduler
) {
    fun start() {
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            dao.changeStamp().distinctUntilChanged().drop(1).collectLatest {
                delay(QUIET_MILLIS)
                scheduler.triggerImmediateSync()
            }
        }
    }

    private companion object {
        const val QUIET_MILLIS = 30_000L
    }
}
