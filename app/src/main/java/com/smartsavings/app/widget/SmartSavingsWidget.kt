package com.smartsavings.app.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.smartsavings.app.data.SmartSavingsDatabase
import com.smartsavings.app.util.DateUtils
import com.smartsavings.app.util.MoneyFormatter
import com.smartsavings.app.util.SalaryCalculator
import kotlinx.coroutines.flow.first

class SmartSavingsWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val dao = SmartSavingsDatabase.get(context).dao()
        val settings = dao.observeSettings().first() ?: com.smartsavings.app.data.AppSettingsEntity()
        val expenses = dao.observeExpenses().first()
        val income = dao.observeIncomeSources().first()
        val start = DateUtils.startOfMonth()
        val end = DateUtils.startOfNextMonth()
        val spent = expenses.filter { it.date in start until end }.sumOf { it.amount }
        val monthlyIncome = SalaryCalculator.totalMonthly(income)
        val balance = monthlyIncome - spent

        provideContent {
            GlanceTheme {
                WidgetContent(balance, settings.savingsCurrent, settings.savingsGoal, settings.currency)
            }
        }
    }
}

@Composable
private fun WidgetContent(balance: Double, savings: Double, goal: Double, currency: String) {
    Column(
        modifier = GlanceModifier.fillMaxSize().background(GlanceTheme.colors.primaryContainer).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalAlignment = Alignment.Start
    ) {
        Text("Smart Savings", style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontWeight = FontWeight.Bold, fontSize = 14.sp))
        Spacer(GlanceModifier.height(8.dp))
        Text("Solde: ${MoneyFormatter.compact(balance, currency)}", style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 16.sp, fontWeight = FontWeight.Medium))
        Spacer(GlanceModifier.height(4.dp))
        val pct = if (goal > 0) ((savings / goal) * 100).toInt().coerceIn(0, 100) else 0
        Text("Épargne: $pct% (${MoneyFormatter.compact(savings, currency)})", style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 13.sp))
    }
}

class SmartSavingsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SmartSavingsWidget()
}
