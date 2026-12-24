package com.smartsavings.app.util

import com.smartsavings.app.R
import com.smartsavings.app.data.DashboardSummary
import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.data.ExpenseEntity

data class Insight(val title: String, val message: String, val icon: String, val tone: String = "info")

/** Rule-based, fully on-device predictions and alerts. All copy is localized via [AppStrings]. */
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
        val projection = summary.projectedMonthSpending

        out += Insight(
            AppStrings.get(R.string.insight_health_title),
            AppStrings.get(R.string.insight_health_msg, summary.healthScore, HealthScore.label(summary.healthScore)),
            "💯",
            HealthScore.tone(summary.healthScore)
        )

        if (income <= 0.0) {
            out += Insight(
                AppStrings.get(R.string.insight_add_income_title),
                AppStrings.get(R.string.insight_add_income_msg),
                "💼"
            )
        } else if (spent > income) {
            out += Insight(
                AppStrings.get(R.string.insight_over_title),
                AppStrings.get(R.string.insight_over_msg, MoneyFormatter.format(spent - income)),
                "⚠️", "danger"
            )
        } else if (income - spent < income * 0.15) {
            out += Insight(
                AppStrings.get(R.string.insight_tight_title),
                AppStrings.get(R.string.insight_tight_msg, MoneyFormatter.format(income - spent)),
                "👀", "warn"
            )
        } else {
            out += Insight(
                AppStrings.get(R.string.insight_good_title),
                AppStrings.get(R.string.insight_good_msg, MoneyFormatter.format(income - spent)),
                "✅", "good"
            )
        }

        if (projection > income && income > 0) {
            out += Insight(
                AppStrings.get(R.string.insight_projection_title),
                AppStrings.get(R.string.insight_projection_msg, MoneyFormatter.format(projection)),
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
                    AppStrings.get(R.string.insight_anomaly_title),
                    AppStrings.get(R.string.insight_anomaly_msg, MoneyFormatter.format(worst.amount), worst.category),
                    "🚨", "warn"
                )
            }
        }

        if (summary.monthIncome > 0.0) {
            val wantsBudget = summary.monthIncome * 0.3
            out += Insight(
                AppStrings.get(R.string.insight_502020_title),
                AppStrings.get(R.string.insight_502020_msg, MoneyFormatter.format(wantsBudget)),
                "🎯", "info"
            )
        }

        val top = summary.categorySpending.maxByOrNull { it.value }
        if (top != null) {
            out += Insight(
                AppStrings.get(R.string.insight_top_title),
                AppStrings.get(R.string.insight_top_msg, top.key, MoneyFormatter.format(top.value)),
                "🔍"
            )
        }

        summary.budgets.forEach { b ->
            val spentInCategory = summary.categorySpending[b.category] ?: 0.0
            if (b.monthlyLimit > 0 && spentInCategory > b.monthlyLimit * 0.8) {
                out += Insight(
                    AppStrings.get(R.string.insight_budget_title, b.category),
                    AppStrings.get(
                        R.string.insight_budget_msg,
                        "%.0f".format(spentInCategory / b.monthlyLimit * 100),
                        MoneyFormatter.format(spentInCategory),
                        MoneyFormatter.format(b.monthlyLimit)
                    ),
                    "🎯", if (spentInCategory > b.monthlyLimit) "danger" else "warn"
                )
            }
        }

        if (summary.savingsGoal > 0) {
            val remaining = summary.savingsGoal - summary.savingsCurrent
            val needed = remaining / 30.0
            out += Insight(
                AppStrings.get(R.string.insight_goal_title),
                if (remaining <= 0) AppStrings.get(R.string.insight_goal_reached)
                else AppStrings.get(R.string.insight_goal_msg, MoneyFormatter.format(remaining), MoneyFormatter.format(needed)),
                "🏦", if (remaining <= 0) "good" else "info"
            )
        }

        if (summary.streak >= 3) {
            out += Insight(
                AppStrings.get(R.string.insight_streak_title),
                AppStrings.get(R.string.insight_streak_msg, summary.streak),
                "🔥", "good"
            )
        }

        debtSummary?.let { debtsSummary ->
            if (debtsSummary.overdueCount > 0) {
                out += Insight(
                    AppStrings.get(R.string.insight_overdue_title),
                    AppStrings.get(R.string.insight_overdue_msg, debtsSummary.overdueCount),
                    "⏰", "danger"
                )
            } else if (debtsSummary.dueSoonCount > 0) {
                out += Insight(
                    AppStrings.get(R.string.insight_duesoon_title),
                    AppStrings.get(R.string.insight_duesoon_msg, debtsSummary.dueSoonCount),
                    "📅", "warn"
                )
            }

            if (debtsSummary.iOwe > 0.0) {
                val interestLine = if (debtsSummary.monthlyInterestCost > 0.0) {
                    AppStrings.get(R.string.insight_interest_msg, MoneyFormatter.format(debtsSummary.monthlyInterestCost))
                } else ""
                out += Insight(
                    AppStrings.get(R.string.insight_iowe_title),
                    AppStrings.get(R.string.insight_iowe_msg, MoneyFormatter.format(debtsSummary.iOwe), interestLine),
                    "💳", if (debtsSummary.monthlyInterestCost > 0.0) "warn" else "info"
                )
            }

            if (debtsSummary.owedToMe > 0.0) {
                out += Insight(
                    AppStrings.get(R.string.insight_owedtome_title),
                    AppStrings.get(R.string.insight_owedtome_msg, MoneyFormatter.format(debtsSummary.owedToMe)),
                    "🤝", "good"
                )
            }

            when {
                debtsSummary.net < 0.0 -> out += Insight(
                    AppStrings.get(R.string.insight_negative_title),
                    AppStrings.get(R.string.insight_negative_msg, MoneyFormatter.format(-debtsSummary.net)),
                    "📉", "warn"
                )
                debtsSummary.net > 0.0 -> out += Insight(
                    AppStrings.get(R.string.insight_positive_title),
                    AppStrings.get(R.string.insight_positive_msg, MoneyFormatter.format(debtsSummary.net)),
                    "📈", "good"
                )
            }

            // Avalanche suggestion: the highest-rate debt clears first.
            val target = DebtMath.avalancheOrder(debts).firstOrNull { it.interestRate > 0.0 }
            if (target != null) {
                out += Insight(
                    AppStrings.get(R.string.insight_avalanche_title),
                    AppStrings.get(
                        R.string.insight_avalanche_msg,
                        target.person.ifBlank { "?" },
                        "%.1f".format(target.interestRate),
                        MoneyFormatter.format(DebtMath.remaining(target))
                    ),
                    "🏔️", "info"
                )
            }
        }

        if (summary.monthIncome > 0 && summary.monthExpenses > 0) {
            val safe = FinanceTools.safeToSpend(summary.monthIncome, summary.monthExpenses)
            out += Insight(
                AppStrings.get(R.string.insight_safe_title),
                AppStrings.get(R.string.insight_safe_msg, MoneyFormatter.format(safe.daily)),
                "🧭", "info"
            )
            val ef = FinanceTools.emergencyFund(summary.savingsCurrent, summary.monthExpenses)
            if (ef.monthsCovered < 1.0) {
                out += Insight(
                    AppStrings.get(R.string.insight_emergency_title),
                    AppStrings.get(R.string.insight_emergency_msg, MoneyFormatter.format(ef.gap)),
                    "🛟", "warn"
                )
            }
            val topCat = summary.categorySpending.maxByOrNull { it.value }
            if (topCat != null && summary.monthExpenses > 0 && topCat.value / summary.monthExpenses > 0.4) {
                out += Insight(
                    AppStrings.get(R.string.insight_tip_title),
                    AppStrings.get(R.string.insight_tip_msg, topCat.key, MoneyFormatter.format(topCat.value * 0.1)),
                    "💡", "warn"
                )
            }
        }
        val subs = FinanceTools.detectSubscriptions(expenses)
        if (subs.isNotEmpty()) {
            val s = subs.first()
            out += Insight(
                AppStrings.get(R.string.insight_sub_title),
                AppStrings.get(R.string.insight_sub_msg, s.name, MoneyFormatter.format(s.amount), s.count),
                "🔁", "info"
            )
        }
        return out
    }
}
