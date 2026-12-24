package com.smartsavings.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.data.ExpenseEntity
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.ui.components.categoryColor
import com.smartsavings.app.ui.components.categoryIcon
import com.smartsavings.app.util.DateUtils
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.Reconciliation
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun TransactionsScreen(
    vm: SmartSavingsViewModel,
    modifier: Modifier = Modifier,
    onBack: () -> Unit
) {
    val expenses by vm.expenses.collectAsState()
    val budgets by vm.budgets.collectAsState()
    val summary by vm.dashboard.collectAsState()
    val settings by vm.settings.collectAsState()
    val debts by vm.debts.collectAsState()
    val goalAllocated by vm.goalAllocated.collectAsState()
    val currency = settings?.currency ?: "MAD"
    val context = LocalContext.current

    var period by remember { mutableStateOf("month") }
    var categoryFilter by remember { mutableStateOf<String?>(null) }
    var sourceFilter by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf<ExpenseEntity?>(null) }
    var undoAvailable by remember { mutableStateOf(false) }
    var editError by remember { mutableStateOf<String?>(null) }

    val now = System.currentTimeMillis()
    val categories = remember(expenses) { (ExpenseCategorizer.categories + expenses.map { it.category }).distinct() }
    val sources = remember(expenses) { expenses.map { it.source }.distinct().sorted() }
    val filtered = remember(expenses, period, categoryFilter, sourceFilter, query, now) {
        val start = when (period) {
            "month" -> DateUtils.startOfMonth(now)
            "30d" -> now - 30L * 86_400_000L
            else -> 0L
        }
        expenses.filter { e ->
            e.date >= start &&
                (categoryFilter == null || e.category == categoryFilter) &&
                (sourceFilter == null || e.source == sourceFilter) &&
                (query.isBlank() || e.note.contains(query, true) || e.category.contains(query, true) || e.amount.toString().contains(query))
        }
    }

    var actualBalance by remember { mutableStateOf("") }
    var reconciliation by remember { mutableStateOf<Reconciliation.Result?>(null) }
    var reconcileStatus by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.close)) }
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.transactions_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.transactions_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionCard {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("all" to R.string.transactions_filter_all, "month" to R.string.transactions_filter_month, "30d" to R.string.transactions_filter_30d)
                        .forEach { (key, label) ->
                            FilterChip(selected = period == key, onClick = { period = key }, label = { Text(stringResource(label)) })
                        }
                }
                OutlinedTextField(query, { query = it }, label = { Text(stringResource(R.string.recent_search_label)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = categoryFilter == null, onClick = { categoryFilter = null }, label = { Text(stringResource(R.string.category) + ": " + stringResource(R.string.transactions_filter_all)) })
                    categories.take(5).forEach { cat ->
                        FilterChip(selected = categoryFilter == cat, onClick = { categoryFilter = if (categoryFilter == cat) null else cat }, label = { Text(cat) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = sourceFilter == null, onClick = { sourceFilter = null }, label = { Text(stringResource(R.string.source) + ": " + stringResource(R.string.transactions_filter_all)) })
                    sources.forEach { src ->
                        FilterChip(selected = sourceFilter == src, onClick = { sourceFilter = if (sourceFilter == src) null else src }, label = { Text(src) })
                    }
                }
                Text(stringResource(R.string.transactions_count, filtered.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (undoAvailable) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(stringResource(R.string.transactions_deleted), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = {
                        vm.undoDelete()
                        undoAvailable = false
                    }) { Text(stringResource(R.string.transactions_undo)) }
                }
            }
        }
        if (filtered.isEmpty()) {
            item { Text(stringResource(R.string.transactions_empty), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(filtered, key = { it.id }) { e ->
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surface).padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(categoryColor(e.category).copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Text(categoryIcon(e.category))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.note.ifBlank { e.category }, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(
                        "${DateUtils.prettyDate(e.date)} · ${e.category} · ${e.source}",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("-${MoneyFormatter.format(e.amount, currency)}", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.error)
                    Row {
                        IconButton(onClick = { editing = e; editError = null }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Edit, contentDescription = stringResource(R.string.edit), modifier = Modifier.size(18.dp))
                        }
                        IconButton(onClick = { vm.deleteExpense(e) { undoAvailable = it != null } }, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = stringResource(R.string.delete), modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.reconciliation_title)) {
                Text(stringResource(R.string.reconciliation_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    actualBalance, { actualBalance = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                    label = { Text(stringResource(R.string.reconciliation_balance_label, currency)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(), singleLine = true
                )
                Button(onClick = {
                    val value = actualBalance.replace(',', '.').toDoubleOrNull()
                    if (value != null) {
                        reconciliation = Reconciliation.reconcile(
                            enteredBalance = value,
                            savingsCurrent = summary.savingsCurrent,
                            monthIncome = summary.monthIncome,
                            monthExpenses = summary.monthExpenses,
                            goalAllocated = goalAllocated,
                            debts = debts
                        )
                        reconcileStatus = null
                    }
                }) { Text(stringResource(R.string.reconciliation_compute)) }
                reconciliation?.let { result ->
                    Text(stringResource(R.string.reconciliation_estimated, MoneyFormatter.format(result.estimatedBalance, currency)), fontWeight = FontWeight.Medium)
                    Text(stringResource(R.string.reconciliation_difference, MoneyFormatter.format(result.difference, currency)),
                        color = if (result.difference == 0.0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                    result.formulaBreakdown.forEach { (label, value) ->
                        Text("• $label: ${MoneyFormatter.format(value, currency)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(stringResource(R.string.reconciliation_formula), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (result.suggestedSavingsAdjustment != 0.0) {
                        OutlinedButton(onClick = {
                            vm.addToSavings(result.suggestedSavingsAdjustment)
                            reconcileStatus = context.getString(R.string.reconciliation_applied)
                        }) {
                            Text(stringResource(R.string.reconciliation_apply, MoneyFormatter.format(result.suggestedSavingsAdjustment, currency)))
                        }
                    }
                }
                reconcileStatus?.let { Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall) }
                Text(stringResource(R.string.budgets_by_category) + ": ${budgets.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    editing?.let { original ->
        var amount by remember(original.id) { mutableStateOf(original.amount.toString()) }
        var note by remember(original.id) { mutableStateOf(original.note) }
        var category by remember(original.id) { mutableStateOf(original.category) }
        var dateText by remember(original.id) {
            mutableStateOf(Instant.ofEpochMilli(original.date).atZone(ZoneId.systemDefault()).toLocalDate().toString())
        }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(stringResource(R.string.transactions_edit_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        amount, { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                        label = { Text(stringResource(R.string.amount) + " ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
                    )
                    OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.note_merchant_label)) }, singleLine = true)
                    OutlinedTextField(dateText, { dateText = it }, label = { Text(stringResource(R.string.date) + " (yyyy-MM-dd)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (ExpenseCategorizer.categories + category).distinct().forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat) })
                        }
                    }
                    editError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = amount.replace(',', '.').toDoubleOrNull() ?: 0.0
                    val date = runCatching { LocalDate.parse(dateText.trim()).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli() }
                        .getOrElse { original.date }
                    if (value <= 0.0) {
                        editError = context.getString(R.string.transactions_invalid_amount)
                    } else {
                        vm.updateExpense(original, value, category, note.trim(), date) { ok ->
                            if (ok) editing = null else editError = context.getString(R.string.transactions_invalid_amount)
                        }
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}
