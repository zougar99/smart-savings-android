package com.smartsavings.app.util

import com.smartsavings.app.data.RoundUpEntity

/**
 * Reversible round-up micro-savings.
 *
 * Each round-up is a ledger row tied to exactly one expense. Deleting or editing
 * the expense reverses the linked round-up (or recalculates it), so the savings
 * balance can never drift away from the expenses that produced it.
 */
object RoundUpLedger {

    data class Adjustment(val savingsDelta: Double, val entry: RoundUpEntity?)

    fun calculate(
        amount: Double,
        expenseId: Long,
        date: Long,
        enabled: Boolean,
        step: Double = Money.ROUND_UP_STEP
    ): Adjustment {
        val delta = if (enabled && amount > 0.0) Money.roundUpDelta(amount, step) else 0.0
        val entry = if (delta > 0.0) {
            RoundUpEntity(expenseId = expenseId, amount = delta, date = date, active = true)
        } else null
        return Adjustment(savingsDelta = delta, entry = entry)
    }

    /** Net savings change when replacing an existing round-up with a new one. */
    fun replace(
        existing: RoundUpEntity?,
        amount: Double,
        expenseId: Long,
        date: Long,
        enabled: Boolean,
        step: Double = Money.ROUND_UP_STEP
    ): Adjustment {
        val previous = if (existing?.active == true) existing.amount else 0.0
        val desired = calculate(amount, expenseId, date, enabled, step)
        return Adjustment(
            savingsDelta = Money.subtract(desired.savingsDelta, previous),
            entry = desired.entry
        )
    }

    /** Savings change when a round-up is removed (expense deleted or feature disabled). */
    fun reversal(existing: RoundUpEntity?): Double =
        if (existing?.active == true) -Money.sanitize(existing.amount) else 0.0
}
