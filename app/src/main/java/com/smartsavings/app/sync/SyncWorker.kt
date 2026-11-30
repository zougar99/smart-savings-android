package com.smartsavings.app.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.smartsavings.app.SmartSavingsApplication
import java.util.concurrent.TimeUnit

class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as SmartSavingsApplication).container
        if (!container.repository.syncState().autoSync) return Result.success()

        val token = DriveAuth.token(applicationContext)
            ?: return Result.success() // User must grant Drive access once in the app.

        return runCatching { container.syncEngine.sync(token) }
            .fold(
                onSuccess = { Result.success() },
                onFailure = { error ->
                    container.repository.updateSyncState {
                        it.copy(lastError = error.message ?: "Erreur de synchronisation")
                    }
                    if (error is DriveException && error.message?.contains("401") == true) Result.failure()
                    else Result.retry()
                }
            )
    }

    companion object {
        private const val PERIODIC_NAME = "smart_savings_drive_sync"
        private const val ONCE_NAME = "smart_savings_drive_sync_now"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun syncNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(ONCE_NAME, ExistingWorkPolicy.REPLACE, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(PERIODIC_NAME)
        }
    }
}
