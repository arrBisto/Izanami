package com.arrbisto.izanami.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class MemoryConsolidationWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        NativeIzanamiBridge.init(applicationContext)
        val mergedCount = NativeIzanamiBridge.hippocampusConsolidateNow()
        NativeIzanamiBridge.scratchpadPost(
            channel = "swarm_handoff",
            authorFiber = "memory.hippocampus",
            note = "Idle consolidation completed (promoted/merged=$mergedCount)"
        )
        Result.success()
    }

    companion object {
        private const val UNIQUE_WORK_NAME = "izanami_nightly_hippocampus_consolidation"

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiresCharging(true)
                .setRequiresDeviceIdle(true)
                .build()

            val request = PeriodicWorkRequestBuilder<MemoryConsolidationWorker>(
                repeatInterval = 12,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setConstraints(constraints)
                .build()

            runCatching {
                WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                    UNIQUE_WORK_NAME,
                    ExistingPeriodicWorkPolicy.KEEP,
                    request
                )
            }
        }
    }
}
