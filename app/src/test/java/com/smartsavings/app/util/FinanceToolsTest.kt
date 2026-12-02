package com.smartsavings.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceToolsTest {

    @Test
    fun rescuePlanOnTrackWhenGoalAlreadyReached() {
        val plan = FinanceTools.rescuePlan(goal = 1000.0, saved = 1000.0, monthIncome = 5000.0, monthExpenses = 2000.0, daysLeft = 10)
        assertTrue(plan.onTrack)
        assertEquals(0.0, plan.requiredDailySave, 0.0001)
        assertEquals(0.0, plan.deficit, 0.0001)
    }

    @Test
    fun rescuePlanOnTrackWhenCapacityCoversRequiredSave() {
        val plan = FinanceTools.rescuePlan(goal = 1000.0, saved = 0.0, monthIncome = 5000.0, monthExpenses = 2000.0, daysLeft = 10)
        assertTrue(plan.onTrack)
        assertEquals(100.0, plan.requiredDailySave, 0.0001)
        assertEquals(300.0, plan.capacityDaily, 0.0001)
        assertEquals(0.0, plan.deficit, 0.0001)
    }

    @Test
    fun rescuePlanOffTrackWhenDeficitExists() {
        val plan = FinanceTools.rescuePlan(goal = 1000.0, saved = 0.0, monthIncome = 1000.0, monthExpenses = 2000.0, daysLeft = 10)
        assertFalse(plan.onTrack)
        assertEquals(100.0, plan.requiredDailySave, 0.0001)
        assertEquals(100.0, plan.deficit, 0.0001)
    }

    @Test
    fun rescuePlanRequiredDailySaveIsRemainingDividedByDaysLeft() {
        val plan = FinanceTools.rescuePlan(goal = 1000.0, saved = 250.0, monthIncome = 5000.0, monthExpenses = 2000.0, daysLeft = 10)
        assertTrue(plan.onTrack)
        assertEquals(75.0, plan.requiredDailySave, 0.0001)
        assertEquals(750.0, plan.goal - plan.saved, 0.0001)
    }

    @Test
    fun cashRunwayCoversAverageDailyBurn() {
        assertEquals(30, FinanceTools.cashRunway(savingsCurrent = 300.0, monthExpenses = 300.0, daysInMonth = 30))
        assertEquals(25, FinanceTools.cashRunway(savingsCurrent = 250.0, monthExpenses = 250.0, daysInMonth = 25))
    }

    @Test
    fun cashRunwayEdgeCases() {
        assertEquals(0, FinanceTools.cashRunway(savingsCurrent = 0.0, monthExpenses = 300.0, daysInMonth = 30))
        assertEquals(Int.MAX_VALUE, FinanceTools.cashRunway(savingsCurrent = 100.0, monthExpenses = 0.0, daysInMonth = 30))
    }

    @Test
    fun safeToSpendSplitsRemainingAcrossDaysLeft() {
        val safe = FinanceTools.safeToSpend(monthIncome = 3000.0, monthExpenses = 1000.0)
        assertTrue(safe.daysLeft >= 1)
        assertEquals((3000.0 - 1000.0).coerceAtLeast(0.0), safe.remainingThisMonth, 0.0001)
        assertEquals(safe.remainingThisMonth / safe.daysLeft, safe.daily, 0.0001)
    }
}
