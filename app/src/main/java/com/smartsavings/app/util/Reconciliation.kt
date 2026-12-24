package com.smartsavings.app.util

import com.smartsavings.app.data.DebtEntity

/**
 * Transparent reconciliation between a user-entered wallet/bank balance and
 * what Smart Savings can infer from its own records.
 *
 * Estimated wallet = savings pool + (this month's income - this month's expenses)
 *                    - amounts already allocated to named goals.
 * This is an estimate, not a bank feed: pending transfers, cash outside the app
 * and manually edited balances explain most differences.
 */
object Reconciliation {

    data class Result(
        val enteredBalance: Double,
        val estimatedBalance: Double,
        val difference: Double,
        /** Suggested change to the savings pool to make the estimate match the entered balance. */
        val suggestedSavingsAdjustment: Double,
        val formulaBreakdown: List<Pair<String, Double>>
    )

    fun reconcile(
        enteredBalance: Double,
        savingsCurrent: Double,
        monthIncome: Double,
        monthExpenses: Double,
        goalAllocated: Double,
        debts: List<DebtEntity> = emptyList()
    ): Result {
        val breakdown = listOf(
            "Savings pool" to Money.round(savingsCurrent),
            "Month income" to Money.round(monthIncome),
            "Month expenses" to -Money.round(monthExpenses),
            "Goal envelopes" to -Money.round(goalAllocated)
        )
        val estimated = Money.sum(breakdown.map { it.second })
        val difference = Money.subtract(enteredBalance, estimated)
        val overdue = debts.count { DebtMath.isOverdue(it) }
        return Result(
            enteredBalance = Money.round(enteredBalance),
            estimatedBalance = estimated,
            difference = difference,
            suggestedSavingsAdjustment = difference,
            formulaBreakdown = breakdown + listOf("Overdue debts (informational)" to overdue.toDouble())
        )
    }
}
