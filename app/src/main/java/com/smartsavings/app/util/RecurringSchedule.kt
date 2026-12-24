package com.smartsavings.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Calendar-correct recurrence stepping.
 *
 * Monthly cycles stay anchored to the original day of month (31 Jan -> 29 Feb ->
 * 31 Mar in a leap year), and the original time of day is preserved across steps
 * so repeated generation never drifts with DST or execution time.
 */
object RecurringSchedule {

    fun nextAfter(cursorMillis: Long, frequency: String, anchorMillis: Long = cursorMillis): Long {
        val zone = ZoneId.systemDefault()
        val cursor = Instant.ofEpochMilli(cursorMillis).atZone(zone)
        val anchor = Instant.ofEpochMilli(anchorMillis).atZone(zone)
        val anchorTime: LocalTime = anchor.toLocalTime()
        val date: LocalDate = cursor.toLocalDate()
        val nextDate: LocalDate = when (frequency.trim().lowercase()) {
            "daily", "journalier", "quotidien" -> date.plusDays(1)
            "weekly", "hebdomadaire" -> date.plusWeeks(1)
            "every 15 days", "biweekly", "quinzaine" -> date.plusDays(15)
            "yearly", "annuel", "annually" -> date.plusYears(1).withDayOfMonth(
                anchor.dayOfMonth.coerceAtMost(java.time.YearMonth.from(date.plusYears(1)).lengthOfMonth())
            )
            else -> {
                // Monthly (and any legacy/unknown value defaults to monthly, as before).
                val month = YearMonth.from(date).plusMonths(1)
                month.atDay(anchor.dayOfMonth.coerceAtMost(month.lengthOfMonth()))
            }
        }
        return ZonedDateTime.of(nextDate, anchorTime, zone).toInstant().toEpochMilli()
    }

    /** First occurrence on or after [fromMillis] (skips the entire past in O(1)). */
    fun firstOnOrAfter(fromMillis: Long, frequency: String, anchorMillis: Long = fromMillis): Long =
        nextAfter(fromMillis - 1L, frequency, anchorMillis)

    /**
     * Occurrences in `(lastGeneratedMillis, untilMillis]`, or starting at
     * `startMillis` when no occurrence has been generated yet.
     */
    fun occurrences(
        startMillis: Long,
        lastGeneratedMillis: Long?,
        frequency: String,
        untilMillis: Long,
        maxOccurrences: Int = 120
    ): List<Long> {
        if (maxOccurrences <= 0 || untilMillis < startMillis) return emptyList()
        val first = when {
            lastGeneratedMillis == null -> startMillis
            lastGeneratedMillis >= untilMillis -> return emptyList()
            else -> nextAfter(lastGeneratedMillis, frequency, startMillis)
        }
        val results = mutableListOf<Long>()
        var cursor = first
        while (cursor <= untilMillis && results.size < maxOccurrences) {
            results += cursor
            cursor = nextAfter(cursor, frequency, startMillis)
        }
        return results
    }
}
