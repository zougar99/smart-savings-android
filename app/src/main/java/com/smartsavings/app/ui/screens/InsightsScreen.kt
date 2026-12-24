package com.smartsavings.app.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.util.DebtMath
import com.smartsavings.app.util.Gamification
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.FinanceTools

@Composable
fun InsightsScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier) {
    val insights by vm.insights.collectAsState()
    val settings by vm.settings.collectAsState()
    val dashboard by vm.dashboard.collectAsState()
    val safe by vm.safeToSpend.collectAsState()
    val emergency by vm.emergencyFund.collectAsState()
    val netWorth by vm.netWorth.collectAsState()
    val goalPlan by vm.goalPlan.collectAsState()
    val persona by vm.spendingPersona.collectAsState()
    val subs by vm.subscriptions.collectAsState()
    val rollovers by vm.rollovers.collectAsState()
    val debts by vm.debts.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val expenses by vm.expenses.collectAsState()
    val currency = settings?.currency ?: "MAD"
    val context = LocalContext.current

    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var saveAmount by remember { mutableStateOf("") }
    var extraExpense by remember { mutableStateOf("") }
    var scenarioResult by remember { mutableStateOf("") }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            SectionCard(stringResource(R.string.smart_plan)) {
                Text(stringResource(R.string.safe_to_spend_line, MoneyFormatter.format(safe.daily, currency), safe.daysLeft))
                Text(stringResource(R.string.net_worth_line, MoneyFormatter.format(netWorth.total, currency)))
                Text(stringResource(R.string.emergency_fund_line, emergency.monthsCovered, emergency.targetMonths, MoneyFormatter.format(emergency.gap, currency)))
                val goal = if (goalPlan.monthsToGoal == Int.MAX_VALUE) stringResource(R.string.goal_adjust_short) else MoneyFormatter.format(goalPlan.monthlyNeeded, currency) + stringResource(R.string.insights_per_month) + " · ~${goalPlan.monthsToGoal} " + stringResource(R.string.months)
                Text(stringResource(R.string.goal_line, goal))
                Text(stringResource(R.string.persona_line, persona))
            }
        }
        item { SectionCard(stringResource(R.string.insights_title)) { Text(stringResource(R.string.insights_desc)) } }
        item {
            val trends = remember(expenses) { FinanceTools.categoryTrends(expenses).take(5) }
            if (trends.isNotEmpty()) {
                SectionCard(stringResource(R.string.trends_title)) {
                    Text(stringResource(R.string.trends_desc), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    trends.forEach { trend ->
                        val direction = when {
                            trend.change > 0.0 -> "↑"
                            trend.change < 0.0 -> "↓"
                            else -> "→"
                        }
                        val percent = trend.changePercent?.let { " (${if (it > 0) "+" else ""}${it.toInt()}%)" } ?: " (${stringResource(R.string.trend_new)})"
                        Text("$direction ${trend.category}: ${MoneyFormatter.format(trend.current, currency)}$percent", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        items(insights) { i ->
            SectionCard {
                Text("${i.icon} ${i.title}", fontWeight = FontWeight.SemiBold)
                Text(i.message, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (subs.isNotEmpty()) {
            item {
                SectionCard(stringResource(R.string.detected_subscriptions)) {
                    subs.forEach { s ->
                        Text("• ${s.name}: ~${MoneyFormatter.format(s.amount, currency)} (${s.count}x)")
                    }
                }
            }
        }
        if (rollovers.isNotEmpty()) {
            item {
                SectionCard(stringResource(R.string.budget_rollovers)) {
                    rollovers.forEach { r ->
                        Text("• ${r.category}: ${MoneyFormatter.format(r.unspent, currency)} — ${stringResource(R.string.budget_rollovers)}")
                    }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.ask_finances)) {
                OutlinedTextField(value = question, onValueChange = { question = it }, label = { Text(stringResource(R.string.ask_question)) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Button(onClick = { answer = vm.askFinance(question) }) { Text(stringResource(R.string.ask)) }
                if (answer.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(answer)
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.scenario_sim)) {
                OutlinedTextField(value = saveAmount, onValueChange = { saveAmount = it }, label = { Text(stringResource(R.string.monthly_save_mad, currency)) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(value = extraExpense, onValueChange = { extraExpense = it }, label = { Text(stringResource(R.string.extra_expense_mad, currency)) }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val m = saveAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val months = vm.simulateSave(m)
                        scenarioResult = if (months == Int.MAX_VALUE) context.getString(R.string.scenario_insufficient) else context.getString(R.string.scenario_months, months)
                    }) { Text(stringResource(R.string.simulate_save)) }
                    Button(onClick = {
                        val e = extraExpense.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val bal = vm.simulateExpense(e)
                        scenarioResult = context.getString(R.string.scenario_balance, MoneyFormatter.format(bal, currency))
                    }) { Text(stringResource(R.string.simulate_expense)) }
                }
                if (scenarioResult.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(scenarioResult) }
            }
        }
        item {
            val activeDebts = debts.filter { !it.settled }
            if (activeDebts.isNotEmpty()) {
                SectionCard(stringResource(R.string.debt_payoff_title)) {
                    val avalanche = DebtMath.avalancheOrder(activeDebts).take(3)
                    val snowball = DebtMath.snowballOrder(activeDebts).take(3)
                    Text(stringResource(R.string.avalanche_line, avalanche.joinToString { it.person.ifBlank { "?" } }), style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.snowball_line, snowball.joinToString { it.person.ifBlank { "?" } }), style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            if (budgets.isNotEmpty()) {
                val monthNow = java.time.LocalDate.now().monthValue
                val monthExpenses = expenses.filter { java.time.Instant.ofEpochMilli(it.date).atZone(java.time.ZoneId.systemDefault()).monthValue == monthNow }
                val suggestions = budgets.mapNotNull { b ->
                    val spent = monthExpenses.filter { it.category.equals(b.category, true) }.sumOf { it.amount }
                    val limit = b.monthlyLimit
                    when {
                        limit > 0 && spent > limit * 1.1 -> b.category to context.getString(R.string.budget_adjust_inc, (spent/limit*100).toInt())
                        limit > 0 && spent < limit * 0.5 -> b.category to context.getString(R.string.budget_adjust_dec, (spent/limit*100).toInt())
                        else -> null
                    }
                }.take(4)
                if (suggestions.isNotEmpty()) {
                    SectionCard(stringResource(R.string.budget_adjust_title)) {
                        suggestions.forEach { (cat, msg) -> Text("• $cat: $msg", style = MaterialTheme.typography.bodySmall) }
                        Text(stringResource(R.string.budget_adjust_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.gamification_title)) {
                Text(stringResource(R.string.points_streak, dashboard.totalPoints, dashboard.streak), fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(8.dp))
                val unlocked = settings?.unlockedBadges?.split(',')?.filter { it.isNotBlank() }?.toSet().orEmpty()
                Gamification.badges.forEach { b ->
                    val ok = b.id in unlocked
                    Text("${if (ok) "✅" else "⬜"} ${b.icon} ${b.title} — ${b.description}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.algorithms_title)) {
                Text(stringResource(R.string.alg_health), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.alg_anomaly), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.alg_safe), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.alg_forecast), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.alg_debts), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.alg_notifications), style = MaterialTheme.typography.bodySmall)
                Text(stringResource(R.string.alg_502020), style = MaterialTheme.typography.bodySmall)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}
