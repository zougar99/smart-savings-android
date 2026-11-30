package com.smartsavings.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.smartsavings.app.data.IncomeSourceEntity
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.ProgressRow
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.ui.components.categoryColor
import com.smartsavings.app.ui.components.categoryIcon
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.SalaryCalculator

@Composable
fun WalletScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier) {
    val income by vm.income.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val recurring by vm.recurring.collectAsState()
    val settings by vm.settings.collectAsState()
    val dashboard by vm.dashboard.collectAsState()
    val currency = settings?.currency ?: "MAD"

    var incomeName by remember { mutableStateOf("") }
    var incomeAmount by remember { mutableStateOf("") }
    var incomeFreq by remember { mutableStateOf("Monthly") }
    var budgetCategory by remember { mutableStateOf("Food") }
    var budgetLimit by remember { mutableStateOf("") }
    var goal by remember(settings?.savingsGoal) { mutableStateOf(settings?.savingsGoal?.toString() ?: "5000") }
    var savingsAdd by remember { mutableStateOf("") }
    var recName by remember { mutableStateOf("") }
    var recAmount by remember { mutableStateOf("") }
    var recCat by remember { mutableStateOf("Bills") }
    var recFreq by remember { mutableStateOf("Monthly") }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionCard("Revenus") {
            income.forEach { s ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.SemiBold)
                        Text("${s.frequency} · ${MoneyFormatter.format(SalaryCalculator.monthlyAmount(s), currency)}/mois", style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { vm.deleteIncome(s) }) { Text("Supprimer") }
                }
            }
            OutlinedTextField(incomeName, { incomeName = it }, label = { Text("Nom") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(incomeAmount, { incomeAmount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Montant") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Monthly", "Weekly", "Daily", "Per hour").forEach { f ->
                    TextButton(onClick = { incomeFreq = f }) { Text(if (incomeFreq == f) "[$f]" else f) }
                }
            }
            Button(onClick = {
                val amt = incomeAmount.toDoubleOrNull() ?: return@Button
                vm.addIncome(incomeName.ifBlank { "Revenu" }, amt, incomeFreq)
                incomeName = ""; incomeAmount = ""
            }, modifier = Modifier.fillMaxWidth()) { Text("Ajouter revenu") }
        }

        SectionCard("Budgets") {
            budgets.forEach { b ->
                val spent = dashboard.categorySpending[b.category] ?: 0.0
                ProgressRow("${categoryIcon(b.category)} ${b.category}", spent, b.monthlyLimit, categoryColor(b.category))
                TextButton(onClick = { vm.deleteBudget(b) }) { Text("Supprimer ${b.category}") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseCategorizer.categories.forEach { c -> TextButton(onClick = { budgetCategory = c }) { Text(if (budgetCategory == c) "[$c]" else c) } }
            }
            OutlinedTextField(budgetLimit, { budgetLimit = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Limite mensuelle pour $budgetCategory") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Button(onClick = { budgetLimit.toDoubleOrNull()?.let { vm.setBudget(budgetCategory, it); budgetLimit = "" } }, modifier = Modifier.fillMaxWidth()) { Text("Enregistrer budget") }
        }

        SectionCard("Objectif d'épargne") {
            OutlinedTextField(goal, { goal = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Objectif ($currency)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(savingsAdd, { savingsAdd = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Ajouter à l'épargne") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { goal.toDoubleOrNull()?.let { vm.setSavingsGoal(it) } }) { Text("Sauver objectif") }
                OutlinedButton(onClick = { savingsAdd.toDoubleOrNull()?.let { vm.addToSavings(it); savingsAdd = "" } }) { Text("Ajouter") }
            }
        }

        SectionCard("Dépenses récurrentes") {
            recurring.forEach { r ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) { Text(r.name, fontWeight = FontWeight.SemiBold); Text("${r.frequency} · ${MoneyFormatter.format(r.amount, currency)}") }
                    TextButton(onClick = { vm.deleteRecurring(r) }) { Text("Supprimer") }
                }
            }
            OutlinedTextField(recName, { recName = it }, label = { Text("Nom") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(recAmount, { recAmount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Montant") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Monthly", "Weekly", "Daily").forEach { f -> TextButton(onClick = { recFreq = f }) { Text(if (recFreq == f) "[$f]" else f) } } }
            Button(onClick = { val amt = recAmount.toDoubleOrNull() ?: return@Button; vm.addRecurring(recName.ifBlank { "Récurrent" }, amt, recCat, recFreq); recName = ""; recAmount = "" }, modifier = Modifier.fillMaxWidth()) { Text("Ajouter récurrent") }
        }
        Spacer(Modifier.height(20.dp))
    }
}
