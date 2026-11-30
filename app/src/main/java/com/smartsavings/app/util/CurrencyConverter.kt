package com.smartsavings.app.util

/** Simple static reference rates (base MAD). For display/planning only. */
object CurrencyConverter {
    private val toMad = mapOf(
        "MAD" to 1.0,
        "EUR" to 10.8,
        "USD" to 10.0,
        "GBP" to 12.7,
        "CHF" to 11.2,
        "CAD" to 7.3,
        "AED" to 2.72
    )

    fun convert(amount: Double, from: String, to: String): Double {
        val fromRate = toMad[from.uppercase()] ?: 1.0
        val toRate = toMad[to.uppercase()] ?: 1.0
        val inMad = amount * fromRate
        return if (toRate == 0.0) 0.0 else inMad / toRate
    }

    fun supported(): List<String> = toMad.keys.sorted()
}
