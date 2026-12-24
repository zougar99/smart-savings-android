package com.smartsavings.app.util

import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.data.IncomeSourceEntity
import com.smartsavings.app.data.RecurringExpenseEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.YearMonth
import java.time.ZoneId

class PlanningLogicTest {

    @Test
    fun calendarCombinesIncomeRecordedExpensesRecurringAndDebtDueDates() {
        val zone = ZoneId.systemDefault()
        val month = YearMonth.of(2026, 6)
        val day = { d: Int -> month.atDay(d).atStartOfDay(zone).toInstant().toEpochMilli() }
        val income = listOf(IncomeSourceEntity(name = "Salary", amount = 10_000.0, frequency = "Monthly", startDate = day(5)))
        val expenses = listOf(ExpenseEntity(amount = 120.0, category = "Food", date = day(5), note = "Marjane"))
        val recurring = listOf(
            RecurringExpenseEntity(name = "Rent", amount = 3000.0, category = "Rent", startDate = day(1), frequency = "Monthly"),
            RecurringExpenseEntity(name = "Internet", amount = 300.0, category = "Bills", startDate = day(10), frequency = "Monthly")
        )
        val debts = listOf(DebtEntity(person = "Karim", amount = 500.0, type = DebtMath.TYPE_I_OWE, dueDate = day(20)))

        val events = CashflowCalendar.monthEvents(month, income, expenses, recurring, debts)
        assertTrue(events.any { it.kind == CashflowCalendar.Kind.INCOME && it.amount == 10_000.0 })
        assertTrue(events.any { it.kind == CashflowCalendar.Kind.EXPENSE && it.amount == 120.0 && !it.estimated })
        assertTrue(events.any { it.kind == CashflowCalendar.Kind.RECURRING && it.title == "Rent" })
        assertTrue(events.any { it.kind == CashflowCalendar.Kind.RECURRING && it.title == "Internet" })
        assertTrue(events.any { it.kind == CashflowCalendar.Kind.DEBT_DUE && it.signedAmount == -500.0 })

        val totals = CashflowCalendar.dailyTotals(events)
        assertEquals(9_880.0, totals[month.atDay(5)] ?: 0.0, 0.0)
    }

    @Test
    fun calendarDoesNotDuplicateAlreadyGeneratedRecurringExpenses() {
        val zone = ZoneId.systemDefault()
        val month = YearMonth.of(2026, 6)
        val start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val recurring = listOf(RecurringExpenseEntity(name = "Rent", amount = 3000.0, category = "Rent", startDate = start, frequency = "Monthly"))
        val generated = ExpenseEntity(amount = 3000.0, category = "Rent", date = start, note = "Rent", source = "recurring")
        val events = CashflowCalendar.monthEvents(month, emptyList(), listOf(generated), recurring, emptyList())
        assertEquals(1, events.count { it.title == "Rent" })
        assertEquals(CashflowCalendar.Kind.EXPENSE, events.first { it.title == "Rent" }.kind)
    }

    @Test
    fun reconciliationExplainsDifferenceAndSuggestsAdjustment() {
        val result = Reconciliation.reconcile(
            enteredBalance = 2_000.0,
            savingsCurrent = 1_000.0,
            monthIncome = 5_000.0,
            monthExpenses = 3_500.0,
            goalAllocated = 400.0
        )
        assertEquals(2_100.0, result.estimatedBalance, 0.0)
        assertEquals(-100.0, result.difference, 0.0)
        assertEquals(-100.0, result.suggestedSavingsAdjustment, 0.0)
        assertEquals(4, result.formulaBreakdown.size)
        assertTrue(result.formulaBreakdown.all { it.first.isNotBlank() })
    }
}
