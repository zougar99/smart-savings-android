package com.smartsavings.app.ui.screens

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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.util.Gamification
import com.smartsavings.app.util.MoneyFormatter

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
    val currency = settings?.currency ?: "MAD"

    var question by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var saveAmount by remember { mutableStateOf("") }
    var extraExpense by remember { mutableStateOf("") }
    var scenarioResult by remember { mutableStateOf("") }

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            SectionCard(stringResource(R.string.smart_plan)) {
                Text("Safe-to-spend: ${MoneyFormatter.format(safe.daily, currency)}/jour (${safe.daysLeft} jours restants)")
                Text("Net worth: ${MoneyFormatter.format(netWorth.total, currency)}")
                Text("Fonds d'urgence: ${String.format("%.1f", emergency.monthsCovered)} / ${emergency.targetMonths} mois (manque ${MoneyFormatter.format(emergency.gap, currency)})")
                val goal = if (goalPlan.monthsToGoal == Int.MAX_VALUE) "ajuster budget" else "${MoneyFormatter.format(goalPlan.monthlyNeeded, currency)}/mois · ~${goalPlan.monthsToGoal} mois"
                Text("Objectif: $goal")
                Text("Persona: $persona")
            }
        }
        item { SectionCard(stringResource(R.string.insights_title)) { Text(stringResource(R.string.insights_desc)) } }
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
                        Text("• ${r.category}: ${MoneyFormatter.format(r.unspent, currency)} non dépensé")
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
                        scenarioResult = if (months == Int.MAX_VALUE) "Épargne insuffisante." else "Objectif atteint en ~$months mois."
                    }) { Text(stringResource(R.string.simulate_save)) }
                    Button(onClick = {
                        val e = extraExpense.replace(',', '.').toDoubleOrNull() ?: 0.0
                        val bal = vm.simulateExpense(e)
                        scenarioResult = "Solde: ${MoneyFormatter.format(bal, currency)}"
                    }) { Text(stringResource(R.string.simulate_expense)) }
                }
                if (scenarioResult.isNotBlank()) { Spacer(Modifier.height(8.dp)); Text(scenarioResult) }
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
        item { Spacer(Modifier.height(20.dp)) }
    }
}
