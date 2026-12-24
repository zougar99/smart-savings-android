package com.smartsavings.app.util

import com.smartsavings.app.R
import org.junit.Assert.assertEquals
import org.junit.Test

class AppStringsTest {
    @Test
    fun fallbackSubstitutesIndexedArguments() {
        assertEquals(
            "Needs 500.00 · Wants 300.00 · Savings 200.00",
            AppStrings.get(R.string.planner_preview, "500.00", "300.00", "200.00")
        )
    }

    @Test
    fun fallbackUnescapesPercentAndIgnoresMissingArgs() {
        assertEquals("Needs 50%", AppStrings.get(R.string.planner_needs_pct, 50))
        assertEquals("Savings: {0}% ({1})", AppStrings.get(R.string.widget_savings))
    }

    @Test
    fun customProviderReceivesRawTemplate() {
        AppStrings.initialize { id -> if (id == R.string.planner_needs_pct) "Besoins {0}%%" else "" }
        try {
            assertEquals("Besoins 60%", AppStrings.get(R.string.planner_needs_pct, 60))
        } finally {
            // Reset to English fallback for other tests running in the same JVM.
            AppStrings.reset()
        }
    }
}
