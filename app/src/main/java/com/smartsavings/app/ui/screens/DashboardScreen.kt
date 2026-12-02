package com.smartsavings.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.HeroCard
import com.smartsavings.app.ui.components.ProgressRow
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.ui.components.StatPill
import com.smartsavings.app.ui.components.categoryColor
import com.smartsavings.app.ui.components.categoryIcon
import com.smartsavings.app.util.FinanceTools
import com.smartsavings.app.util.HealthScore
import com.smartsavings.app.util.Insight
import com.smartsavings.app.util.MoneyFormatter
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    vm: SmartSavingsViewModel,
    modifier: Modifier = Modifier,
    onAddClick: () -> Unit,
    onCreditsClick: () -> Unit = {}
) {
    val summary by vm.dashboard.collectAsState()
    val settings by vm.settings.collectAsState()
    val debtSummary by vm.debtSummary.collectAsState()
    val insights by vm.insights.collectAsState()
    val forecast by vm.forecast.collectAsState()
    val safe by vm.safeToSpend.collectAsState()
    val emergency by vm.emergencyFund.collectAsState()
    val netWorth by vm.netWorth.collectAsState()
    val goalPlan by vm.goalPlan.collectAsState()
    val persona by vm.spendingPersona.collectAsState()
    val subscriptions by vm.subscriptions.collectAsState()
    val rollovers by vm.rollovers.collectAsState()
    val purchaseGoals by vm.purchaseGoals.collectAsState()
    val currency = settings?.currency ?: "MAD"
    val monthLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH))
    var search by remember { mutableStateOf("") }
    val filteredRecent = remember(summary.recentExpenses, search) {
        if (search.isBlank()) summary.recentExpenses
        else summary.recentExpenses.filter { e ->
            e.note.contains(search, true) || e.category.contains(search, true) || e.amount.toString().contains(search)
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp).animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.hello),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        monthLabel.replaceFirstChar { it.uppercase(Locale.FRENCH) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Handshake, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        item {
            HeroCard(
                title = stringResource(R.string.month_balance),
                value = MoneyFormatter.format(summary.balance, currency),
                subtitle = stringResource(R.string.income_vs_expenses, MoneyFormatter.compact(summary.monthIncome, currency), MoneyFormatter.compact(summary.monthExpenses, currency))
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatPill(stringResource(R.string.avg_per_day), MoneyFormatter.compact(summary.dailyAverage, currency), Modifier.weight(1f))
                StatPill(stringResource(R.string.projection), MoneyFormatter.compact(summary.projectedMonthEnd, currency), Modifier.weight(1f))
                StatPill(stringResource(R.string.forecast_30d), MoneyFormatter.compact(forecast, currency), Modifier.weight(1f))
                StatPill(stringResource(R.string.streak), "${summary.streak} 🔥", Modifier.weight(1f))
            }
        }
        item {
            SectionCard(stringResource(R.string.financial_health)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "${summary.healthScore}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            HealthScore.label(summary.healthScore),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            stringResource(R.string.health_score_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.smart_plan)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniBalance(stringResource(R.string.safe_to_spend_day), MoneyFormatter.compact(safe.daily, currency), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    MiniBalance(stringResource(R.string.net_worth), MoneyFormatter.compact(netWorth.total, currency), Color(0xFF0E9F6E), Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniBalance(stringResource(R.string.emergency_fund), "${String.format("%.1f", emergency.monthsCovered)}m", Color(0xFFE8A317), Modifier.weight(1f))
                    MiniBalance(stringResource(R.string.persona), persona, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                val goalText = if (goalPlan.monthsToGoal == Int.MAX_VALUE) stringResource(R.string.goal_adjust) else stringResource(R.string.goal_plan, MoneyFormatter.compact(goalPlan.monthlyNeeded, currency), goalPlan.monthsToGoal)
                Text(goalText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val rescuePlanNow = FinanceTools.rescuePlan(summary.savingsGoal, summary.savingsCurrent, summary.monthIncome, summary.monthExpenses, safe.daysLeft)
                if (!rescuePlanNow.onTrack) {
                    Text(
                        stringResource(R.string.rescue_plan_needed, MoneyFormatter.format(rescuePlanNow.deficit, currency)),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (subscriptions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.subscriptions_detected, subscriptions.joinToString { it.name }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (rollovers.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text(stringResource(R.string.rollover, rollovers.take(2).joinToString { "${it.category} ${MoneyFormatter.compact(it.unspent, currency)}" }), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.smart_tips)) {
                if (insights.isEmpty()) {
                    Text(
                        stringResource(R.string.alerts_here),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    insights.take(3).forEach { InsightRow(it) }
                }
            }
        }
        item {
            SectionCard(
                title = stringResource(R.string.credits),
                action = {
                    Row(
                        modifier = Modifier.clickable(onClick = onCreditsClick),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(stringResource(R.string.see), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniBalance(
                        label = stringResource(R.string.owed_to_me),
                        value = MoneyFormatter.compact(debtSummary.owedToMe, currency),
                        color = Color(0xFF1B9E77),
                        modifier = Modifier.weight(1f)
                    )
                    MiniBalance(
                        label = stringResource(R.string.i_owe),
                        value = MoneyFormatter.compact(debtSummary.iOwe, currency),
                        color = Color(0xFFD1495B),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (debtSummary.overdueCount > 0) {
                    Text(
                        stringResource(R.string.overdue_count, debtSummary.overdueCount),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.savings_goal)) {
                Text(
                    "${MoneyFormatter.format(summary.savingsCurrent, currency)} / ${MoneyFormatter.format(summary.savingsGoal, currency)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                ProgressRow(stringResource(R.string.progress), summary.savingsCurrent, summary.savingsGoal, MaterialTheme.colorScheme.primary)
                Text(
                    stringResource(R.string.percent_reached, (summary.savingsProgress * 100).toInt()),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            SectionCard(stringResource(R.string.purchase_goals)) {
                if (purchaseGoals.isEmpty()) {
                    Text(stringResource(R.string.no_purchase_goals), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    purchaseGoals.filter { !it.purchased }.take(3).forEach { g ->
                        Text("${g.name}: ${MoneyFormatter.compact(g.savedAmount, currency)} / ${MoneyFormatter.compact(g.targetAmount, currency)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        ProgressRow(stringResource(R.string.progress), g.savedAmount, g.targetAmount, MaterialTheme.colorScheme.tertiary)
                        Spacer(Modifier.height(4.dp))
                    }
                    val bought = purchaseGoals.count { it.purchased }
                    if (bought > 0) Text(stringResource(R.string.purchased_count, bought), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.budgets_by_category)) {
                if (summary.budgets.isEmpty()) {
                    Text(stringResource(R.string.no_budgets), color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    summary.budgets.forEach { b ->
                        val spent = summary.categorySpending[b.category] ?: 0.0
                        ProgressRow("${categoryIcon(b.category)} ${b.category}", spent, b.monthlyLimit, categoryColor(b.category))
                    }
                }
            }
        }
        item {
            SectionCard(stringResource(R.string.recent_expenses)) {
                OutlinedTextField(value = search, onValueChange = { search = it }, label = { Text("Rechercher (note, catégorie, montant)") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                Spacer(Modifier.height(8.dp))
                if (filteredRecent.isEmpty()) {
                    Text(stringResource(R.string.no_expenses_yet), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onAddClick) {
                        Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.add_expense))
                    }
                }
            }
        }
        items(filteredRecent, key = { it.id }) { e ->
            Row(
                modifier = Modifier
                    .animateItem()
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(categoryColor(e.category).copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(categoryIcon(e.category), style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(e.category, fontWeight = FontWeight.SemiBold)
                    if (e.note.isNotBlank()) {
                        Text(
                            e.note,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        "-${MoneyFormatter.format(e.amount, currency)}",
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        java.time.Instant.ofEpochMilli(e.date)
                            .atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                            .format(DateTimeFormatter.ofPattern("dd MMM", Locale.FRENCH)),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        item { Spacer(Modifier.height(20.dp)) }
    }
}

@Composable
private fun InsightRow(insight: Insight) {
    val tone = when (insight.tone) {
        "danger" -> MaterialTheme.colorScheme.error
        "warn" -> Color(0xFFF59E0B)
        "good" -> Color(0xFF10B981)
        else -> MaterialTheme.colorScheme.primary
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tone.copy(alpha = 0.08f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top
    ) {
        Text(insight.icon, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                insight.title,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = tone
            )
            Text(
                insight.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun MiniBalance(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}
