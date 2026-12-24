package com.smartsavings.app.util

import com.smartsavings.app.R
import com.smartsavings.app.data.CategoryBudgetEntity
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Financial Health Score — composite on-device score from 0 to 100.
 *
 * Components (weights sum to 100):
 *  - savings rate                 (30 pts): share of income kept after expenses.
 *  - debt / credit position       (20 pts): net position > 0 means net creditor.
 *  - budget discipline            ( 15 pts): share of active budgets respected.
 *  - savings goal progress       ( 15 pts): progress toward the savings goal.
 *  - consistency streak          ( 10 pts): days in a row with a logged expense.
 */
object HealthScore {

    const val MAX_SCORE = 100

    fun label(score: Int): String = when {
        score >= 80 -> AppStrings.get(R.string.score_excellent)
        score >= 65 -> AppStrings.get(R.string.score_good)
        score >= 50 -> AppStrings.get(R.string.score_average)
        else -> AppStrings.get(R.string.score_poor)
    }

    fun tone(score: Int): String = when {
        score >= 80 -> "good"
        score >= 50 -> "info"
        else -> "warn"
    }

    fun compute(
        income: Double,
        spent: Double,
        savingsCurrent: Double,
        savingsGoal: Double,
        netPosition: Double,
        owedToMe: Double,
        iOwe: Double,
        budgets: List<CategoryBudgetEntity>,
        categorySpending: Map<String, Double>,
        streak: Int
    ): Int {
        // 1) Savings rate — how much of the income survived the month.
        val savingsRate = if (income > 0.0) ((income - spent) / income).coerceIn(0.0, 1.0) else 0.0
        val savingsPts = (savingsRate * 30.0).roundToInt().coerceIn(0, 30)

        // 2) Debt / credit position — net worth of the lending side.
        val exposure = abs(netPosition) + abs(owedToMe) + abs(iOwe)
        val debtPts = (20.0 * (if (exposure > 0.0) (netPosition / exposure).coerceIn(0.0, 1.0) else 1.0))
            .roundToInt()
            .coerceIn(0, 20)

        // 3) Budget discipline — share of active budgets respected.
        val relevant = budgets.filter { it.monthlyLimit > 0.0 }
        val adherence = if (relevant.isEmpty()) 1.0
        else relevant.count { b -> (categorySpending[b.category] ?: 0.0) <= b.monthlyLimit }.toDouble() / relevant.size
        val budgetPts = (adherence * 15.0).roundToInt().coerceIn(0, 15)

        // 4) Savings goal progress.
        val goalProgress = if (savingsGoal > 0.0) (savingsCurrent / savingsGoal).coerceIn(0.0, 1.0) else 0.0
        val goalPts = (goalProgress * 15.0).roundToInt().coerceIn(0, 15).let { if (savingsGoal > 0.0) it else 5 }

        // 5) Consistency.
        val consistencyPts = minOf(streak.coerceAtLeast(0), 10)

        val score = (savingsPts + debtPts + budgetPts + goalPts + consistencyPts).coerceIn(0, MAX_SCORE)
        return score
    }
}
