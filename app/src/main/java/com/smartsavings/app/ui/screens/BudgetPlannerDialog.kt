package com.smartsavings.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.R
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.util.BudgetPlanner
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.SalaryCalculator
import kotlin.math.roundToInt

/** Editable 50/30/20 planner: drag one slider, the other two rebalance to 100%. */
@Composable
fun BudgetPlannerDialog(vm: SmartSavingsViewModel, onDismiss: () -> Unit) {
    val incomeSources by vm.income.collectAsState()
    val currency = vm.settings.collectAsState().value?.currency ?: "MAD"
    val monthlyIncome = SalaryCalculator.totalMonthly(incomeSources)
    var shares by remember { mutableStateOf(BudgetPlanner.Shares()) }
    val allocation = BudgetPlanner.allocate(monthlyIncome, shares)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.planner_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(stringResource(R.string.planner_desc), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.planner_split_note), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (monthlyIncome <= 0.0) {
                    Text(stringResource(R.string.planner_zero_income), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error)
                }
                PlannerSlider(stringResource(R.string.planner_needs_pct, shares.needs), shares.needs.toFloat(),
                    stringResource(R.string.planner_needs)) {
                    shares = BudgetPlanner.adjust(shares, BudgetPlanner.Bucket.NEEDS, it.roundToInt())
                }
                PlannerSlider(stringResource(R.string.planner_wants_pct, shares.wants), shares.wants.toFloat(),
                    stringResource(R.string.planner_wants)) {
                    shares = BudgetPlanner.adjust(shares, BudgetPlanner.Bucket.WANTS, it.roundToInt())
                }
                PlannerSlider(stringResource(R.string.planner_savings_pct, shares.savings), shares.savings.toFloat(),
                    stringResource(R.string.planner_savings)) {
                    shares = BudgetPlanner.adjust(shares, BudgetPlanner.Bucket.SAVINGS, it.roundToInt())
                }
                Text(
                    stringResource(
                        R.string.planner_preview,
                        MoneyFormatter.format(allocation.needs, currency),
                        MoneyFormatter.format(allocation.wants, currency),
                        MoneyFormatter.format(allocation.savings, currency)
                    ),
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold
                )
                Text(stringResource(R.string.planner_explanation), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton(onClick = { shares = BudgetPlanner.Shares() }) {
                    Text(stringResource(R.string.planner_reset))
                }
            }
        },
        confirmButton = {
            Button(
                enabled = monthlyIncome > 0.0,
                onClick = {
                    val limits = BudgetPlanner.suggestedCategoryBudgets(monthlyIncome, shares)
                    vm.applyBudgetPlan(limits)
                    onDismiss()
                }
            ) { Text(stringResource(R.string.planner_apply)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } }
    )
}

@Composable
private fun PlannerSlider(label: String, value: Float, caption: String, onValue: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium)
            Text(caption, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onValue, valueRange = 0f..100f, steps = 19,
            modifier = Modifier.fillMaxWidth().height(36.dp))
    }
}
