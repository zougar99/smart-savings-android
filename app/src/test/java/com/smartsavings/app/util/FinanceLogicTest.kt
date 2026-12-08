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
}
