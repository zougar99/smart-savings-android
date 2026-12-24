package com.smartsavings.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.smartsavings.app.data.DebtEntity
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.util.DebtMath
import com.smartsavings.app.util.MoneyFormatter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class DebtFilter(val label: String) {
    ALL("Tout"), LENT("On me doit"), BORROWED("Je dois")
}

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.FRENCH)
private val inputDateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.FRENCH)

@Composable
private fun SplitBillDialog(
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (Double, List<String>, String, String) -> Unit
) {
    val context = LocalContext.current
    var total by remember { mutableStateOf("") }
    var people by remember { mutableStateOf("") }
    var note by remember { mutableStateOf(context.getString(R.string.split_bill_title)) }
    var type by remember { mutableStateOf(DebtMath.TYPE_OWED_TO_ME) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(context.getString(R.string.split_bill_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = type == DebtMath.TYPE_OWED_TO_ME, onClick = { type = DebtMath.TYPE_OWED_TO_ME }, label = { Text(context.getString(R.string.owed_to_me)) })
                    FilterChip(selected = type == DebtMath.TYPE_I_OWE, onClick = { type = DebtMath.TYPE_I_OWE }, label = { Text(context.getString(R.string.i_owe)) })
                }
                OutlinedTextField(value = total, onValueChange = { total = it }, label = { Text(context.getString(R.string.amount_hint, currency)) }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = people, onValueChange = { people = it }, label = { Text(context.getString(R.string.split_people)) }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text(context.getString(R.string.note)) }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                val parsedTotal = total.replace(',', '.').toDoubleOrNull() ?: 0.0
                val names = people.split(',').map { it.trim() }.filter { it.isNotBlank() }
                if (parsedTotal > 0 && names.isNotEmpty()) {
                    Text(context.getString(R.string.split_share, MoneyFormatter.format(parsedTotal / names.size, currency)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsedTotal = total.replace(',', '.').toDoubleOrNull()
                val names = people.split(',').map { it.trim() }.filter { it.isNotBlank() }
                when {
                    parsedTotal == null || parsedTotal <= 0.0 -> error = context.getString(R.string.debt_invalid_amount)
                    names.isEmpty() -> error = context.getString(R.string.debt_at_least_one_person)
                    else -> onConfirm(parsedTotal, names, type, note.ifBlank { "Split bill" })
                }
            }) { Text(context.getString(R.string.split_create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(context.getString(R.string.cancel)) } }
    )
}

private fun formatDueDate(debt: DebtEntity): String? = debt.dueDate?.let {
    Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().format(dateFormat)
}

private fun parseDueDate(text: String): Long? {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return null
    return runCatching {
        LocalDate.parse(trimmed, inputDateFormat)
            .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()
}

@Composable
fun DebtsScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val debts by vm.debts.collectAsState()
    val summary by vm.debtSummary.collectAsState()
    val settings by vm.settings.collectAsState()
    val currency = settings?.currency ?: "MAD"

    var filterName by rememberSaveable { mutableStateOf(DebtFilter.ALL.name) }
    val filter = DebtFilter.valueOf(filterName)
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<DebtEntity?>(null) }
    var paymentFor by remember { mutableStateOf<DebtEntity?>(null) }
    var deleteFor by remember { mutableStateOf<DebtEntity?>(null) }
    var showSplit by remember { mutableStateOf(false) }

    val visible = when (filter) {
        DebtFilter.ALL -> debts
        DebtFilter.LENT -> debts.filter { DebtMath.isLent(it) }
        DebtFilter.BORROWED -> debts.filterNot { DebtMath.isLent(it) }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item { DebtsHero(summary, currency) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                BalancePill(
                    label = context.getString(R.string.owed_to_me),
                    value = MoneyFormatter.compact(summary.owedToMe, currency),
                    accent = Color(0xFF1B9E77),
                    modifier = Modifier.weight(1f)
                )
                BalancePill(
                    label = context.getString(R.string.i_owe),
                    value = MoneyFormatter.compact(summary.iOwe, currency),
                    accent = Color(0xFFD1495B),
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (summary.overdueCount > 0 || summary.dueSoonCount > 0) {
            item {
                AlertRow(
                    overdue = summary.overdueCount,
                    dueSoon = summary.dueSoonCount
                )
            }
        }
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                DebtFilter.entries.forEach { option ->
                    FilterChip(
                        selected = filter == option,
                        onClick = { filterName = option.name },
                        label = { Text(option.label) }
                    )
                }
                Spacer(Modifier.weight(1f))
                OutlinedButton(onClick = { showSplit = true }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 8.dp)) { Text(context.getString(R.string.split_short)) }
                Button(
                    onClick = { editing = null; showEditor = true },
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(context.getString(R.string.debt_new))
                }
            }
        }
        if (visible.isEmpty()) {
            item {
                EmptyDebts(
                    hasAny = debts.isNotEmpty(),
                    onAdd = { editing = null; showEditor = true }
                )
            }
        } else {
            items(visible, key = { it.id }) { debt ->
                DebtCard(
                    debt = debt,
                    currency = currency,
                    onPay = { paymentFor = debt },
                    onSettle = { vm.settleDebt(debt) },
                    onReopen = { vm.reopenDebt(debt) },
                    onEdit = { editing = debt; showEditor = true },
                    onDelete = { deleteFor = debt }
                )
            }
        }
        if (summary.iOwe > 0.0) {
            item { RepaymentPlanCard(debts, currency) }
        }
        item {
            Text(
                stringResource(R.string.debt_tip),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    if (showEditor) {
        DebtEditorDialog(
            existing = editing,
            currency = currency,
            onDismiss = { showEditor = false; editing = null },
            onSave = { person, amount, type, dueDate, note, rate, reminder ->
                vm.saveDebt(editing, person, amount, type, dueDate, note, rate, reminder)
                showEditor = false
                editing = null
            }
        )
    }

    paymentFor?.let { debt ->
        PaymentDialog(
            debt = debt,
            currency = currency,
            onDismiss = { paymentFor = null },
            onConfirm = { amount ->
                vm.addDebtPayment(debt, amount)
                paymentFor = null
            }
        )
    }

    deleteFor?.let { debt ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text(context.getString(R.string.debt_delete_title)) },
            text = { Text("${debt.person} · ${MoneyFormatter.format(debt.amount, currency)}") },
            confirmButton = {
                TextButton(onClick = {
                    vm.deleteDebt(debt)
                    deleteFor = null
                }) { Text(context.getString(R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { deleteFor = null }) { Text(context.getString(R.string.cancel)) }
            }
        )
    }

    if (showSplit) {
        SplitBillDialog(
            currency = currency,
            onDismiss = { showSplit = false },
            onConfirm = { total, names, type, note ->
                vm.splitBill(total, names, type, note)
                showSplit = false
            }
        )
    }
}

@Composable
private fun DebtsHero(summary: DebtMath.DebtSummary, currency: String) {
    val context = LocalContext.current
    val positive = summary.net >= 0.0
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    if (positive) listOf(Color(0xFF126E5A), Color(0xFF1B9E77))
                    else listOf(Color(0xFF8E2B3B), Color(0xFFD1495B))
                )
            )
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                stringResource(R.string.debt_net_position),
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.labelLarge
            )
            Text(
                MoneyFormatter.format(summary.net, currency),
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                if (positive) context.getString(R.string.debt_positive_balance)
                else context.getString(R.string.debt_negative_balance),
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                Text(context.getString(R.string.debt_active_count, summary.activeCount), color = Color.White, style = MaterialTheme.typography.labelMedium)
                Text(context.getString(R.string.debt_settled_count, summary.settledCount), color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.labelMedium)
                if (summary.monthlyInterestCost > 0.0) {
                    Text(
                        context.getString(R.string.debt_monthly_interest, MoneyFormatter.compact(summary.monthlyInterestCost, currency)),
                        color = Color.White.copy(alpha = 0.85f),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}

@Composable
private fun BalancePill(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(accent.copy(alpha = 0.12f))
            .padding(horizontal = 14.dp, vertical = 12.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = accent)
    }
}

@Composable
private fun AlertRow(overdue: Int, dueSoon: Int) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f))
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            Icons.Default.Warning,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.error,
            modifier = Modifier.size(20.dp)
        )
        val parts = buildList {
            if (overdue > 0) add(stringResource(R.string.debt_overdue_count, overdue))
            if (dueSoon > 0) add(stringResource(R.string.debt_due_soon_count, dueSoon))
        }
        Text(
            parts.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun DebtCard(
    debt: DebtEntity,
    currency: String,
    onPay: () -> Unit,
    onSettle: () -> Unit,
    onReopen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current
    val lent = DebtMath.isLent(debt)
    val accent = if (lent) Color(0xFF1B9E77) else Color(0xFFD1495B)
    val outstanding = DebtMath.remaining(debt)
    val due = formatDueDate(debt)
    val overdue = DebtMath.isOverdue(debt)
    val dueSoon = DebtMath.isDueSoon(debt)
    val progress = DebtMath.progress(debt)

    SectionCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    debt.person.trim().take(1).uppercase(Locale.FRENCH).ifBlank { "?" },
                    fontWeight = FontWeight.Bold,
                    color = accent
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(debt.person.ifBlank { context.getString(R.string.debt_unnamed) }, fontWeight = FontWeight.SemiBold)
                Text(
                    if (lent) context.getString(R.string.debt_lent_by_me) else context.getString(R.string.debt_lent_to_me),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    MoneyFormatter.format(outstanding, currency),
                    fontWeight = FontWeight.Bold,
                    color = if (debt.settled) MaterialTheme.colorScheme.onSurfaceVariant else accent
                )
                Text(
                    context.getString(R.string.debt_of, MoneyFormatter.compact(debt.amount, currency)),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        if (debt.paidAmount > 0.0 || debt.settled) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)),
                    color = accent,
                    trackColor = accent.copy(alpha = 0.15f)
                )
                Text(
                    context.getString(R.string.debt_repaid, MoneyFormatter.format(DebtMath.repaid(debt), currency), (progress * 100).toInt()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            when {
                debt.settled -> StatusChip(context.getString(R.string.debt_settled_chip), Color(0xFF1B9E77))
                overdue -> StatusChip(context.getString(R.string.debt_overdue_chip), MaterialTheme.colorScheme.error)
                dueSoon -> StatusChip(context.getString(R.string.debt_due_chip, due), Color(0xFFB26A00))
                due != null -> StatusChip(context.getString(R.string.debt_due_chip, due), MaterialTheme.colorScheme.onSurfaceVariant)
                else -> StatusChip(context.getString(R.string.debt_no_due_chip), MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (debt.interestRate > 0.0) {
                StatusChip(context.getString(R.string.debt_annual_rate, debt.interestRate), MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.weight(1f))
            if (debt.settled) {
                IconButton(onClick = onReopen) {
                    Icon(Icons.Default.Refresh, contentDescription = context.getString(R.string.debt_reopen), modifier = Modifier.size(18.dp))
                }
            } else {
                IconButton(onClick = onPay) {
                    Icon(Icons.Default.Check, contentDescription = context.getString(R.string.debt_collect_action), modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onSettle) {
                    Icon(Icons.Default.Handshake, contentDescription = context.getString(R.string.debt_settle_all), modifier = Modifier.size(18.dp))
                }
            }
            IconButton(onClick = onEdit) {
                Icon(Icons.Default.Edit, contentDescription = context.getString(R.string.edit), modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = context.getString(R.string.delete), modifier = Modifier.size(18.dp))
            }
        }

        if (debt.note.isNotBlank()) {
            Text(debt.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StatusChip(text: String, color: Color) {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun RepaymentPlanCard(debts: List<DebtEntity>, currency: String) {
    val context = LocalContext.current
    val order = DebtMath.avalancheOrder(debts.filterNot { DebtMath.isLent(it) })
    SectionCard(context.getString(R.string.debt_plan_title)) {
        Text(
            context.getString(R.string.debt_plan_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        order.take(4).forEachIndexed { index, debt ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(26.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("${index + 1}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f)) {
                    Text(debt.person.ifBlank { context.getString(R.string.debt_unnamed) }, fontWeight = FontWeight.Medium)
                    Text(
                        context.getString(R.string.debt_rate_and_remaining, debt.interestRate, MoneyFormatter.compact(DebtMath.remaining(debt), currency)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val plan = DebtMath.installmentPlan(debt, (DebtMath.remaining(debt) / 6.0).coerceAtLeast(50.0))
                if (plan != null) {
                    Text(context.getString(R.string.debt_months_short, plan.months), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun EmptyDebts(hasAny: Boolean, onAdd: () -> Unit) {
    val context = LocalContext.current
    SectionCard {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier.size(56.dp).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.Handshake, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            }
            Text(
                context.getString(if (hasAny) R.string.debt_empty_filter else R.string.debt_empty_all),
                fontWeight = FontWeight.SemiBold
            )
            Text(
                context.getString(if (hasAny) R.string.debt_empty_filter_desc else R.string.debt_empty_all_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (!hasAny) {
                Button(onClick = onAdd) { Text(context.getString(R.string.debt_add_loan)) }
            }
        }
    }
}

@Composable
private fun DebtEditorDialog(
    existing: DebtEntity?,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (String, Double, String, Long?, String, Double, Boolean) -> Unit
) {
    val context = LocalContext.current
    var person by remember { mutableStateOf(existing?.person ?: "") }
    var amount by remember {
        mutableStateOf(existing?.amount?.takeIf { it > 0 }?.let { "%.2f".format(it) } ?: "")
    }
    var type by remember { mutableStateOf(existing?.type ?: DebtMath.TYPE_OWED_TO_ME) }
    var dueText by remember {
        mutableStateOf(
            existing?.dueDate?.let {
                Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate().format(inputDateFormat)
            } ?: ""
        )
    }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    var rate by remember {
        mutableStateOf(existing?.interestRate?.takeIf { it > 0 }?.let { "%.2f".format(it) } ?: "")
    }
    var reminder by remember { mutableStateOf(existing?.reminderEnabled ?: true) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(context.getString(if (existing == null) R.string.debt_new_title else R.string.debt_edit_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = type == DebtMath.TYPE_OWED_TO_ME,
                        onClick = { type = DebtMath.TYPE_OWED_TO_ME },
                        label = { Text(context.getString(R.string.debt_i_lend)) }
                    )
                    FilterChip(
                        selected = type == DebtMath.TYPE_I_OWE,
                        onClick = { type = DebtMath.TYPE_I_OWE },
                        label = { Text(context.getString(R.string.debt_i_borrow)) }
                    )
                }
                OutlinedTextField(
                    value = person,
                    onValueChange = { person = it },
                    label = { Text(context.getString(R.string.debt_person)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = it },
                    label = { Text(context.getString(R.string.amount_hint, currency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = dueText,
                    onValueChange = { dueText = it },
                    label = { Text(context.getString(R.string.debt_due_hint)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                if (type == DebtMath.TYPE_I_OWE) {
                    OutlinedTextField(
                        value = rate,
                        onValueChange = { rate = it },
                        label = { Text(context.getString(R.string.debt_rate_hint)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(context.getString(R.string.note)) },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(context.getString(R.string.debt_reminder), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            context.getString(R.string.debt_reminder_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = reminder, onCheckedChange = { reminder = it })
                }
                error?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsedAmount = amount.replace(',', '.').toDoubleOrNull()
                when {
                    person.isBlank() -> error = context.getString(R.string.debt_name_required)
                    parsedAmount == null || parsedAmount <= 0.0 -> error = context.getString(R.string.debt_valid_amount_required)
                    dueText.isNotBlank() && parseDueDate(dueText) == null ->
                        error = context.getString(R.string.debt_invalid_date_format)
                    else -> onSave(
                        person,
                        parsedAmount!!,
                        type,
                        parseDueDate(dueText),
                        note,
                        rate.replace(',', '.').toDoubleOrNull() ?: 0.0,
                        reminder
                    )
                }
            }) { Text(context.getString(if (existing == null) R.string.save else R.string.debt_update)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(context.getString(R.string.cancel)) }
        }
    )
}

@Composable
private fun PaymentDialog(
    debt: DebtEntity,
    currency: String,
    onDismiss: () -> Unit,
    onConfirm: (Double) -> Unit
) {
    val context = LocalContext.current
    val outstanding = DebtMath.remaining(debt)
    var value by remember { mutableStateOf("%.2f".format(outstanding)) }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(context.getString(if (DebtMath.isLent(debt)) R.string.debt_collect_title else R.string.debt_pay_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    context.getString(R.string.debt_remaining_line, debt.person.ifBlank { context.getString(R.string.debt_unnamed) }, MoneyFormatter.format(outstanding, currency)),
                    style = MaterialTheme.typography.bodyMedium
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = { value = it },
                    label = { Text(context.getString(R.string.amount_hint, currency)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(
                    onClick = { value = "%.2f".format(outstanding) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(context.getString(R.string.debt_pay_all)) }
            }
        },
        confirmButton = {
            Button(onClick = {
                val parsed = value.replace(',', '.').toDoubleOrNull()
                when {
                    parsed == null || parsed <= 0.0 -> error = context.getString(R.string.debt_invalid_amount)
                    parsed > outstanding + 0.01 -> error = context.getString(R.string.debt_exceeds_remaining)
                    else -> onConfirm(parsed!!)
                }
            }) { Text(context.getString(R.string.debt_confirm)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(context.getString(R.string.cancel)) }
        }
    )
}
