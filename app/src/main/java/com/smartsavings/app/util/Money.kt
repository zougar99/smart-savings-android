package com.smartsavings.app.util

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Fixed-precision money arithmetic (2 decimal places, HALF_UP).
 *
 * Amounts are still stored as `Double` in Room for backwards compatibility with
 * existing backups, but every calculation in the app rounds through this object
 * so results are deterministic (e.g. 0.1 + 0.2 == 0.30, never 0.30000000000000004).
 * A future schema migration can move these values to Long minor units (centimes)
 * without changing the rounding rules defined here.
 */
object Money {
    const val SCALE = 2
    const val ROUND_UP_STEP = 10.0

    fun round(amount: Double): Double =
        BigDecimal.valueOf(sanitize(amount))
            .setScale(SCALE, RoundingMode.HALF_UP)
            .toDouble()

    /** Rejects NaN/Infinity (which org.json can produce) and rounds to cents. */
    fun sanitize(amount: Double): Double =
        if (amount.isFinite()) round(amount) else 0.0

    fun sum(values: Iterable<Double>): Double =
        round(values.fold(0.0) { acc, value -> acc + sanitize(value) })

    fun add(a: Double, b: Double): Double = round(sanitize(a) + sanitize(b))
    fun subtract(a: Double, b: Double): Double = round(sanitize(a) - sanitize(b))
    fun multiply(a: Double, factor: Double): Double = round(sanitize(a) * factor)
    fun divide(a: Double, divisor: Double): Double =
        if (divisor == 0.0 || !divisor.isFinite()) 0.0 else round(sanitize(a) / divisor)

    /** Smallest multiple of [step] that is >= [amount]. */
    fun ceilTo(step: Double, amount: Double): Double {
        val safeStep = sanitize(step)
        if (safeStep <= 0.0) return sanitize(amount)
        val units = BigDecimal.valueOf(sanitize(amount))
            .divide(BigDecimal.valueOf(safeStep), 0, RoundingMode.CEILING)
        return round(units.multiply(BigDecimal.valueOf(safeStep)).toDouble())
    }

    /** Amount to set aside so a purchase rounds up to the next [step]. */
    fun roundUpDelta(amount: Double, step: Double = ROUND_UP_STEP): Double {
        if (amount <= 0.0) return 0.0
        return subtract(ceilTo(step, amount), amount)
    }
}
