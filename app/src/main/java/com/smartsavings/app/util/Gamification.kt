package com.smartsavings.app.util

import com.smartsavings.app.data.AppSettingsEntity

object Gamification {
    data class Badge(val id: String, val title: String, val description: String, val icon: String)

    val badges = listOf(
        Badge("first", "Premier pas", "Enregistrer une première dépense", "🌱"),
        Badge("week", "Régularité", "7 jours d'affilée", "🔥"),
        Badge("month", "Discipline", "30 jours d'affilée", "🏆"),
        Badge("saver", "Épargnant", "Atteindre 50 % de l'objectif", "💰"),
        Badge("goal", "Objectif atteint", "Atteindre 100 % de l'objectif", "🎯"),
        Badge("budget", "Maître budget", "Rester sous budget ce mois-ci", "🛡️"),
        Badge("tracker", "Tracker", "Enregistrer 20 dépenses", "📊"),
        Badge("debtfree", "Serein", "Aucune dette en retard", "🕊️")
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
