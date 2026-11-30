package com.smartsavings.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.smartsavings.app.SmartSavingsApplication
import com.smartsavings.app.util.DateUtils
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as SmartSavingsApplication).container.repository
        val settings = repo.observeSettings().first()
        if (settings?.dailyReminderEnabled == true) {
            NotificationHelper.show(
                applicationContext,
                1001,
                "Smart Savings",
                "Pensez à noter vos dépenses du jour 📝"
            )
        }
        schedule(applicationContext, settings?.reminderHour ?: 20, settings?.reminderMinute ?: 0)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "daily_reminder"

        fun schedule(context: Context, hour: Int, minute: Int) {
            val now = LocalDateTime.now()
            var next = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delay = java.time.Duration.between(now, next).toMillis().coerceAtLeast(60_000L)
            val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(delay, TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        fun cancel(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }
}
