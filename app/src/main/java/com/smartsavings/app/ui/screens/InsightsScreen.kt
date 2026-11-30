package com.smartsavings.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.util.Gamification

@Composable
fun InsightsScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier) {
    val insights by vm.insights.collectAsState()
    val settings by vm.settings.collectAsState()
    val dashboard by vm.dashboard.collectAsState()

    LazyColumn(modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Spacer(Modifier.height(8.dp)) }
        item { SectionCard("Prédictions & alertes intelligentes") { Text("Analyse locale, sans serveur. Basée sur vos revenus, budgets et rythme de dépenses.") } }
        items(insights) { i ->
            SectionCard {
                Text("${i.icon} ${i.title}", fontWeight = FontWeight.SemiBold)
                Text(i.message, style = MaterialTheme.typography.bodyMedium)
            }
        }
        item {
            SectionCard("Gamification") {
                Text("Points: ${dashboard.totalPoints} · Série: ${dashboard.streak} jours", fontWeight = FontWeight.Medium)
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
