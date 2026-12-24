package com.smartsavings.app.util

import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.data.RecurringExpenseEntity
import java.util.TreeMap

/**
 * Cash-flow forecast over a rolling horizon (default 30 days).
 *
 * Combines *actual* future expenses with *recurring* expenses (rent, subscriptions,
 * salaries) to predict the money that will leave the wallet. Used by the Dashboard
 * projection and the smart insights.
 */
object CashflowForecast {

    const val HORIZON_DAYS = 30L
    const val DAY_MS = 86_400_000L

    data class DailyFlow(val dayStart: Long, var income: Double, var expense: Double) {
        val net: Double get() = income - expense
    }

    fun dailyFlows(now: Long, expenses: List<ExpenseEntity>, recurring: List<RecurringExpenseEntity>): List<DailyFlow> {
        val flows = TreeMap<Long, DailyFlow>()
        fun flowFor(dayStart: Long): DailyFlow {
            val existing = flows[dayStart]
            return if (existing != null) existing
            else DailyFlow(dayStart = dayStart, income = 0.0, expense = 0.0).also { flows[dayStart] = it }
        }

        val horizonEnd = now + HORIZON_DAYS * DAY_MS
        expenses.filter { it.date in now until horizonEnd }.forEach { e ->
            flowFor(DateUtils.dayStart(e.date)).expense += e.amount
        }
        for (item in recurring) {
            val occurrences = RecurringSchedule.occurrences(
                startMillis = item.startDate,
                lastGeneratedMillis = item.lastGeneratedDate,
                frequency = item.frequency,
                untilMillis = horizonEnd,
                maxOccurrences = 120
            )
            occurrences.filter { it >= now }.forEach { occurrence ->
                flowFor(DateUtils.dayStart(occurrence)).expense += item.amount
            }
        }

        return flows.values.sortedBy { it.dayStart }
    }

    fun totalForecastExpense(now: Long, expenses: List<ExpenseEntity>, recurring: List<RecurringExpenseEntity>): Double =
        dailyFlows(now, expenses, recurring).sumOf { it.expense }
}
