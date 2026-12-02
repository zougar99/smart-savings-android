package com.smartsavings.app.util

import com.smartsavings.app.data.DashboardSummary
import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.util.HealthScore
import com.smartsavings.app.util.FinanceTools

data class Insight(val title: String, val message: String, val icon: String, val tone: String = "info")

/** Rule-based, fully on-device predictions and alerts. */
object InsightEngine {
    fun generate(
        summary: DashboardSummary,
        debtSummary: DebtMath.DebtSummary? = null,
        debts: List<DebtEntity> = emptyList(),
        expenses: List<ExpenseEntity> = emptyList()
    ): List<Insight> {
        val out = mutableListOf<Insight>()
        val income = summary.monthIncome
        val spent = summary.monthExpenses
        val projection = summary.projectedMonthEnd

        summary.healthScore.let { score ->
            out += Insight(
                "Score de santé",
                "Score global : ${score}/100 — ${HealthScore.label(score)}.",
                "💯",
                HealthScore.tone(score)
            )
        }

        if (income <= 0.0) {
            out += Insight(
                "Ajoutez vos revenus",
                "Renseignez une source de revenu pour voir votre solde et vos alertes.",
                "💼"
            )
        } else if (spent > income) {
            out += Insight(
                "Dépenses > revenus",
                "Vous avez déjà dépassé vos revenus ce mois-ci de ${MoneyFormatter.format(spent - income)}.",
                "⚠️", "danger"
            )
        } else if (income - spent < income * 0.15) {
            out += Insight(
                "Marge faible",
                "Il vous reste ${MoneyFormatter.format(income - spent)} jusqu'à la fin du mois.",
                "👀", "warn"
            )
        } else {
            out += Insight(
                "Bon rythme",
                "Vous avez gardé ${MoneyFormatter.format(income - spent)} ce mois-ci. Continuez !",
                "✅", "good"
            )
        }

        if (projection > income && income > 0) {
            out += Insight(
                "Projection fin de mois",
                "Au rythme actuel, vous finirez autour de ${MoneyFormatter.format(projection)} de dépenses.",
                "📈", "warn"
            )
        }

        if (expenses.isNotEmpty()) {
            val start = DateUtils.startOfMonth()
            val end = DateUtils.startOfNextMonth()
            val monthly = expenses.filter { it.date in start until end }
            val outliers = monthly.filter { AnomalyDetector.isAnomaly(it.amount, monthly.map { m -> m.amount }) }
            val worst = outliers.maxByOrNull { it.amount }
            if (worst != null) {
                out += Insight(
                    "Dépense inhabituelle",
                    "Anomalie détectée : ${MoneyFormatter.format(worst.amount)} (${worst.category})",
                    "🚨",
                    "warn"
                )
            }
        }

        if (summary.monthIncome > 0.0) {
            val wantsBudget = summary.monthIncome * 0.3
            out += Insight(
                "Budget adaptatif",
                "Règle 50/30/20 : ${MoneyFormatter.format(wantsBudget)} prévus pour vos envies ce mois-ci.",
                "🎯",
                "info"
            )
        }

        val top = summary.categorySpending.maxByOrNull { it.value }
        if (top != null) {
            out += Insight(
                "Catégorie la plus coûteuse",
                "${top.key} représente ${MoneyFormatter.format(top.value)} ce mois-ci.",
                "🔍"
            )
        }

        summary.budgets.forEach { b ->
            val spentInCategory = summary.categorySpending[b.category] ?: 0.0
            if (b.monthlyLimit > 0 && spentInCategory > b.monthlyLimit * 0.8) {
                out += Insight(
                    "Budget ${b.category}",
                    "${"%.0f".format(spentInCategory / b.monthlyLimit * 100)} % utilisé (${MoneyFormatter.format(spentInCategory)} / ${MoneyFormatter.format(b.monthlyLimit)}).",
                    "🎯", if (spentInCategory > b.monthlyLimit) "danger" else "warn"
                )
            }
        }

        if (summary.savingsGoal > 0) {
            val remaining = summary.savingsGoal - summary.savingsCurrent
            val needed = remaining / 30.0
            out += Insight(
                "Objectif épargne",
                if (remaining <= 0) "Objectif atteint, bravo ! 🎉"
                else "Encore ${MoneyFormatter.format(remaining)}. ~${MoneyFormatter.format(needed)}/jour sur 30 jours.",
                "🏦", if (remaining <= 0) "good" else "info"
            )
        }

        if (summary.savingsGoal > 0) {
            val safeNow = FinanceTools.safeToSpend(summary.monthIncome, summary.monthExpenses)
            val rescue = FinanceTools.rescuePlan(summary.savingsGoal, summary.savingsCurrent, summary.monthIncome, summary.monthExpenses, safeNow.daysLeft)
            if (!rescue.onTrack) {
                out += Insight(
                    "Plan de sauvetage fin de mois",
                    "Objectif de ${MoneyFormatter.format(rescue.goal)} pas atteint : il faut économiser ~${MoneyFormatter.format(rescue.requiredDailySave)}/jour (déficit ~${MoneyFormatter.format(rescue.deficit)}). Réduire dépenses ou augmenter l'épargne.",
                    "🛟", "warn"
                )
            }
        }

        if (summary.streak >= 3) {
            out += Insight("Série en cours", "${summary.streak} jours d'affilée avec une dépense notée.", "🔥", "good")
        }

        debtSummary?.let { debtsSummary ->
            if (debtsSummary.overdueCount > 0) {
                out += Insight(
                    "Échéance en retard",
                    "${debtsSummary.overdueCount} crédit(s) dépassé(s). Ouvrez Crédits pour relancer un paiement.",
                    "⏰", "danger"
                )
            } else if (debtsSummary.dueSoonCount > 0) {
                out += Insight(
                    "Échéance proche",
                    "${debtsSummary.dueSoonCount} crédit(s) arrivent à échéance cette semaine.",
                    "📅", "warn"
                )
            }

            if (debtsSummary.iOwe > 0.0) {
                val interestLine = if (debtsSummary.monthlyInterestCost > 0.0) {
                    " Coût estimé des intérêts : ${MoneyFormatter.format(debtsSummary.monthlyInterestCost)}/mois."
                } else ""
                out += Insight(
                    "Dettes à rembourser",
                    "Vous devez ${MoneyFormatter.format(debtsSummary.iOwe)}.$interestLine",
                    "💳", if (debtsSummary.monthlyInterestCost > 0.0) "warn" else "info"
                )
            }

            if (debtsSummary.owedToMe > 0.0) {
                out += Insight(
                    "Argent à récupérer",
                    "On vous doit ${MoneyFormatter.format(debtsSummary.owedToMe)} au total.",
                    "🤝", "good"
                )
            }

            when {
                debtsSummary.net < 0.0 -> out += Insight(
                    "Position nette négative",
                    "Vos dettes dépassent ce qu'on vous doit de ${MoneyFormatter.format(-debtsSummary.net)}.",
                    "📉", "warn"
                )
                debtsSummary.net > 0.0 -> out += Insight(
                    "Position nette positive",
                    "Après compensation, votre solde crédits est de ${MoneyFormatter.format(debtsSummary.net)}.",
                    "📈", "good"
                )
            }

            // Avalanche suggestion: the highest-rate debt clears first.
            val target = DebtMath.avalancheOrder(debts).firstOrNull { it.interestRate > 0.0 }
            if (target != null) {
                out += Insight(
                    "Stratégie avalanche",
                    "Remboursez d'abord ${target.person} (${"%.1f".format(target.interestRate)} %). " +
                        "Reste ${MoneyFormatter.format(DebtMath.remaining(target))}.",
                    "🏔️", "info"
                )
            }
        }

        // AI Budget Advisor / smart tips
        if (summary.monthIncome > 0 && summary.monthExpenses > 0) {
            val safe = FinanceTools.safeToSpend(summary.monthIncome, summary.monthExpenses)
            out += Insight("Safe-to-spend", "Vous pouvez dépenser environ ${MoneyFormatter.format(safe.daily)}/jour pour le reste du mois.", "🧭", "info")
            val ef = FinanceTools.emergencyFund(summary.savingsCurrent, summary.monthExpenses)
            if (ef.monthsCovered < 1.0) {
                out += Insight("Fonds d'urgence", "Couvrez au moins 1 mois de dépenses. Manque ${MoneyFormatter.format(ef.gap)} pour 6 mois.", "🛟", "warn")
            }
            val top = summary.categorySpending.maxByOrNull { it.value }
            if (top != null && summary.monthExpenses > 0 && top.value / summary.monthExpenses > 0.4) {
                out += Insight("Conseil budget", "Réduisez ${top.key} de 10% pour économiser ~${MoneyFormatter.format(top.value * 0.1)} ce mois-ci.", "💡", "warn")
            }
        }
        val subs = FinanceTools.detectSubscriptions(expenses)
        if (subs.isNotEmpty()) {
            val s = subs.first()
            out += Insight("Abonnement détecté", "${s.name} revient ~${MoneyFormatter.format(s.amount)} (${s.count}x). Vérifiez s'il est utile.", "🔁", "info")
        }
        return out
    }
}
