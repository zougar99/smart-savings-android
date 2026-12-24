package com.smartsavings.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BudgetPlannerTest {
    @Test
    fun defaultSharesAre505020AndSumTo100() {
        val s = BudgetPlanner.Shares()
        assertEquals(50, s.needs)
        assertEquals(30, s.wants)
        assertEquals(20, s.savings)
        assertEquals(100, s.needs + s.wants + s.savings)
    }

    @Test
    fun adjustingOneShareKeepsTotalAt100() {
        var s = BudgetPlanner.Shares()
        for (value in listOf(0, 15, 60, 80, 100, 45)) {
            for (bucket in BudgetPlanner.Bucket.entries) {
                s = BudgetPlanner.adjust(s, bucket, value)
                assertEquals(100, s.needs + s.wants + s.savings)
                assertEquals(value, s.of(bucket))
                assertTrue(s.needs >= 0 && s.wants >= 0 && s.savings >= 0)
            }
        }
    }

    @Test
    fun rebalancingIsProportionalToPreviousShares() {
        val s = BudgetPlanner.adjust(BudgetPlanner.Shares(), BudgetPlanner.Bucket.NEEDS, 60)
        // 40 remaining split 30:20 between wants and savings -> 24 / 16
        assertEquals(60, s.needs)
        assertEquals(24, s.wants)
        assertEquals(16, s.savings)
    }

    @Test
    fun allocationUsesFixedPrecisionMoney() {
        val a = BudgetPlanner.allocate(10_000.0, BudgetPlanner.Shares())
        assertEquals(5_000.0, a.needs, 0.0)
        assertEquals(3_000.0, a.wants, 0.0)
        assertEquals(2_000.0, a.savings, 0.0)
        assertEquals(10_000.0, a.total, 0.0)
    }

    @Test
    fun suggestedCategoryBudgetsSumToNeedsPlusWants() {
        val a = BudgetPlanner.allocate(6_000.0, BudgetPlanner.Shares())
        val limits = BudgetPlanner.suggestedCategoryBudgets(6_000.0, BudgetPlanner.Shares())
        assertEquals(5, limits.size)
        assertEquals(Money.add(a.needs, a.wants), Money.sum(limits.values), 0.0)
        assertEquals(0.0, BudgetPlanner.allocate(-500.0, BudgetPlanner.Shares()).total, 0.0)
    }
}
