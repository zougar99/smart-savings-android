package com.smartsavings.app.util

import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.data.IncomeSourceEntity
import com.smartsavings.app.data.RecurringExpenseEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Aggregates expected income, recorded expenses, upcoming recurring bills and
 * debt due dates into a single monthly cash-flow calendar.
 * All amounts are estimates except recorded expenses and explicit due dates.
 */
object CashflowCalendar {

    enum class Kind { INCOME, RECURRING, EXPENSE, DEBT_DUE }

    data class Event(
        val date: Long,
        val title: String,
        val amount: Double,
        val kind: Kind,
        val estimated: Boolean = true
    ) {
        /** Positive for money in, negative for money out. */
        val signedAmount: Double get() = if (kind == Kind.INCOME || (kind == Kind.DEBT_DUE && amount > 0)) amount else -amount
    }

    fun monthEvents(
        month: YearMonth,
        income: List<IncomeSourceEntity>,
        expenses: List<ExpenseEntity>,
        recurring: List<RecurringExpenseEntity>,
        debts: List<DebtEntity>,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<Event> {
        val start = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = month.atEndOfMonth().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val out = mutableListOf<Event>()

        // Expected income: monthly equivalent on the source's anchor day.
        income.forEach { source ->
            val monthly = SalaryCalculator.monthlyAmount(source)
            if (monthly <= 0.0) return@forEach
            val anchorDay = Instant.ofEpochMilli(source.startDate).atZone(zone).toLocalDate().dayOfMonth
            val day = anchorDay.coerceAtMost(month.lengthOfMonth())
            out += Event(
                date = month.atDay(day).atStartOfDay(zone).toInstant().toEpochMilli(),
                title = source.name.ifBlank { "Revenu" },
                amount = Money.round(monthly),
                kind = Kind.INCOME,
                estimated = true
            )
        }

        val recordedRecurring = expenses.filter { it.source == "recurring" }
            .map { Triple(it.date, it.note, Money.round(it.amount)) }.toSet()
        recurring.forEach { item ->
            val occurrences = RecurringSchedule.occurrences(
                startMillis = item.startDate,
                lastGeneratedMillis = item.lastGeneratedDate,
                frequency = item.frequency,
                untilMillis = end - 1
            ).filter { it in start until end }
            occurrences.forEach { date ->
                if (Triple(date, item.name, Money.round(item.amount)) in recordedRecurring) return@forEach
                if (date < start) return@forEach
                out += Event(
                    date = date,
                    title = item.name.ifBlank { item.category },
                    amount = Money.round(item.amount),
                    kind = Kind.RECURRING,
                    estimated = true
                )
            }
        }

        expenses.filter { it.date in start until end }.forEach { e ->
            out += Event(
                date = e.date,
                title = e.note.ifBlank { e.category },
                amount = Money.round(e.amount),
                kind = Kind.EXPENSE,
                estimated = false
            )
        }

        debts.filter { !it.settled && DebtMath.remaining(it) > 0.0 }.forEach { debt ->
            val due = debt.dueDate ?: return@forEach
            if (due !in start until end) return@forEach
            out += Event(
                date = due,
                title = debt.person.ifBlank { "Crédit" },
                amount = Money.round(DebtMath.remaining(debt)),
                kind = Kind.DEBT_DUE,
                estimated = false
            )
        }

        return out.sortedWith(compareBy<Event> { Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate() }
            .thenBy { it.kind.ordinal })
    }

    fun dailyTotals(events: List<Event>, zone: ZoneId = ZoneId.systemDefault()): Map<LocalDate, Double> =
        events.groupBy { Instant.ofEpochMilli(it.date).atZone(zone).toLocalDate() }
            .mapValues { (_, rows) -> Money.sum(rows.map { it.signedAmount }) }
}
