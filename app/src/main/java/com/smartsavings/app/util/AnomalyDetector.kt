package com.smartsavings.app.util

import kotlin.math.abs

/**
 * Mean Absolute Deviation (MAD) based anomaly detection on spending amounts.
 * An expense is flagged when it deviates from the median by more than
 * [multiplier] * MAD (falls back to mean-based threshold when MAD == 0).
 */
object AnomalyDetector {

    const val DEFAULT_MULTIPLIER = 2.0

    fun mean(values: List<Double>): Double = if (values.isEmpty()) 0.0 else values.sum() / values.size

    fun median(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    fun isAnomaly(amount: Double, history: List<Double>, multiplier: Double = DEFAULT_MULTIPLIER): Boolean {
        if (history.size < 2) return false
        val med = median(history)
        val deviations = history.map { abs(it - med) }.sorted()
        val mad = median(deviations)
        val threshold = if (mad > 0.0) multiplier * mad else multiplier * mean(history).coerceAtLeast(1.0)
        return abs(amount - med) > threshold
    }
}
