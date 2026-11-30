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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.HeroCard
import com.smartsavings.app.ui.components.ProgressRow
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.ui.components.StatPill
import com.smartsavings.app.ui.components.categoryColor
import com.smartsavings.app.ui.components.categoryIcon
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
    val currency = settings?.currency ?: "MAD"
    val monthLabel = LocalDate.now().format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.FRENCH))

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { Spacer(Modifier.height(8.dp)) }
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "Bonjour 👋",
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
                title = "Solde du mois",
                value = MoneyFormatter.format(summary.balance, currency),
                subtitle = "Revenus ${MoneyFormatter.compact(summary.monthIncome, currency)} · Dépenses ${MoneyFormatter.compact(summary.monthExpenses, currency)}"
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                StatPill("Moy./jour", MoneyFormatter.compact(summary.dailyAverage, currency), Modifier.weight(1f))
                StatPill("Projection", MoneyFormatter.compact(summary.projectedMonthEnd, currency), Modifier.weight(1f))
                StatPill("Prévision 30j", MoneyFormatter.compact(forecast, currency), Modifier.weight(1f))
                StatPill("Streak", "${summary.streak} 🔥", Modifier.weight(1f))
            }
        }
        item {
            SectionCard("Santé financière") {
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
                            "Score global de vos finances — basé sur l'épargne, les dettes, les budgets et la régularité.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item {
            SectionCard("Plan intelligent") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniBalance("Safe-to-spend/j", MoneyFormatter.compact(safe.daily, currency), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    MiniBalance("Net worth", MoneyFormatter.compact(netWorth.total, currency), Color(0xFF0E9F6E), Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MiniBalance("Fonds urgence", "${String.format("%.1f", emergency.monthsCovered)} mois", Color(0xFFE8A317), Modifier.weight(1f))
                    MiniBalance("Persona", persona, MaterialTheme.colorScheme.tertiary, Modifier.weight(1f))
                }
                Spacer(Modifier.height(8.dp))
                val goalText = if (goalPlan.monthsToGoal == Int.MAX_VALUE) "Objectif: ajuster budget" else "Objectif: ${MoneyFormatter.compact(goalPlan.monthlyNeeded, currency)}/mois · ~${goalPlan.monthsToGoal} mois"
                Text(goalText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (subscriptions.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text("Abonnements détectés: " + subscriptions.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (rollovers.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Rollover: " + rollovers.take(2).joinToString { "${it.category} ${MoneyFormatter.compact(it.unspent, currency)}" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            SectionCard("Conseils intelligents") {
                if (insights.isEmpty()) {
                    Text(
                        "Vos alertes personnalisées apparaîtront ici.",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    insights.take(3).forEach { InsightRow(it) }
                }
            }
        }
        item {
            SectionCard(
                title = "Crédits",
                action = {
                    Row(
                        modifier = Modifier.clickable(onClick = onCreditsClick),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Voir", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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
                        label = "On me doit",
                        value = MoneyFormatter.compact(debtSummary.owedToMe, currency),
                        color = Color(0xFF1B9E77),
                        modifier = Modifier.weight(1f)
                    )
                    MiniBalance(
                        label = "Je dois",
                        value = MoneyFormatter.compact(debtSummary.iOwe, currency),
                        color = Color(0xFFD1495B),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (debtSummary.overdueCount > 0) {
                    Text(
                        "⚠️ ${debtSummary.overdueCount} échéance(s) en retard",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        item {
            SectionCard("Objectif d'épargne") {
                Text(
                    "${MoneyFormatter.format(summary.savingsCurrent, currency)} / ${MoneyFormatter.format(summary.savingsGoal, currency)}",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                ProgressRow("Progression", summary.savingsCurrent, summary.savingsGoal, MaterialTheme.colorScheme.primary)
                Text(
                    "${(summary.savingsProgress * 100).toInt()} % atteint",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        item {
            SectionCard("Budgets par catégorie") {
                if (summary.budgets.isEmpty()) {
                    Text("Aucun budget défini. Ajoutez-en dans Portefeuille.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    summary.budgets.forEach { b ->
                        val spent = summary.categorySpending[b.category] ?: 0.0
                        ProgressRow("${categoryIcon(b.category)} ${b.category}", spent, b.monthlyLimit, categoryColor(b.category))
                    }
                }
            }
        }
        item {
            SectionCard("Dépenses récentes") {
                if (summary.recentExpenses.isEmpty()) {
                    Text("Aucune dépense pour l'instant.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = onAddClick) {
                        Icon(Icons.Default.AddCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ajouter une dépense")
                    }
                }
            }
        }
        items(summary.recentExpenses) { e ->
            Row(
                modifier = Modifier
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
