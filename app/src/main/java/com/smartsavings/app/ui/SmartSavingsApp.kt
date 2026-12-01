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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import com.smartsavings.app.R
import com.smartsavings.app.ui.screens.AddExpenseScreen
import com.smartsavings.app.ui.screens.DashboardScreen
import com.smartsavings.app.ui.screens.DebtsScreen
import com.smartsavings.app.ui.screens.InsightsScreen
import com.smartsavings.app.ui.screens.SettingsScreen
import com.smartsavings.app.ui.screens.WalletScreen

private data class Tab(val label: String, val icon: ImageVector)

@Composable
fun SmartSavingsApp(vm: SmartSavingsViewModel, initialTab: Int = 0) {
    val updateState = vm.updateState.collectAsState().value
    val updateBadge = updateState is com.smartsavings.app.ui.UpdateUiState.Available
    val tabs = listOf(
        Tab(stringResource(R.string.tab_home), Icons.Default.Home),
        Tab(stringResource(R.string.tab_add), Icons.Default.AddCircle),
        Tab(stringResource(R.string.tab_credits), Icons.Default.Handshake),
        Tab(stringResource(R.string.tab_wallet), Icons.Default.AccountBalanceWallet),
        Tab(stringResource(R.string.tab_insights), Icons.Default.AutoGraph),
        Tab(stringResource(R.string.tab_settings), Icons.Default.Settings)
    )
    var selected by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, tab ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = {
                            if (updateBadge && index == 5) {
                                androidx.compose.material3.BadgedBox(badge = { androidx.compose.material3.Badge() }) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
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
