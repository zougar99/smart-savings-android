package com.smartsavings.app.util

import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.IncomeSourceEntity
import com.smartsavings.app.data.ExpenseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceLogicTest {
    @Test
    fun salaryMonthlyConversionSupportsCommonCycles() {
        assertEquals(30_000.0, SalaryCalculator.monthlyAmount(IncomeSourceEntity(name = "salary", amount = 30_000.0, frequency = "Monthly")), 0.001)
        assertEquals(4_333.333, SalaryCalculator.monthlyAmount(IncomeSourceEntity(name = "weekly", amount = 1_000.0, frequency = "Weekly")), 0.01)
    }

    @Test
    fun debtRemainingAndInstallmentPlanAreBounded() {
        val debt = DebtEntity(person = "A", amount = 1_000.0, paidAmount = 250.0)
        assertEquals(750.0, DebtMath.remaining(debt), 0.0)
        // progress is the portion already repaid, while remaining is the outstanding balance.
        assertEquals(0.25f, DebtMath.progress(debt), 0.001f)
        assertNull(DebtMath.installmentPlan(debt.copy(interestRate = 24.0), 10.0))
        assertTrue(DebtMath.installmentPlan(debt, 250.0)!!.months > 0)
    }

    @Test
    fun categoryTrendComparesSameElapsedDays() {
        val zone = java.time.ZoneId.systemDefault()
        fun at(day: java.time.LocalDate) = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val now = at(java.time.LocalDate.of(2025, 3, 15))
        val rows = listOf(
            ExpenseEntity(amount = 100.0, category = "Food", date = at(java.time.LocalDate.of(2025, 2, 10))),
            ExpenseEntity(amount = 150.0, category = "Food", date = at(java.time.LocalDate.of(2025, 3, 10)))
        )
        val trend = FinanceTools.categoryTrends(rows, now).single()
        assertEquals(50.0, trend.change, 0.0)
        assertEquals(50.0, trend.changePercent!!, 0.0)
    }

    @Test
    fun monthlyRecurringDatesStayAnchoredAtMonthEnd() {
        val zone = java.time.ZoneId.of("UTC")
        val start = java.time.LocalDate.of(2024, 1, 31).atStartOfDay(zone).toInstant().toEpochMilli()
        val february = RecurringSchedule.nextAfter(start, "Monthly", start)
        val march = RecurringSchedule.nextAfter(february, "Monthly", start)
        assertEquals(java.time.LocalDate.of(2024, 2, 29), java.time.Instant.ofEpochMilli(february).atZone(zone).toLocalDate())
        assertEquals(java.time.LocalDate.of(2024, 3, 31), java.time.Instant.ofEpochMilli(march).atZone(zone).toLocalDate())
    }

    @Test
    fun anomalyDetectionRequiresHistoryAndFlagsLargeOutlier() {
        assertFalse(AnomalyDetector.isAnomaly(10_000.0, listOf(100.0)))
        assertTrue(AnomalyDetector.isAnomaly(10_000.0, listOf(95.0, 100.0, 105.0)))
        assertFalse(AnomalyDetector.isAnomaly(102.0, listOf(95.0, 100.0, 105.0)))
    }

    @Test
    fun salaryHandlesOvertimeAndRotationDays() {
        val hourly = IncomeSourceEntity(
            name = "shift", amount = 100.0, frequency = "Per hour",
            hoursPerDay = 10.0, standardHours = 8.0, overtimeMultiplier = 1.5,
            workDaysPerCycle = 15, restDaysPerCycle = 15
        )
        // 8h * 100 + 2h * 150 = 1100/day; 15/(15+15) = 0.5 rotation; 30 days => 16500
        assertEquals(16_500.0, SalaryCalculator.monthlyAmount(hourly), 0.001)
        assertEquals(0.0, SalaryCalculator.monthlyAmount(IncomeSourceEntity(name = "x", amount = -50.0, frequency = "Monthly")), 0.0)
    }

    @Test
    fun safeToSpendAndGoalPlanStayBounded() {
        val zone = java.time.ZoneId.systemDefault()
        val now = java.time.LocalDate.of(2026, 4, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val safe = FinanceTools.safeToSpend(3000.0, 1000.0, now)
        assertEquals(2000.0, safe.remainingThisMonth, 0.0)
        assertEquals(21, safe.daysLeft)
        assertEquals(2000.0 / 21.0, safe.daily, 0.001)

        val plan = FinanceTools.goalPlan(1000.0, 3000.0, 3000.0, 1000.0)
        assertEquals(2, plan.monthsToGoal)
        assertEquals(1000.0, plan.monthlyNeeded, 0.0)
        assertTrue(plan.onTrack)
        assertEquals(Int.MAX_VALUE, FinanceTools.goalPlan(0.0, 1000.0, 500.0, 600.0).monthsToGoal)
        assertEquals(0, FinanceTools.goalPlan(2000.0, 1000.0, 3000.0, 100.0).monthsToGoal)
    }

    @Test
    fun healthScoreIsBoundedAndRespondsToSavings() {
        val low = HealthScore.compute(
            income = 5000.0, spent = 4900.0, savingsCurrent = 0.0, savingsGoal = 5000.0,
            netPosition = -1000.0, owedToMe = 0.0, iOwe = 1000.0,
            budgets = emptyList(), categorySpending = emptyMap(), streak = 0
        )
        val high = HealthScore.compute(
            income = 10000.0, spent = 3000.0, savingsCurrent = 5000.0, savingsGoal = 5000.0,
            netPosition = 2000.0, owedToMe = 2000.0, iOwe = 0.0,
            budgets = listOf(com.smartsavings.app.data.CategoryBudgetEntity(category = "Food", monthlyLimit = 2000.0)),
            categorySpending = mapOf("Food" to 500.0), streak = 10
        )
        assertTrue(low in 0..100)
        assertTrue(high in 0..100)
        assertTrue(high > low)
        assertEquals("Excellent", HealthScore.label(95))
    }

    @Test
    fun smsParserExtractsMoroccanAmountAndCategory() {
        val result = SmsParser.parse("Votre achat chez MARJANE de 237,50 DH a ete debite.")
        assertEquals(237.50, result.amount ?: 0.0, 0.0)
        assertEquals("Food", result.category)
        assertNull(SmsParser.parse("Votre solde est disponible.").amount)
    }
}
