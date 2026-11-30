package com.smartsavings.app.util

import com.smartsavings.app.data.IncomeSourceEntity
import kotlin.math.max

/**
 * On-device monthly income calculation. Mirrors the iOS app's rules:
 * - hourly/daily sources are paid only for worked days in a rotation cycle;
 * - hours beyond `standardHours` are overtime paid at `overtimeMultiplier`;
 * - weekly / biweekly / monthly sources use fixed monthly equivalents.
 */
object SalaryCalculator {

    fun monthlyAmount(source: IncomeSourceEntity): Double {
        val rotationFactor = if (source.workDaysPerCycle > 0 && source.restDaysPerCycle >= 0) {
            source.workDaysPerCycle.toDouble() /
                (source.workDaysPerCycle + source.restDaysPerCycle).toDouble().coerceAtLeast(1.0)
        } else 1.0

        return when (source.frequency.lowercase()) {
            "per hour", "hourly", "par heure" -> {
                val regular = max(0.0, kotlin.math.min(source.hoursPerDay, source.standardHours))
                val overtime = max(0.0, source.hoursPerDay - source.standardHours)
                val daily = source.amount * regular + source.amount * overtime * source.overtimeMultiplier
                daily * 30.0 * rotationFactor
            }
            "daily", "per day", "journalier" -> source.amount * 30.0 * rotationFactor
            "weekly", "hebdomadaire" -> source.amount * 52.0 / 12.0
            "every 15 days", "biweekly", "quinzaine" -> source.amount * 2.0
            "monthly", "mensuel" -> source.amount
            else -> source.amount
        }
    }

    fun totalMonthly(sources: List<IncomeSourceEntity>): Double = sources.sumOf { monthlyAmount(it) }
}
