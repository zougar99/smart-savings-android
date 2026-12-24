package com.smartsavings.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.data.SavingsGoalEntity
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.ProgressRow
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.ui.components.StatPill
import com.smartsavings.app.util.CashflowCalendar
import com.smartsavings.app.util.Money
import com.smartsavings.app.util.MoneyFormatter
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

@Composable
fun PlanningScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier) {
    val income by vm.income.collectAsState()
    val expenses by vm.expenses.collectAsState()
    val recurring by vm.recurring.collectAsState()
    val debts by vm.debts.collectAsState()
    val settings by vm.settings.collectAsState()
    val goals by vm.savingsGoals.collectAsState()
    val currency = settings?.currency ?: "MAD"
    val savingsPool = settings?.savingsCurrent ?: 0.0
    val context = LocalContext.current

    var month by remember { mutableStateOf(YearMonth.now()) }
    var selectedDay by remember { mutableStateOf<LocalDate?>(null) }
    val events = remember(month, income, expenses, recurring, debts) {
        CashflowCalendar.monthEvents(month, income, expenses, recurring, debts)
    }
    val totals = remember(events) { CashflowCalendar.dailyTotals(events) }
    val day = selectedDay?.takeIf { YearMonth.from(it) == month } ?: month.atDay(1)
    val dayEvents = remember(events, day) { events.filter { LocalDate.ofInstant(java.time.Instant.ofEpochMilli(it.date), java.time.ZoneId.systemDefault()) == day } }

    val expectedIncome = Money.sum(events.filter { it.kind == CashflowCalendar.Kind.INCOME || (it.kind == CashflowCalendar.Kind.DEBT_DUE && it.amount > 0) }.map { it.amount })
    val outgoing = Money.sum(events.filter { it.signedAmount < 0 }.map { abs(it.signedAmount) })
    val net = Money.subtract(expectedIncome, outgoing)

    var goalToFund by remember { mutableStateOf<SavingsGoalEntity?>(null) }
    var fundAmount by remember { mutableStateOf("") }
    var fundError by remember { mutableStateOf<String?>(null) }
    var showNewGoal by remember { mutableStateOf(false) }
    var showPlanner by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            SectionCard(stringResource(R.string.planning_title)) {
                Text(stringResource(R.string.planning_subtitle), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1); selectedDay = null }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.calendar_prev_month))
                    }
                    Text(
                        month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()).replaceFirstChar { it.uppercase(Locale.getDefault()) } + " ${month.year}",
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = { month = month.plusMonths(1); selectedDay = null }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.calendar_next_month))
                    }
                }
                CalendarGrid(month, totals, day, onSelect = { selectedDay = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatPill(stringResource(R.string.calendar_income), MoneyFormatter.compact(expectedIncome, currency), Modifier.weight(1f))
                    StatPill(stringResource(R.string.calendar_outgoing), MoneyFormatter.compact(outgoing, currency), Modifier.weight(1f))
                    StatPill(stringResource(R.string.calendar_net), MoneyFormatter.compact(net, currency), Modifier.weight(1f))
                }
                Text(
                    day.format(DateTimeFormatter.ofPattern("dd MMM yyyy", Locale.getDefault())),
                    style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold
                )
                if (dayEvents.isEmpty()) {
                    Text(stringResource(R.string.calendar_no_events), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    dayEvents.forEach { event ->
                        EventRow(event, currency)
                    }
                }
            }
        }

        item {
            SectionCard(
                title = stringResource(R.string.planner_title),
                action = {
                    TextButton(onClick = { showPlanner = true }) { Text(stringResource(R.string.planner_apply)) }
                }
            ) {
                Text(stringResource(R.string.planner_desc), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            SectionCard(
                title = stringResource(R.string.goals_title),
                action = {
                    TextButton(onClick = { showNewGoal = true }) { Text(stringResource(R.string.add)) }
                }
            ) {
                Text(stringResource(R.string.goals_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.goals_pool, MoneyFormatter.format(savingsPool, currency)), style = MaterialTheme.typography.labelMedium)
                val allocated = Money.sum(goals.map { it.currentAmount })
                Text(stringResource(R.string.goals_allocated, MoneyFormatter.format(allocated, currency)), style = MaterialTheme.typography.labelMedium)
                if (goals.isEmpty()) {
                    Text(stringResource(R.string.goals_empty), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    goals.forEach { goal ->
                        GoalRow(
                            goal = goal,
                            currency = currency,
                            onFund = { goalToFund = goal; fundAmount = ""; fundError = null },
                            onDelete = { vm.deleteSavingsGoal(goal) }
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }

    if (showPlanner) {
        BudgetPlannerDialog(vm, onDismiss = { showPlanner = false })
    }

    if (showNewGoal) {
        var name by remember { mutableStateOf("") }
        var target by remember { mutableStateOf("") }
        var deadline by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewGoal = false },
            title = { Text(stringResource(R.string.goal_create)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.goal_name_label)) }, singleLine = true)
                    OutlinedTextField(
                        target, { target = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                        label = { Text(stringResource(R.string.goal_target_label, currency)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
                    )
                    OutlinedTextField(
                        deadline, { deadline = it },
                        label = { Text(stringResource(R.string.goal_deadline_label)) },
                        placeholder = { Text("yyyy-MM-dd") }, singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val amount = target.replace(',', '.').toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank() && amount > 0.0) {
                        val due = runCatching { LocalDate.parse(deadline.trim()) }.getOrNull()
                            ?.atStartOfDay(java.time.ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
                        vm.saveSavingsGoal(null, name, amount, due)
                        showNewGoal = false
                    }
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showNewGoal = false }) { Text(stringResource(R.string.cancel)) } }
        )
    }

    goalToFund?.let { goal ->
        AlertDialog(
            onDismissRequest = { goalToFund = null },
            title = { Text(goal.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.goals_pool, MoneyFormatter.format(savingsPool, currency)), style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        fundAmount, { fundAmount = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                        label = { Text(stringResource(R.string.goal_contribute_label) + " / " + stringResource(R.string.goal_withdraw_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true
                    )
                    fundError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    val value = fundAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
                    if (value == 0.0) {
                        fundError = context.getString(R.string.transactions_invalid_amount)
                    } else {
                        vm.contributeToGoal(goal, value) { ok ->
                            if (ok) goalToFund = null
                            else fundError = context.getString(R.string.goal_insufficient_pool)
                        }
                    }
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { goalToFund = null }) { Text(stringResource(R.string.cancel)) } }
        )
    }
}

@Composable
private fun CalendarGrid(
    month: YearMonth,
    totals: Map<LocalDate, Double>,
    selected: LocalDate,
    onSelect: (LocalDate) -> Unit
) {
    val firstOffset = month.atDay(1).dayOfWeek.value - 1
    val cells = (1 - firstOffset..month.lengthOfMonth() + (7 - ((firstOffset + month.lengthOfMonth()) % 7)) % 7)
        .map { offset -> month.atDay(1).plusDays((offset - 1).toLong()) }
    val weeks = cells.chunked(7)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(modifier = Modifier.fillMaxWidth()) {
            val weekdays = listOf("L", "M", "M", "J", "V", "S", "D")
            weekdays.forEach { label ->
                Text(label, modifier = Modifier.weight(1f), textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        weeks.forEach { week ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                week.forEach { date ->
                    val inMonth = YearMonth.from(date) == month
                    val net = totals[date] ?: 0.0
                    val isSelected = date == selected
                    val bg = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        inMonth && net > 0 -> Color(0xFF0E9F6E).copy(alpha = 0.12f)
                        inMonth && net < 0 -> MaterialTheme.colorScheme.error.copy(alpha = 0.10f)
                        else -> Color.Transparent
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bg)
                            .border(1.dp, if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable(enabled = inMonth) { onSelect(date) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            date.dayOfMonth.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isSelected) Color.White else if (inMonth) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                        if (inMonth && abs(net) > 0.0) {
                            Box(
                                Modifier.size(6.dp).clip(CircleShape)
                                    .background(if (isSelected) Color.White else if (net > 0) Color(0xFF0E9F6E) else MaterialTheme.colorScheme.error)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventRow(event: CashflowCalendar.Event, currency: String) {
    val color = when (event.kind) {
        CashflowCalendar.Kind.INCOME -> Color(0xFF0E9F6E)
        CashflowCalendar.Kind.RECURRING -> MaterialTheme.colorScheme.primary
        CashflowCalendar.Kind.EXPENSE -> MaterialTheme.colorScheme.error
        CashflowCalendar.Kind.DEBT_DUE -> Color(0xFFE8A317)
    }
    val kindLabel = when (event.kind) {
        CashflowCalendar.Kind.INCOME -> stringResource(R.string.calendar_kind_income)
        CashflowCalendar.Kind.RECURRING -> stringResource(R.string.calendar_kind_recurring)
        CashflowCalendar.Kind.EXPENSE -> stringResource(R.string.calendar_kind_expense)
        CashflowCalendar.Kind.DEBT_DUE -> stringResource(R.string.calendar_kind_debt)
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(event.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
            Text(
                "$kindLabel" + if (event.estimated) " · ${stringResource(R.string.calendar_estimated)}" else "",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            (if (event.signedAmount >= 0) "+" else "-") + MoneyFormatter.format(abs(event.signedAmount), currency),
            style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color
        )
    }
}

@Composable
private fun GoalRow(
    goal: SavingsGoalEntity,
    currency: String,
    onFund: () -> Unit,
    onDelete: () -> Unit
) {
    val remaining = (goal.targetAmount - goal.currentAmount).coerceAtLeast(0.0)
    val monthsLeft = goal.deadline?.let {
        val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate())
        if (days > 0) ceil(days / 30.0).toInt().coerceAtLeast(1) else 1
    }
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(goal.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            TextButton(onClick = onFund) { Text(stringResource(R.string.goal_contribute_label)) }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error) }
        }
        ProgressRow(
            label = "${MoneyFormatter.format(goal.currentAmount, currency)} / ${MoneyFormatter.format(goal.targetAmount, currency)}",
            value = goal.currentAmount, limit = goal.targetAmount, color = Color(0xFF0B8F68)
        )
        Text(
            if (remaining <= 0.0) stringResource(R.string.goal_reached)
            else stringResource(R.string.goal_remaining, MoneyFormatter.format(remaining, currency)) +
                (if (monthsLeft != null) " · " + stringResource(R.string.goal_monthly_needed, MoneyFormatter.format(Money.divide(remaining, monthsLeft.toDouble()), currency)) else ""),
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
