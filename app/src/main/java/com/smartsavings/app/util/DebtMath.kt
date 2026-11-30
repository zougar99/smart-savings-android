package com.smartsavings.app.util

import com.smartsavings.app.data.DebtEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.max

/**
 * Helpers for the loan / credit module.
 *
 * Semantics:
 *  - owed_to_me : I lent money, so the amount is an asset that should come back.
 *  - i_owe      : someone lent me money, so the amount is a liability.
 */
object DebtMath {

    const val TYPE_OWED_TO_ME = "owed_to_me"
    const val TYPE_I_OWE = "i_owe"

    fun remaining(debt: DebtEntity): Double =
        max(0.0, debt.amount - debt.paidAmount).let { if (debt.settled) 0.0 else it }

    fun repaid(debt: DebtEntity): Double = debt.paidAmount.coerceIn(0.0, debt.amount)

    fun progress(debt: DebtEntity): Float =
        if (debt.amount <= 0.0) 0f else (repaid(debt) / debt.amount).toFloat().coerceIn(0f, 1f)

    fun isLent(debt: DebtEntity): Boolean = debt.type == TYPE_OWED_TO_ME

    fun todayStart(): Long =
        LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    /** Positive = due in N days, negative = N days overdue, null = no due date. */
    fun daysUntilDue(debt: DebtEntity, now: Long = System.currentTimeMillis()): Long? {
        val due = debt.dueDate ?: return null
        val dueDay = Instant.ofEpochMilli(due).atZone(ZoneId.systemDefault()).toLocalDate()
        val nowDay = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
        return ChronoUnit.DAYS.between(nowDay, dueDay)
    }

    fun isOverdue(debt: DebtEntity, now: Long = System.currentTimeMillis()): Boolean =
        !debt.settled && remaining(debt) > 0.0 && (daysUntilDue(debt, now) ?: Long.MAX_VALUE) < 0

    fun isDueSoon(debt: DebtEntity, now: Long = System.currentTimeMillis(), withinDays: Long = 7): Boolean {
        val days = daysUntilDue(debt, now) ?: return false
        return !debt.settled && remaining(debt) > 0.0 && days in 0..withinDays
    }

    /** Order used by the avalanche strategy: highest interest first. */
    fun avalancheOrder(debts: List<DebtEntity>): List<DebtEntity> =
        debts.filter { !it.settled && remaining(it) > 0.0 }
            .sortedWith(compareByDescending<DebtEntity> { it.interestRate }.thenBy { remaining(it) })

    /** Order used by the snowball strategy: smallest balance first. */
    fun snowballOrder(debts: List<DebtEntity>): List<DebtEntity> =
        debts.filter { !it.settled && remaining(it) > 0.0 }
            .sortedBy { remaining(it) }

    /** Rough future value of the outstanding balance with simple annual interest. */
    fun projectedBalance(debt: DebtEntity, inDays: Long): Double {
        val outstanding = remaining(debt)
        if (outstanding <= 0.0 || debt.interestRate <= 0.0) return outstanding
        val years = inDays / 365.0
        return outstanding * (1.0 + debt.interestRate / 100.0 * years)
    }

    /** Monthly interest cost of what I owe, ignoring capital repayment. */
    fun monthlyInterestCost(debts: List<DebtEntity>): Double =
        debts.filter { !it.settled && !isLent(it) }
            .sumOf { remaining(it) * (it.interestRate / 100.0) / 12.0 }

    data class InstallmentPlan(
        val months: Int,
        val monthlyPayment: Double,
        val totalPaid: Double,
        val totalInterest: Double
    )

    /** Number of months needed to clear [debt] at [monthlyPayment], including simple interest. */
    fun installmentPlan(debt: DebtEntity, monthlyPayment: Double): InstallmentPlan? {
        val outstanding = remaining(debt)
        if (outstanding <= 0.0 || monthlyPayment <= 0.0) return null
        val monthlyRate = debt.interestRate / 100.0 / 12.0
        if (monthlyRate <= 0.0) {
            val months = kotlin.math.ceil(outstanding / monthlyPayment).toInt()
            return InstallmentPlan(months, monthlyPayment, months * monthlyPayment, 0.0)
        }
        // If the payment does not even cover interest, the debt never clears.
        if (monthlyPayment <= outstanding * monthlyRate) return null
        val months = kotlin.math.ceil(
            -kotlin.math.ln(1.0 - monthlyRate * outstanding / monthlyPayment) /
                kotlin.math.ln(1.0 + monthlyRate)
        ).toInt()
        val total = months * monthlyPayment
        return InstallmentPlan(months, monthlyPayment, total, max(0.0, total - outstanding))
    }

    data class DebtSummary(
        val owedToMe: Double = 0.0,
        val iOwe: Double = 0.0,
        val owedToMeOriginal: Double = 0.0,
        val iOweOriginal: Double = 0.0,
        val net: Double = 0.0,
        val activeCount: Int = 0,
        val settledCount: Int = 0,
        val overdueCount: Int = 0,
        val dueSoonCount: Int = 0,
        val monthlyInterestCost: Double = 0.0,
        val nextDue: DebtEntity? = null
    )

    fun summarize(debts: List<DebtEntity>, now: Long = System.currentTimeMillis()): DebtSummary {
        val active = debts.filter { !it.settled && remaining(it) > 0.0 }
        val lent = active.filter { isLent(it) }
        val borrowed = active.filterNot { isLent(it) }
        return DebtSummary(
            owedToMe = lent.sumOf { remaining(it) },
            iOwe = borrowed.sumOf { remaining(it) },
            owedToMeOriginal = lent.sumOf { it.amount },
            iOweOriginal = borrowed.sumOf { it.amount },
            net = lent.sumOf { remaining(it) } - borrowed.sumOf { remaining(it) },
            activeCount = active.size,
            settledCount = debts.count { it.settled || remaining(it) <= 0.0 },
            overdueCount = active.count { isOverdue(it, now) },
            dueSoonCount = active.count { isDueSoon(it, now) },
            monthlyInterestCost = monthlyInterestCost(active),
            nextDue = active.filter { it.dueDate != null }
                .minByOrNull { it.dueDate ?: Long.MAX_VALUE }
        )
    }
}
