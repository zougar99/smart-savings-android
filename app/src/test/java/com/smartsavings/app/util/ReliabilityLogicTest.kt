package com.smartsavings.app.util

import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.data.RecurringExpenseEntity
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class ReliabilityLogicTest {

    @Test
    fun moneyArithmeticIsFixedPrecisionAndBoundsInput() {
        assertEquals(0.30, Money.add(0.1, 0.2), 0.0)
        assertEquals(0.07, Money.subtract(0.10, 0.03), 0.0)
        assertEquals(37.45, Money.round(37.445), 0.0)
        assertEquals(0.0, Money.sanitize(Double.NaN), 0.0)
        assertEquals(0.0, Money.sanitize(Double.POSITIVE_INFINITY), 0.0)
        assertEquals(100.0, Money.sum(listOf(33.33, 33.33, 33.34)), 0.0)
        assertEquals(0.0, Money.divide(10.0, 0.0), 0.0)
    }

    @Test
    fun roundUpDeltaUsesCeilingAndIsExact() {
        assertEquals(2.60, Money.roundUpDelta(37.40), 0.0)
        assertEquals(0.0, Money.roundUpDelta(40.00), 0.0)
        assertEquals(10.0, Money.roundUpDelta(40.01), 0.0)
        assertEquals(0.0, Money.roundUpDelta(-5.0), 0.0)
        assertEquals(2.50, Money.roundUpDelta(37.50, 5.0), 0.0)
    }

    @Test
    fun roundUpLedgerReversesOnDeleteAndRecalculatesOnEdit() {
        val created = RoundUpLedger.calculate(37.40, expenseId = 7, date = 1_000L, enabled = true)
        assertEquals(2.60, created.savingsDelta, 0.0)
        assertNotNull(created.entry)
        assertEquals(7L, created.entry!!.expenseId)

        // Deleting the expense returns exactly the saved delta.
        assertEquals(-2.60, RoundUpLedger.reversal(created.entry), 0.0)

        // Editing 37.40 -> 59.90: old 2.60 reversed, new 0.10 added => -2.50.
        val replaced = RoundUpLedger.replace(created.entry, 59.90, 7, 1_000L, enabled = true)
        assertEquals(-2.50, replaced.savingsDelta, 0.0)
        assertEquals(0.10, replaced.entry!!.amount, 0.0)

        // Editing 59.90 -> 40.00 with round-up disabled reverses the 0.10 only.
        val disabled = RoundUpLedger.replace(replaced.entry, 40.00, 7, 1_000L, enabled = false)
        assertEquals(-0.10, disabled.savingsDelta, 0.0)
        assertNull(disabled.entry)
    }

    @Test
    fun monthlyRecurrenceHandlesLeapYearsAndMonthEndsWithoutTimeDrift() {
        val zone = ZoneId.systemDefault()
        val start = LocalDate.of(2024, 1, 31).atTime(9, 30).atZone(zone).toInstant().toEpochMilli()
        val feb = RecurringSchedule.nextAfter(start, "Monthly", start)
        val mar = RecurringSchedule.nextAfter(feb, "Monthly", start)
        val apr = RecurringSchedule.nextAfter(mar, "Monthly", start)
        assertEquals(LocalDate.of(2024, 2, 29), Instant.ofEpochMilli(feb).atZone(zone).toLocalDate())
        assertEquals(LocalDate.of(2024, 3, 31), Instant.ofEpochMilli(mar).atZone(zone).toLocalDate())
        assertEquals(LocalDate.of(2024, 4, 30), Instant.ofEpochMilli(apr).atZone(zone).toLocalDate())
        assertEquals(9, Instant.ofEpochMilli(apr).atZone(zone).hour)
        assertEquals(30, Instant.ofEpochMilli(apr).atZone(zone).minute)
    }

    @Test
    fun firstOnOrAfterSkipsPastAndOccurrencesAreIdempotent() {
        val zone = ZoneId.systemDefault()
        val start = LocalDate.of(2020, 1, 15).atStartOfDay(zone).toInstant().toEpochMilli()
        val now = LocalDate.of(2026, 3, 10).atStartOfDay(zone).toInstant().toEpochMilli()
        val first = RecurringSchedule.firstOnOrAfter(now, "Monthly", start)
        assertEquals(LocalDate.of(2026, 3, 15), Instant.ofEpochMilli(first).atZone(zone).toLocalDate())

        val until = LocalDate.of(2026, 5, 20).atStartOfDay(zone).toInstant().toEpochMilli()
        val occurrences = RecurringSchedule.occurrences(start, lastGeneratedMillis = first, "Monthly", until)
        assertEquals(2, occurrences.size)
        assertEquals(LocalDate.of(2026, 4, 15), Instant.ofEpochMilli(occurrences[0]).atZone(zone).toLocalDate())
        assertEquals(LocalDate.of(2026, 5, 15), Instant.ofEpochMilli(occurrences[1]).atZone(zone).toLocalDate())
    }

    @Test
    fun forecastUsesCalendarOccurrencesEvenWhenLastGeneratedIsOld() {
        val zone = ZoneId.systemDefault()
        val now = LocalDate.of(2026, 6, 1).atStartOfDay(zone).toInstant().toEpochMilli()
        val oldStart = LocalDate.of(2024, 1, 31).atStartOfDay(zone).toInstant().toEpochMilli()
        val item = RecurringExpenseEntity(
            name = "Rent", amount = 3000.0, category = "Rent",
            startDate = oldStart, frequency = "Monthly", lastGeneratedDate = now
        )
        val flows = CashflowForecast.dailyFlows(now, emptyList(), listOf(item))
        assertEquals(1, flows.size)
        assertEquals(3000.0, flows.first().expense, 0.0)
        assertEquals(LocalDate.of(2026, 6, 30), Instant.ofEpochMilli(flows.first().dayStart).atZone(zone).toLocalDate())
    }

    @Test
    fun backupValidatorAcceptsValidEnvelopeAndRejectsCorruptData() {
        val good = JSONObject().apply {
            put("schemaVersion", 3)
            put("revision", 4L)
            put("updatedAt", 1_700_000_000_000L)
            put("deviceId", "dev-1")
            put("settings", JSONObject().apply {
                put("savingsGoal", 5000.0); put("savingsCurrent", 120.0)
                put("currency", "MAD"); put("appearance", "system")
                put("reminderHour", 20); put("reminderMinute", 0)
                put("streak", 3); put("totalPoints", 75); put("lastExpenseDate", 0L)
            })
            put("expenses", JSONArray().apply {
                put(JSONObject().apply {
                    put("amount", 37.40); put("category", "Food"); put("date", 1_700_000_000_000L)
                    put("note", "Marjane"); put("source", "manual")
                })
            })
            put("savingsGoals", JSONArray())
            put("roundUps", JSONArray())
        }
        assertTrue(BackupValidator.validate(good).isEmpty())

        val badAmount = JSONObject().apply {
            put("schemaVersion", 3); put("revision", 1L); put("updatedAt", 1L)
            put("expenses", JSONArray().apply {
                put(JSONObject().apply { put("amount", "not-a-number"); put("category", "Food"); put("date", 1L) })
            })
        }
        assertTrue(BackupValidator.validate(badAmount).isNotEmpty())

        val missingExpenses = JSONObject().apply { put("schemaVersion", 3); put("revision", 1L); put("updatedAt", 1L) }
        assertTrue(BackupValidator.validate(missingExpenses).isNotEmpty())

        val negativeDate = JSONObject().apply {
            put("schemaVersion", 3); put("revision", 1L); put("updatedAt", 1L)
            put("expenses", JSONArray().apply {
                put(JSONObject().apply { put("amount", 10.0); put("category", "Food"); put("date", -1L) })
            })
        }
        assertTrue(BackupValidator.validate(negativeDate).isNotEmpty())
    }

    @Test
    fun csvImportDetectsColumnsFrenchAmountsAndDuplicates() {
        val csv = """
            Date;Libellé;Catégorie;Montant
            14/03/2026;Marjane;"1 234,56";Food
            15/03/2026;Taxi;-45,50;Transport
            14/03/2026;Marjane;1 234,56;Food
            broken;;;abc
        """.trimIndent()
        val existing = ExpenseEntity(
            amount = 12.0, category = "Food", note = "Already there",
            date = CsvImporter.parseDate("01/03/2026")!!
        )
        val preview = CsvImporter.preview(csv, listOf(existing))
        assertEquals(';', preview.delimiter)
        assertEquals(0, preview.mapping.date)
        assertEquals(3, preview.mapping.amount)
        assertEquals(2, preview.rows.size)
        assertEquals(1, preview.duplicateCount)
        assertEquals(1, preview.skippedCount)
        assertEquals(1234.56, preview.rows[0].amount, 0.0)
        assertEquals(45.50, preview.rows[1].amount, 0.0)
        assertEquals("Taxi", preview.rows[1].note)
    }

    @Test
    fun csvDatesSupportIsoAndDottedFormats() {
        val expected = LocalDate.of(2026, 2, 28).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(expected, CsvImporter.parseDate("2026-02-28"))
        assertEquals(expected, CsvImporter.parseDate("28/02/2026"))
        assertEquals(expected, CsvImporter.parseDate("28.02.2026"))
        assertNull(CsvImporter.parseDate("not a date"))
    }
}
