package com.smartsavings.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.smartsavings.app.SmartSavingsApplication
import com.smartsavings.app.R
import com.smartsavings.app.util.AppStrings
import com.smartsavings.app.util.DateUtils
import com.smartsavings.app.util.DebtMath
import com.smartsavings.app.util.MoneyFormatter
import kotlinx.coroutines.flow.first
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val repo = (applicationContext as SmartSavingsApplication).container.repository
        val settings = repo.observeSettings().first() ?: return Result.success()
        val currency = settings.currency

        if (settings.dailyReminderEnabled) {
            val dashboard = runCatching { repo.observeDashboard().first() }.getOrNull()
            val debts = runCatching { repo.observeDebts().first() }.getOrDefault(emptyList())
            val debtSummary = DebtMath.summarize(debts)
            val spent = dashboard?.monthExpenses ?: 0.0
            val income = dashboard?.monthIncome ?: 0.0
            val remaining = (income - spent).coerceAtLeast(0.0)
            val msg = buildString {
                append(AppStrings.get(R.string.notif_daily_msg, MoneyFormatter.format(spent, currency)))
                if (income > 0) append(AppStrings.get(R.string.notif_daily_remain, MoneyFormatter.format(remaining, currency)))
                if (debtSummary.overdueCount > 0) append(AppStrings.get(R.string.notif_daily_overdue, debtSummary.overdueCount))
            }
            NotificationHelper.show(applicationContext, 1001, AppStrings.get(R.string.notif_daily_title), msg)
        }

        if (settings.budgetAlertsEnabled) {
            val dashboard = runCatching { repo.observeDashboard().first() }.getOrNull()
            dashboard?.budgets?.forEachIndexed { idx, b ->
                val spent = dashboard.categorySpending[b.category] ?: 0.0
                if (b.monthlyLimit > 0 && spent >= b.monthlyLimit) {
                    NotificationHelper.show(
                        applicationContext, 2000 + idx,
                        AppStrings.get(R.string.notif_budget_over_title, b.category),
                        "${MoneyFormatter.format(spent, currency)} / ${MoneyFormatter.format(b.monthlyLimit, currency)}"
                    )
                } else if (b.monthlyLimit > 0 && spent >= b.monthlyLimit * 0.8) {
                    NotificationHelper.show(
                        applicationContext, 2100 + idx,
                        AppStrings.get(R.string.notif_budget_near_title, b.category),
                        "${MoneyFormatter.format(spent, currency)} / ${MoneyFormatter.format(b.monthlyLimit, currency)}"
                    )
                }
            }
        }

        schedule(applicationContext, settings.reminderHour, settings.reminderMinute)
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
