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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.data.PurchaseGoalEntity
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.ProgressRow
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.ui.components.categoryColor
import com.smartsavings.app.ui.components.categoryIcon
import com.smartsavings.app.util.DateUtils
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.SalaryCalculator
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun WalletScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier) {
    val income by vm.income.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val recurring by vm.recurring.collectAsState()
    val settings by vm.settings.collectAsState()
    val dashboard by vm.dashboard.collectAsState()
    val purchaseGoals by vm.purchaseGoals.collectAsState()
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

    var pgName by remember { mutableStateOf("") }
    var pgTarget by remember { mutableStateOf("") }
    var pgSaved by remember { mutableStateOf("") }
    var pgDate by remember { mutableStateOf("") }
    var pgNote by remember { mutableStateOf("") }
    var pgUrl by remember { mutableStateOf("") }
    var editingGoal by remember { mutableStateOf<PurchaseGoalEntity?>(null) }
    var addAmountGoal by remember { mutableStateOf<PurchaseGoalEntity?>(null) }
    var addAmountValue by remember { mutableStateOf("") }

    Column(modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SectionCard(stringResource(R.string.income_sources)) {
            income.forEach { s ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text(s.name, fontWeight = FontWeight.SemiBold)
                        Text("${s.frequency} • ${MoneyFormatter.format(SalaryCalculator.monthlyAmount(s), currency)}/${stringResource(R.string.per_month)}", style = MaterialTheme.typography.bodySmall)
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
                vm.addIncome(incomeName.ifBlank { "Income" }, amt, incomeFreq)
                incomeName = ""; incomeAmount = ""
            }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_income)) }
        }

        SectionCard(stringResource(R.string.budgets)) {
            budgets.forEach { b ->
                val spent = dashboard.categorySpending[b.category] ?: 0.0
                ProgressRow("${categoryIcon(b.category)} ${b.category}", spent, b.monthlyLimit, categoryColor(b.category))
                TextButton(onClick = { vm.deleteBudget(b) }) { Text("${stringResource(R.string.delete)} ${b.category}") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpenseCategorizer.categories.forEach { c -> TextButton(onClick = { budgetCategory = c }) { Text(if (budgetCategory == c) "[$c]" else c) } }
            }
            OutlinedTextField(budgetLimit, { budgetLimit = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.monthly_limit_for, budgetCategory)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Button(onClick = { budgetLimit.toDoubleOrNull()?.let { vm.setBudget(budgetCategory, it); budgetLimit = "" } }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.save_budget)) }
        }

        SectionCard(stringResource(R.string.savings_goal)) {
            OutlinedTextField(goal, { goal = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.goal_amount, currency)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(savingsAdd, { savingsAdd = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.add_to_savings)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { goal.toDoubleOrNull()?.let { vm.setSavingsGoal(it) } }) { Text(stringResource(R.string.save_goal)) }
                OutlinedButton(onClick = { savingsAdd.toDoubleOrNull()?.let { vm.addToSavings(it); savingsAdd = "" } }) { Text(stringResource(R.string.add)) }
            }
        }

        SectionCard(stringResource(R.string.purchase_goals)) {
            Text(stringResource(R.string.purchase_goals_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            purchaseGoals.forEach { g ->
                val progress = if (g.targetAmount > 0) (g.savedAmount / g.targetAmount).toFloat().coerceIn(0f, 1f) else 0f
                Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Column(Modifier.weight(1f)) {
                            Text(g.name, fontWeight = FontWeight.SemiBold)
                            Text("${MoneyFormatter.format(g.savedAmount, currency)} / ${MoneyFormatter.format(g.targetAmount, currency)}", style = MaterialTheme.typography.bodySmall)
                            g.targetDate?.let { Text(stringResource(R.string.target_date_label, DateUtils.formatDate(it)), style = MaterialTheme.typography.labelSmall) }
                            if (g.note.isNotBlank()) Text(g.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (g.productUrl.isNotBlank()) Text(g.productUrl, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(if (g.purchased) "✅" else "${(progress * 100).toInt()}%")
                    }
                    LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { addAmountGoal = g; addAmountValue = "" }) { Text(stringResource(R.string.add_savings)) }
                        TextButton(onClick = {
                            editingGoal = g
                            pgName = g.name; pgTarget = g.targetAmount.toString(); pgSaved = g.savedAmount.toString()
                            pgDate = g.targetDate?.let { DateUtils.isoDate(it) } ?: ""; pgNote = g.note; pgUrl = g.productUrl
                        }) { Text(stringResource(R.string.edit)) }
                        TextButton(onClick = { vm.setPurchaseGoalPurchased(g, !g.purchased) }) { Text(if (g.purchased) stringResource(R.string.reopen) else stringResource(R.string.purchased)) }
                        TextButton(onClick = { vm.deletePurchaseGoal(g) }) { Text(stringResource(R.string.delete)) }
                    }
                }
            }

            OutlinedTextField(pgName, { pgName = it }, label = { Text(stringResource(R.string.purchase_goal_name)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pgTarget, { pgTarget = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.purchase_goal_target, currency)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pgSaved, { pgSaved = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.purchase_goal_saved, currency)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pgDate, { pgDate = it }, label = { Text(stringResource(R.string.purchase_goal_target_date)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pgNote, { pgNote = it }, label = { Text(stringResource(R.string.purchase_goal_note)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(pgUrl, { pgUrl = it }, label = { Text(stringResource(R.string.purchase_goal_url)) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    val target = pgTarget.toDoubleOrNull() ?: return@Button
                    val saved = pgSaved.toDoubleOrNull() ?: 0.0
                    val dateMillis = pgDate.trim().takeIf { it.isNotBlank() }?.let { runCatching { LocalDate.parse(it).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull() }
                    vm.savePurchaseGoal(editingGoal, pgName, target, saved, dateMillis, pgNote, pgUrl)
                    editingGoal = null; pgName = ""; pgTarget = ""; pgSaved = ""; pgDate = ""; pgNote = ""; pgUrl = ""
                }) { Text(if (editingGoal == null) stringResource(R.string.add_goal) else stringResource(R.string.update_goal)) }
                if (editingGoal != null) OutlinedButton(onClick = { editingGoal = null; pgName = ""; pgTarget = ""; pgSaved = ""; pgDate = ""; pgNote = ""; pgUrl = "" }) { Text(stringResource(R.string.cancel)) }
            }
        }

        SectionCard(stringResource(R.string.recurring_expenses)) {
            recurring.forEach { r ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) { Text(r.name, fontWeight = FontWeight.SemiBold); Text("${r.frequency} • ${MoneyFormatter.format(r.amount, currency)}") }
                    TextButton(onClick = { vm.deleteRecurring(r) }) { Text(stringResource(R.string.delete)) }
                }
            }
            OutlinedTextField(recName, { recName = it }, label = { Text(stringResource(R.string.recurring_name)) }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(recAmount, { recAmount = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text(stringResource(R.string.amount)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { listOf("Monthly", "Weekly", "Daily").forEach { f -> TextButton(onClick = { recFreq = f }) { Text(if (recFreq == f) "[$f]" else f) } } }
            Button(onClick = { val amt = recAmount.toDoubleOrNull() ?: return@Button; vm.addRecurring(recName.ifBlank { "Recurring" }, amt, recCat, recFreq); recName = ""; recAmount = "" }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_recurring)) }
        }
        Spacer(Modifier.height(20.dp))
    }

    addAmountGoal?.let { g ->
        AlertDialog(
            onDismissRequest = { addAmountGoal = null },
            title = { Text(stringResource(R.string.add_to_goal, g.name)) },
            text = {
                OutlinedTextField(
                    value = addAmountValue,
                    onValueChange = { addAmountValue = it.filter { c -> c.isDigit() || c == '.' } },
                    label = { Text(stringResource(R.string.amount_label, currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
            },
            confirmButton = {
                Button(onClick = {
                    addAmountValue.toDoubleOrNull()?.let { vm.addPurchaseGoalSaving(g, it) }
                    addAmountGoal = null
                }) { Text(stringResource(R.string.add)) }
            },
            dismissButton = { TextButton(onClick = { addAmountGoal = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
