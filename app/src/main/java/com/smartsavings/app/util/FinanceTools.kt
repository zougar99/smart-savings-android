package com.smartsavings.app.util

import com.smartsavings.app.R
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

    data class CategoryTrend(
        val category: String,
        val current: Double,
        val previousComparable: Double,
        val change: Double,
        val changePercent: Double?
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
        if (categorySpending.isEmpty()) return AppStrings.get(R.string.persona_new)
        val total = categorySpending.values.sum().takeIf { it > 0 } ?: return AppStrings.get(R.string.persona_new)
        val top = categorySpending.maxByOrNull { it.value } ?: return AppStrings.get(R.string.persona_balanced)
        val ratio = top.value / total
        return when {
            top.key.equals("Food", true) && ratio > 0.4 -> AppStrings.get(R.string.persona_foodie)
            top.key.equals("Transport", true) && ratio > 0.35 -> AppStrings.get(R.string.persona_mobile)
            top.key.equals("Bills", true) && ratio > 0.35 -> AppStrings.get(R.string.persona_organized)
            top.key.equals("Rent", true) && ratio > 0.45 -> AppStrings.get(R.string.persona_home)
            ratio < 0.3 -> AppStrings.get(R.string.persona_balanced)
            else -> AppStrings.get(R.string.persona_focus, top.key)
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

    /** Compare this month with the same elapsed portion of the prior month (not full-month totals). */
    fun categoryTrends(expenses: List<ExpenseEntity>, now: Long = System.currentTimeMillis()): List<CategoryTrend> {
        val zone = ZoneId.systemDefault()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        val currentMonth = YearMonth.from(today)
        val previousMonth = currentMonth.minusMonths(1)
        val comparableDay = today.dayOfMonth.coerceAtMost(previousMonth.lengthOfMonth())
        val currentStart = currentMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val currentEnd = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val previousStart = previousMonth.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val previousEnd = previousMonth.atDay(comparableDay).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val current = expenses.filter { it.date in currentStart until currentEnd }
            .groupBy { it.category.trim() }
            .mapValues { (_, rows) -> rows.sumOf { it.amount } }
        val previous = expenses.filter { it.date in previousStart until previousEnd }
            .groupBy { it.category.trim() }
            .mapValues { (_, rows) -> rows.sumOf { it.amount } }
        return (current.keys + previous.keys).distinct().map { category ->
            val thisPeriod = current[category] ?: 0.0
            val priorPeriod = previous[category] ?: 0.0
            CategoryTrend(
                category = category,
                current = thisPeriod,
                previousComparable = priorPeriod,
                change = thisPeriod - priorPeriod,
                changePercent = if (priorPeriod > 0.0) (thisPeriod - priorPeriod) / priorPeriod * 100.0 else null
            )
        }.filter { it.current > 0.0 || it.previousComparable > 0.0 }
            .sortedByDescending { abs(it.change) }
    }

    fun scenarioSave(savingsCurrent: Double, savingsGoal: Double, monthlySave: Double): Int {
        val remaining = (savingsGoal - savingsCurrent).coerceAtLeast(0.0)
        if (remaining <= 0.0) return 0
        if (monthlySave <= 0.0) return Int.MAX_VALUE
        return kotlin.math.ceil(remaining / monthlySave).toInt()
    }

    fun scenarioExpense(monthIncome: Double, monthExpenses: Double, extraExpense: Double): Double =
        (monthIncome - monthExpenses - extraExpense)

    private fun normalizeName(raw: String): String =
        raw.trim().lowercase().replace(Regex("\\s+"), " ").take(32).ifBlank { "abonnement" }
}
