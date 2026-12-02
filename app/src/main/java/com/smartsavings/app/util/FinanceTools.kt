package com.smartsavings.app.util

import com.smartsavings.app.data.CategoryBudgetEntity
import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.data.RecurringExpenseEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object FinanceTools {

    data class SafeToSpend(
        val daily: Double,
        val remainingThisMonth: Double,
        val daysLeft: Int
    )

    data class EmergencyFund(
        val monthsCovered: Double,
        val targetMonths: Int = 6,
        val targetAmount: Double,
        val gap: Double
    )

    data class NetWorth(
        val total: Double,
        val savings: Double,
        val owedToMe: Double,
        val iOwe: Double
    )

    data class GoalPlan(
        val monthlyNeeded: Double,
        val monthsToGoal: Int,
        val onTrack: Boolean
    )

    data class SubscriptionCandidate(
        val name: String,
        val amount: Double,
        val count: Int
    )

    data class BudgetRollover(
        val category: String,
        val unspent: Double
    )

    fun safeToSpend(
        monthIncome: Double,
        monthExpenses: Double,
        now: Long = System.currentTimeMillis()
    ): SafeToSpend {
        val zone = ZoneId.systemDefault()
        val date = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val ym = YearMonth.from(date)
        val daysInMonth = ym.lengthOfMonth()
        val daysLeft = (daysInMonth - date.dayOfMonth + 1).coerceAtLeast(1)
        val remaining = (monthIncome - monthExpenses).coerceAtLeast(0.0)
        return SafeToSpend(daily = remaining / daysLeft, remainingThisMonth = remaining, daysLeft = daysLeft)
    }

    fun emergencyFund(savingsCurrent: Double, monthExpenses: Double, targetMonths: Int = 6): EmergencyFund {
        val avg = monthExpenses.coerceAtLeast(0.0)
        val months = if (avg <= 0.0) 0.0 else savingsCurrent / avg
        val target = avg * targetMonths
        return EmergencyFund(monthsCovered = months, targetMonths = targetMonths, targetAmount = target, gap = (target - savingsCurrent).coerceAtLeast(0.0))
    }

    fun netWorth(savingsCurrent: Double, debts: List<DebtEntity>): NetWorth {
        val summary = DebtMath.summarize(debts)
        val total = savingsCurrent + summary.owedToMe - summary.iOwe
        return NetWorth(total = total, savings = savingsCurrent, owedToMe = summary.owedToMe, iOwe = summary.iOwe)
    }

    fun goalPlan(savingsCurrent: Double, savingsGoal: Double, monthIncome: Double, monthExpenses: Double): GoalPlan {
        val remaining = (savingsGoal - savingsCurrent).coerceAtLeast(0.0)
        val monthlyCapacity = (monthIncome - monthExpenses).coerceAtLeast(0.0)
        if (remaining <= 0.0) return GoalPlan(0.0, 0, true)
        if (monthlyCapacity <= 0.0) return GoalPlan(remaining, Int.MAX_VALUE, false)
        val months = kotlin.math.ceil(remaining / monthlyCapacity).toInt().coerceAtLeast(1)
        return GoalPlan(monthlyNeeded = remaining / months, monthsToGoal = months, onTrack = months <= 12)
    }

    fun spendingPersona(categorySpending: Map<String, Double>): String {
        if (categorySpending.isEmpty()) return "Nouveau"
        val total = categorySpending.values.sum().takeIf { it > 0 } ?: return "Nouveau"
        val top = categorySpending.maxByOrNull { it.value } ?: return "Équilibré"
        val ratio = top.value / total
        return when {
            top.key.equals("Food", true) && ratio > 0.4 -> "Foodie"
            top.key.equals("Transport", true) && ratio > 0.35 -> "Mobile"
            top.key.equals("Bills", true) && ratio > 0.35 -> "Organisé"
            top.key.equals("Rent", true) && ratio > 0.45 -> "Foyer"
            ratio < 0.3 -> "Équilibré"
            else -> "Focus ${top.key}"
        }
    }

    fun detectSubscriptions(expenses: List<ExpenseEntity>, now: Long = System.currentTimeMillis()): List<SubscriptionCandidate> {
        val cutoff = now - 90L * 86_400_000L
        val recent = expenses.filter { it.date >= cutoff }
        return recent.groupBy { normalizeName(it.note.ifBlank { it.category }) }
            .mapNotNull { (name, items) ->
                if (items.size < 2) return@mapNotNull null
                val amounts = items.map { it.amount }
                val avg = amounts.average()
                if (avg <= 0.0) return@mapNotNull null
                val stable = amounts.all { abs(it - avg) / avg < 0.15 }
                if (!stable) return@mapNotNull null
                SubscriptionCandidate(name = name, amount = avg, count = items.size)
            }
            .sortedByDescending { it.amount * it.count }
            .take(5)
    }

    fun budgetRollovers(
        expenses: List<ExpenseEntity>,
        budgets: List<CategoryBudgetEntity>,
        now: Long = System.currentTimeMillis()
    ): List<BudgetRollover> {
        if (budgets.isEmpty()) return emptyList()
        val zone = ZoneId.systemDefault()
        val current = YearMonth.from(Instant.ofEpochMilli(now).atZone(zone).toLocalDate())
        val prev = current.minusMonths(1)
        val start = prev.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = current.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val prevSpent = expenses.filter { it.date in start until end }
            .groupBy { it.category }
            .mapValues { (_, items) -> items.sumOf { it.amount } }
        return budgets.mapNotNull { b ->
            val spent = prevSpent[b.category] ?: 0.0
            val unspent = (b.monthlyLimit - spent).coerceAtLeast(0.0)
            if (unspent > 0.0) BudgetRollover(b.category, unspent) else null
        }.sortedByDescending { it.unspent }
    }

    fun scenarioSave(savingsCurrent: Double, savingsGoal: Double, monthlySave: Double): Int {
        val remaining = (savingsGoal - savingsCurrent).coerceAtLeast(0.0)
        if (remaining <= 0.0) return 0
        if (monthlySave <= 0.0) return Int.MAX_VALUE
        return kotlin.math.ceil(remaining / monthlySave).toInt()
    }

    fun scenarioExpense(monthIncome: Double, monthExpenses: Double, extraExpense: Double): Double =
        (monthIncome - monthExpenses - extraExpense)

    data class RescuePlan(
        val onTrack: Boolean,
        val daysLeft: Int,
        val goal: Double,
        val saved: Double,
        val requiredDailySave: Double,
        val capacityDaily: Double,
        val deficit: Double
    )

    /**
     * End-of-month rescue plan: how much must still be saved (per day) to hit the
     * savings goal by the end of the month, and how much room is left in the budget.
     * When `onTrack` is false the app should surface an automatic corrective suggestion.
     */
    fun rescuePlan(
        goal: Double,
        saved: Double,
        monthIncome: Double,
        monthExpenses: Double,
        daysLeft: Int
    ): RescuePlan {
        val safeDays = daysLeft.coerceAtLeast(1)
        val remaining = (goal - saved).coerceAtLeast(0.0)
        val capacityDaily = ((monthIncome - monthExpenses).coerceAtLeast(0.0)) / safeDays
        val requiredDailySave = if (remaining > 0.0) remaining / safeDays else 0.0
        return RescuePlan(
            onTrack = remaining <= 0.0 || requiredDailySave <= capacityDaily,
            daysLeft = daysLeft,
            goal = goal,
            saved = saved,
            requiredDailySave = requiredDailySave,
            capacityDaily = capacityDaily,
            deficit = (requiredDailySave - capacityDaily).coerceAtLeast(0.0)
        )
    }

    /**
     * Cash runway: how many days the current savings balance can cover at the
     * current average daily burn before cash runs out.
     */
    fun cashRunway(savingsCurrent: Double, monthExpenses: Double, daysInMonth: Int): Int {
        if (savingsCurrent <= 0.0) return 0
        val avgDaily = monthExpenses / daysInMonth.coerceAtLeast(1)
        if (avgDaily <= 0.0) return Int.MAX_VALUE
        return (savingsCurrent / avgDaily).toInt().coerceAtLeast(0)
    }

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ").take(32).ifBlank { "abonnement" }
}
