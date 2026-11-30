package com.smartsavings.app.util

import java.text.NumberFormat
import java.util.Locale

object MoneyFormatter {
    fun format(amount: Double, currency: String = "MAD"): String {
        val nf = NumberFormat.getNumberInstance(Locale.FRANCE)
        nf.maximumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        nf.minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        return "${nf.format(amount)} $currency"
    }

    fun compact(amount: Double, currency: String = "MAD"): String {
        return when {
            kotlin.math.abs(amount) >= 1_000_000 -> "${"%.1f".format(amount / 1_000_000)}M $currency"
            kotlin.math.abs(amount) >= 10_000 -> "${"%.1f".format(amount / 1_000)}K $currency"
            else -> format(amount, currency)
        }
    }
}
