package com.smartsavings.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.Handshake
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.smartsavings.app.ui.screens.AddExpenseScreen
import com.smartsavings.app.ui.screens.DashboardScreen
import com.smartsavings.app.ui.screens.DebtsScreen
import com.smartsavings.app.ui.screens.InsightsScreen
import com.smartsavings.app.ui.screens.SettingsScreen
import com.smartsavings.app.ui.screens.WalletScreen

private data class Tab(val label: String, val icon: ImageVector)

@Composable
fun SmartSavingsApp(vm: SmartSavingsViewModel, initialTab: Int = 0) {
    val tabs = listOf(
        Tab("Accueil", Icons.Default.Home),
        Tab("Ajouter", Icons.Default.AddCircle),
        Tab("Crédits", Icons.Default.Handshake),
        Tab("Portefeuille", Icons.Default.AccountBalanceWallet),
        Tab("Insights", Icons.Default.AutoGraph),
        Tab("Réglages", Icons.Default.Settings)
    )
    var selected by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) }
                    )
                }
            }
        }
    ) { padding ->
        when (selected) {
            0 -> DashboardScreen(
                vm,
                Modifier.padding(padding),
                onAddClick = { selected = 1 },
                onCreditsClick = { selected = 2 }
            )
            1 -> AddExpenseScreen(vm, Modifier.padding(padding), onSaved = { selected = 0 })
            2 -> DebtsScreen(vm, Modifier.padding(padding))
            3 -> WalletScreen(vm, Modifier.padding(padding))
            4 -> InsightsScreen(vm, Modifier.padding(padding))
            5 -> SettingsScreen(vm, Modifier.padding(padding))
        }
    }
}
