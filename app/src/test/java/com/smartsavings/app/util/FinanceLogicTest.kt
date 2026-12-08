package com.smartsavings.app.util

import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.IncomeSourceEntity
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
        assertEquals(0.75f, DebtMath.progress(debt), 0.001f)
        assertNull(DebtMath.installmentPlan(debt.copy(interestRate = 24.0), 10.0))
        assertTrue(DebtMath.installmentPlan(debt, 250.0)!!.months > 0)
    }

    @Test
    fun anomalyDetectionRequiresHistoryAndFlagsLargeOutlier() {
        assertFalse(AnomalyDetector.isAnomaly(10_000.0, listOf(100.0)))
        assertTrue(AnomalyDetector.isAnomaly(10_000.0, listOf(95.0, 100.0, 105.0)))
        assertFalse(AnomalyDetector.isAnomaly(102.0, listOf(95.0, 100.0, 105.0)))
    }
}
