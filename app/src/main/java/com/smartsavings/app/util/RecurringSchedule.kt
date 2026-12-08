package com.smartsavings.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/** Calendar-correct recurrence stepping. Monthly cycles stay anchored to their original day. */
object RecurringSchedule {
    fun nextAfter(cursorMillis: Long, frequency: String, anchorMillis: Long = cursorMillis): Long {
        val zone = ZoneId.systemDefault()
        val cursor = Instant.ofEpochMilli(cursorMillis).atZone(zone)
        val anchor = Instant.ofEpochMilli(anchorMillis).atZone(zone)
        val normalized = frequency.trim().lowercase()
        val next = when (normalized) {
            "daily", "journalier" -> cursor.plusDays(1)
            "weekly", "hebdomadaire" -> cursor.plusWeeks(1)
            "every 15 days", "biweekly", "quinzaine" -> cursor.plusDays(15)
            "monthly", "mensuel", "month", "monthlyly" -> {
                val month = YearMonth.from(cursor).plusMonths(1)
                val day = anchor.dayOfMonth.coerceAtMost(month.lengthOfMonth())
                ZonedDateTime.of(month.atDay(day), cursor.toLocalTime(), zone)
            }
            else -> {
                // Existing UI stores Monthly/Monthly in English; unknown values retain that safe default.
                val month = YearMonth.from(cursor).plusMonths(1)
                val day = anchor.dayOfMonth.coerceAtMost(month.lengthOfMonth())
                ZonedDateTime.of(month.atDay(day), cursor.toLocalTime(), zone)
            }
        }
        return next.toInstant().toEpochMilli()
    }

    fun occurrences(
        startMillis: Long,
        lastGeneratedMillis: Long?,
        frequency: String,
        untilMillis: Long,
        maxOccurrences: Int = 120
    ): List<Long> {
        if (maxOccurrences <= 0 || untilMillis < startMillis) return emptyList()
        val anchor = Instant.ofEpochMilli(startMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val results = mutableListOf<Long>()
        var cursor = lastGeneratedMillis ?: startMillis
        if (lastGeneratedMillis == null && cursor in startMillis..untilMillis) results += cursor
        var guard = 0
        while (guard++ < maxOccurrences) {
            val next = nextAfter(cursor, frequency, startMillis)
            if (next > untilMillis) break
            cursor = next
            if (next > (lastGeneratedMillis ?: startMillis)) results += next
        }
        return results
    }
}
