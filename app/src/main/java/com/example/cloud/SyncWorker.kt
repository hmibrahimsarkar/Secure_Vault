package com.example.cloud

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

class SyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val syncEngine = SyncEngine.getInstance(applicationContext)
        val accessToken = syncEngine.getSavedAccessToken()
        val vaultKey = syncEngine.getActiveVaultKey()

        if (accessToken == null || vaultKey == null) {
            // Cannot sync in background without active unlocked key or token; keep queued for when user unlocks
            return Result.success()
        }

        return try {
            when (val res = syncEngine.performSync(accessToken, vaultKey)) {
                is SyncResult.Success, is SyncResult.NoChange -> Result.success()
                is SyncResult.Error -> {
                    if (res.error is CloudError.NetworkError ||
                        res.error is CloudError.RateLimitError ||
                        res.error is CloudError.ServerError
                    ) {
                        // Offline or transient server error: keep queued with exponential backoff
                        Result.retry()
                    } else {
                        Result.failure()
                    }
                }
            }
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "VaultSyncWorker"

        fun buildConstraints(wifiOnly: Boolean): Constraints {
            return Constraints.Builder()
                .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                .build()
        }

        fun enqueueOneTimeSync(context: Context, wifiOnly: Boolean = false) {
            val constraints = buildConstraints(wifiOnly)
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun schedulePeriodicSync(context: Context, wifiOnly: Boolean = false, intervalMinutes: Long = 60) {
            val constraints = buildConstraints(wifiOnly)
            val request = PeriodicWorkRequestBuilder<SyncWorker>(intervalMinutes, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }
    }
}
