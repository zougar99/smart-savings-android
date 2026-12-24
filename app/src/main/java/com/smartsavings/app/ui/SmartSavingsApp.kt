package com.smartsavings.app.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.AutoGraph
import androidx.compose.material.icons.filled.CalendarMonth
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
import androidx.compose.runtime.mutableStateOf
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
import com.smartsavings.app.ui.screens.PlanningScreen
import com.smartsavings.app.ui.screens.SettingsScreen
import com.smartsavings.app.ui.screens.TransactionsScreen
import com.smartsavings.app.ui.screens.WalletScreen

private data class Tab(val label: String, val icon: ImageVector)

@Composable
fun SmartSavingsApp(vm: SmartSavingsViewModel, initialTab: Int = 0) {
    val tabs = listOf(
        Tab(stringResource(R.string.tab_home), Icons.Default.Home),
        Tab(stringResource(R.string.tab_add), Icons.Default.AddCircle),
        Tab(stringResource(R.string.tab_credits), Icons.Default.Handshake),
        Tab(stringResource(R.string.tab_wallet), Icons.Default.AccountBalanceWallet),
        Tab(stringResource(R.string.tab_planning), Icons.Default.CalendarMonth),
        Tab(stringResource(R.string.tab_insights), Icons.Default.AutoGraph),
        Tab(stringResource(R.string.tab_settings), Icons.Default.Settings)
    )
    var selected by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    var showTransactions by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    var onboardingDone by rememberSaveable { mutableStateOf(isOnboardingDone(context)) }

    if (!onboardingDone) {
        OnboardingFlow(onFinished = { onboardingDone = true })
        return
    }

    Scaffold(
        bottomBar = {
            if (!showTransactions) {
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
        }
    ) { padding ->
        if (showTransactions) {
            TransactionsScreen(vm, Modifier.padding(padding), onBack = { showTransactions = false })
        } else {
            when (selected) {
                0 -> DashboardScreen(
                    vm,
                    Modifier.padding(padding),
                    onAddClick = { selected = 1 },
                    onCreditsClick = { selected = 2 },
                    onTransactionsClick = { showTransactions = true },
                    onPlanningClick = { selected = 4 }
                )
                1 -> AddExpenseScreen(vm, Modifier.padding(padding), onSaved = { selected = 0 })
                2 -> DebtsScreen(vm, Modifier.padding(padding))
                3 -> WalletScreen(vm, Modifier.padding(padding))
                4 -> PlanningScreen(vm, Modifier.padding(padding))
                5 -> InsightsScreen(vm, Modifier.padding(padding))
                6 -> SettingsScreen(vm, Modifier.padding(padding))
            }
        }
    }
}
