package com.smartsavings.app.util

import com.smartsavings.app.R
import com.smartsavings.app.data.AppSettingsEntity

object Gamification {
    data class Badge(val id: String, val title: String, val description: String, val icon: String)

    /** Computed so badge copy follows the active app locale, including after language changes. */
    val badges: List<Badge>
        get() = listOf(
            Badge("first", AppStrings.get(R.string.badge_first_title), AppStrings.get(R.string.badge_first_desc), "🌱"),
            Badge("week", AppStrings.get(R.string.badge_week_title), AppStrings.get(R.string.badge_week_desc), "🔥"),
            Badge("month", AppStrings.get(R.string.badge_month_title), AppStrings.get(R.string.badge_month_desc), "🏆"),
            Badge("saver", AppStrings.get(R.string.badge_saver_title), AppStrings.get(R.string.badge_saver_desc), "💰"),
            Badge("goal", AppStrings.get(R.string.badge_goal_title), AppStrings.get(R.string.badge_goal_desc), "🎯"),
            Badge("budget", AppStrings.get(R.string.badge_budget_title), AppStrings.get(R.string.badge_budget_desc), "🛡️"),
            Badge("tracker", AppStrings.get(R.string.badge_tracker_title), AppStrings.get(R.string.badge_tracker_desc), "📊"),
            Badge("debtfree", AppStrings.get(R.string.badge_debtfree_title), AppStrings.get(R.string.badge_debtfree_desc), "🕊️")
        )

    fun unlockedIds(settings: AppSettingsEntity): Set<String> =
        settings.unlockedBadges.split(',').filter { it.isNotBlank() }.toSet()

    fun evaluate(
        settings: AppSettingsEntity,
        expenseCount: Int,
        savingsProgress: Float,
        underBudget: Boolean,
        hasOverdueDebt: Boolean = false
    ): Pair<Int, String> {
        val earned = mutableSetOf<String>().apply { addAll(unlockedIds(settings)) }
        if (expenseCount >= 1) earned += "first"
        if (settings.streak >= 7) earned += "week"
        if (settings.streak >= 30) earned += "month"
        if (savingsProgress >= 0.5f) earned += "saver"
        if (savingsProgress >= 1f) earned += "goal"
        if (underBudget && expenseCount > 0) earned += "budget"
        if (expenseCount >= 20) earned += "tracker"
        if (!hasOverdueDebt && expenseCount > 0) earned += "debtfree"
        val points = settings.totalPoints + (earned - unlockedIds(settings)).size * 25
        return points to earned.sorted().joinToString(",")
    }
}
