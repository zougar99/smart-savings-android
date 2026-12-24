package com.smartsavings.app.util

/**
 * Editable 50/30/20 budget planner. Pure JVM logic so it can be unit tested
 * without an Android runtime. Shares always sum to exactly 100.
 */
object BudgetPlanner {
    const val DEFAULT_NEEDS = 50
    const val DEFAULT_WANTS = 30
    const val DEFAULT_SAVINGS = 20

    enum class Bucket { NEEDS, WANTS, SAVINGS }

    data class Shares(val needs: Int = DEFAULT_NEEDS, val wants: Int = DEFAULT_WANTS, val savings: Int = DEFAULT_SAVINGS) {
        init {
            require(needs >= 0 && wants >= 0 && savings >= 0) { "Shares cannot be negative" }
            require(needs + wants + savings == 100) { "Shares must sum to 100" }
        }

        fun of(bucket: Bucket): Int = when (bucket) {
            Bucket.NEEDS -> needs
            Bucket.WANTS -> wants
            Bucket.SAVINGS -> savings
        }
    }

    data class Allocation(val needs: Double, val wants: Double, val savings: Double) {
        val total: Double get() = Money.round(needs + wants + savings)
    }

    /** Returns new shares with [bucket] set to [value], redistributing the remainder proportionally. */
    fun adjust(shares: Shares, bucket: Bucket, value: Int): Shares {
        val v = value.coerceIn(0, 100)
        val rest = 100 - v
        val others = Bucket.entries.filter { it != bucket }
        val current = others.sumOf { shares.of(it) }
        val parts: List<Int> = if (current <= 0) {
            listOf(rest / 2, rest - rest / 2)
        } else {
            val raw = others.map { rest * shares.of(it).toDouble() / current }
            val base = raw.map { kotlin.math.floor(it).toInt() }
            var leftover = rest - base.sum()
            val order = raw.indices.sortedByDescending { raw[it] - base[it] }
            val out = base.toMutableList()
            var i = 0
            while (leftover > 0) {
                out[order[i % order.size]] += 1
                leftover--
                i++
            }
            out
        }
        val needs = if (Bucket.NEEDS == bucket) v else if (Bucket.NEEDS == others[0]) parts[0] else parts[1]
        val wants = if (Bucket.WANTS == bucket) v else if (Bucket.WANTS == others[0]) parts[0] else parts[1]
        val savings = if (Bucket.SAVINGS == bucket) v else if (Bucket.SAVINGS == others[0]) parts[0] else parts[1]
        return Shares(needs, wants, savings)
    }

    fun allocate(monthlyIncome: Double, shares: Shares): Allocation {
        val income = Money.round(monthlyIncome.coerceAtLeast(0.0))
        val n = Money.round(income * shares.needs / 100.0)
        val w = Money.round(income * shares.wants / 100.0)
        val s = Money.round((income * 100 - n * 100 - w * 100) / 100.0)
        return Allocation(n, w, s)
    }

    /**
     * Converts the needs/wants allocation into limits for the app's expense categories.
     * The savings bucket has no expense category: it is money to set aside, not to spend.
     */
    fun suggestedCategoryBudgets(monthlyIncome: Double, shares: Shares): Map<String, Double> {
        val a = allocate(monthlyIncome, shares)
        return mapOf(
            "Rent" to Money.round(a.needs * 0.45),
            "Bills" to Money.round(a.needs * 0.35),
            "Transport" to Money.round(a.needs * 0.20),
            "Food" to Money.round(a.wants * 0.70),
            "Other" to Money.round(a.wants - Money.round(a.wants * 0.70))
        )
    }
}
