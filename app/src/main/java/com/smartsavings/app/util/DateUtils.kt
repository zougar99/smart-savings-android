package com.smartsavings.app.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

object DateUtils {
    fun startOfMonth(now: Long = System.currentTimeMillis()): Long =
        LocalDate.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
            .withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun startOfNextMonth(now: Long = System.currentTimeMillis()): Long =
        LocalDate.ofInstant(Instant.ofEpochMilli(now), ZoneId.systemDefault())
            .withDayOfMonth(1).plusMonths(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun daysBetween(a: Long, b: Long): Long =
        ChronoUnit.DAYS.between(
            Instant.ofEpochMilli(a).atZone(ZoneId.systemDefault()).toLocalDate(),
            Instant.ofEpochMilli(b).atZone(ZoneId.systemDefault()).toLocalDate()
        )

    fun dayStart(timestamp: Long): Long =
        Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

    fun prettyDate(timestamp: Long): String {
        val date = Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        return "${date.dayOfMonth.toString().padStart(2, '0')}/${date.monthValue.toString().padStart(2, '0')}/${date.year}"
    }

    fun formatDate(timestamp: Long): String = prettyDate(timestamp)

    fun isoDate(timestamp: Long): String =
        Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate().toString()
}
