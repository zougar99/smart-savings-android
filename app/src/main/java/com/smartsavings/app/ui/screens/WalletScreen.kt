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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.ProgressRow
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.ui.components.categoryColor
import com.smartsavings.app.ui.components.categoryIcon
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.Money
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
    val context = LocalContext.current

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
        SectionCard(stringResource(R.string.income)) {
            income.forEach { s ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.SemiBold)
                        Text("${s.frequency} · ${MoneyFormatter.format(SalaryCalculator.monthlyAmount(s), currency)}${stringResource(R.string.per_month)}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { vm.deleteIncome(s) }) { Text(stringResource(R.string.delete)) }
                }
            }
            OutlinedTextField(incomeName, { incomeName = it }, label = { Text(stringResource(R.string.income_name)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(incomeAmount, { incomeAmount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.amount)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Monthly", "Weekly", "Daily", "Per hour").forEach { f ->
                    TextButton(onClick = { incomeFreq = f }) { Text(if (incomeFreq == f) "[$f]" else f) }
                }
            }
            Button(onClick = {
                val amt = incomeAmount.toDoubleOrNull() ?: return@Button
                vm.addIncome(incomeName.ifBlank { context.getString(R.string.income) }, Money.round(amt), incomeFreq)
                incomeName = ""; incomeAmount = ""
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_income)) }
        }

        SectionCard(stringResource(R.string.budgets)) {
            budgets.forEach { b ->
                val spent = dashboard.categorySpending[b.category] ?: 0.0
                ProgressRow("${categoryIcon(b.category)} ${b.category}", spent, b.monthlyLimit, categoryColor(b.category))
                TextButton(onClick = { vm.deleteBudget(b) }) { Text(stringResource(R.string.delete) + " ${b.category}") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseCategorizer.categories.forEach { c -> TextButton(onClick = { budgetCategory = c }) { Text(if (budgetCategory == c) "[$c]" else c) } }
            }
            OutlinedTextField(budgetLimit, { budgetLimit = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.monthly_limit_for, budgetCategory)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Button(onClick = { budgetLimit.toDoubleOrNull()?.let { vm.setBudget(budgetCategory, it); budgetLimit = "" } }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save_budget)) }
        }

        SectionCard(stringResource(R.string.savings_goal_card)) {
            Text(stringResource(R.string.savings_pool_label, MoneyFormatter.format(settings?.savingsCurrent ?: 0.0, currency)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(goal, { goal = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.goal_amount, currency)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(savingsAdd, { savingsAdd = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.add_to_savings)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { goal.toDoubleOrNull()?.let { vm.setSavingsGoal(it) } }) { Text(stringResource(R.string.save_goal)) }
                OutlinedButton(onClick = { savingsAdd.toDoubleOrNull()?.let { vm.addToSavings(it); savingsAdd = "" } }) { Text(stringResource(R.string.add)) }
            }
        }

        SectionCard(stringResource(R.string.recurring_expenses)) {
            recurring.forEach { r ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) { Text(r.name, fontWeight = FontWeight.SemiBold); Text("${r.frequency} · ${MoneyFormatter.format(r.amount, currency)}") }
                    TextButton(onClick = { vm.deleteRecurring(r) }) { Text(stringResource(R.string.delete)) }
                }
            }
            OutlinedTextField(recName, { recName = it }, label = { Text(stringResource(R.string.income_name)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(recAmount, { recAmount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.amount)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Monthly", "Weekly", "Daily", "Every 15 days").forEach { f ->
                    TextButton(onClick = { recFreq = f }) { Text(if (recFreq == f) "[$f]" else f) }
                }
            }
            Button(onClick = { val amt = recAmount.toDoubleOrNull() ?: return@Button; vm.addRecurring(recName.ifBlank { context.getString(R.string.recurring_expenses) }, Money.round(amt), recCat, recFreq); recName = ""; recAmount = "" }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_recurring)) }
        }
        Spacer(Modifier.height(20.dp))
    }
}
