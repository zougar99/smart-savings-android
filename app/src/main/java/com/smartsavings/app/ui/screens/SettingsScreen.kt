package com.smartsavings.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.DriveSyncSection
import com.smartsavings.app.ui.components.SectionCard
import java.io.BufferedReader
import java.io.InputStreamReader

private val currencies = listOf("MAD", "EUR", "USD", "GBP", "CHF", "CAD", "AED")

@Composable
fun SettingsScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val settings by vm.settings.collectAsState()
    val dashboard by vm.dashboard.collectAsState()
    val expenses by vm.expenses.collectAsState()
    var exportStatus by remember { mutableStateOf<String?>(null) }
    var convAmount by remember { mutableStateOf("100") }
    var convTo by remember { mutableStateOf("EUR") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val text = BufferedReader(InputStreamReader(input)).readText()
                    vm.importJson(text)
                }
            }.onSuccess { exportStatus = "Import terminé." }
                .onFailure { exportStatus = "Import échoué : ${it.message}" }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            vm.exportJson { json ->
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }.onSuccess { exportStatus = "Export terminé." }
                    .onFailure { exportStatus = "Export échoué : ${it.message}" }
            }
        }
    }

    val csvExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) {
            vm.exportCsv { csv ->
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(csv.toByteArray()) }
                }.onSuccess { exportStatus = "CSV exporté." }
                    .onFailure { exportStatus = "CSV échoué : ${it.message}" }
            }
        }
    }

    val csvImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val text = BufferedReader(InputStreamReader(input)).readText()
                    vm.importCsv(text)
                }
            }.onSuccess { exportStatus = "CSV importé." }
                .onFailure { exportStatus = "CSV import échoué : ${it.message}" }
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    com.smartsavings.app.util.ReportUtils.writeMonthlyPdf(
                        context, out, dashboard, expenses, settings?.currency ?: "MAD"
                    )
                }
            }.onSuccess { exportStatus = "PDF exporté." }
                .onFailure { exportStatus = "PDF échoué : ${it.message}" }
        }
    }

    val smsPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.toggleSmsAuto(true)
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Column {
            Text("Réglages", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Personnalisez l'app et gardez vos données en sécurité.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard("Apparence") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("system" to "Système", "light" to "Clair", "dark" to "Sombre", "ocean" to "Ocean").forEach { (value, label) ->
                    FilterChip(
                        selected = settings?.appearance == value,
                        onClick = { vm.updateAppearance(value) },
                        label = { Text(label) },
                        leadingIcon = if (value == "dark") {
                            { Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
            }
        }

        SectionCard("Devise") {
            Text(
                "Tous les montants utilisent cette devise.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.take(4).forEach { code ->
                    FilterChip(
                        selected = settings?.currency == code,
                        onClick = { vm.setCurrency(code) },
                        label = { Text(code) }
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.drop(4).forEach { code ->
                    FilterChip(
                        selected = settings?.currency == code,
                        onClick = { vm.setCurrency(code) },
                        label = { Text(code) }
                    )
                }
            }
        }

        SectionCard("Multi-devises (conversion)") {
            val from = settings?.currency ?: "MAD"
            OutlinedTextField(value = convAmount, onValueChange = { convAmount = it }, label = { Text("Montant ($from)") }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.filter { it != from }.take(4).forEach { code ->
                    FilterChip(selected = convTo == code, onClick = { convTo = code }, label = { Text(code) })
                }
            }
            val amt = convAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
            val converted = com.smartsavings.app.util.CurrencyConverter.convert(amt, from, convTo)
            Text("≈ ${String.format("%.2f", converted)} $convTo", fontWeight = FontWeight.SemiBold)
            Text("Taux indicatifs statiques (offline).", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        DriveSyncSection(vm)

        SectionCard("Fonctions intelligentes") {
            SettingToggle(
                "Rappel quotidien",
                "Un rappel pour noter vos dépenses.",
                settings?.dailyReminderEnabled == true
            ) { vm.toggleReminders(it) }
            Divider()
            SettingToggle(
                "Alertes budget",
                "Prévenir quand un plafond approche.",
                settings?.budgetAlertsEnabled == true
            ) { vm.toggleBudgetAlerts(it) }
            Divider()
            SettingToggle(
                "Analyse SMS",
                "Détecter les dépenses dans les SMS bancaires.",
                settings?.smsAnalysisEnabled == true
            ) { vm.toggleSms(it) }
            Divider()
            SettingToggle(
                "Import SMS automatique",
                "Créer une dépense dès qu'un SMS bancaire arrive.",
                settings?.smsAutoImport == true
            ) { enabled ->
                when {
                    !enabled -> vm.toggleSmsAuto(false)
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) ==
                        PackageManager.PERMISSION_GRANTED -> vm.toggleSmsAuto(true)
                    else -> smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                }
            }
            Divider()
            SettingToggle(
                "Saisie vocale",
                "Dicter une dépense au lieu de la taper.",
                settings?.voiceInputEnabled != false
            ) { vm.toggleVoice(it) }
            Divider()
            SettingToggle(
                "Gamification",
                "Points, séries et badges de discipline.",
                settings?.gamificationEnabled != false
            ) { vm.toggleGamification(it) }
            Divider()
            SettingToggle(
                "Arrondi d'épargne",
                "Arrondir chaque dépense et épargner la différence.",
                settings?.roundUpSavings == true
            ) { vm.toggleRoundUp(it) }
        }

        SectionCard("Sécurité") {
            SettingToggle(
                "Verrouillage biométrique",
                "Demander l'empreinte à l'ouverture de l'app.",
                settings?.biometricLock == true
            ) { vm.toggleBiometric(it) }
            Text(
                "Les jetons Drive sont stockés dans un coffre chiffré Android (EncryptedSharedPreferences).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard("Sauvegarde & exports") {
            Text(
                "JSON (complet), CSV (dépenses), PDF (rapport mensuel).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportLauncher.launch("smart-savings-backup.json") }) { Text("Export JSON") }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) { Text("Import JSON") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { csvExportLauncher.launch("smart-savings-expenses.csv") }) { Text("Export CSV") }
                OutlinedButton(onClick = { csvImportLauncher.launch(arrayOf("text/*", "text/csv", "application/csv")) }) { Text("Import CSV") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pdfExportLauncher.launch("smart-savings-report.pdf") }) { Text("Export PDF") }
            }
            exportStatus?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        SectionCard("À propos") {
            Text("Smart Savings · version 2.0", fontWeight = FontWeight.SemiBold)
            Text(
                "Dépenses, revenus, budgets, épargne, crédits, récurrents, SMS, OCR et synchronisation Drive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                    .padding(12.dp)
            ) {
                Text(
                    "Astuce : la synchronisation Drive nécessite un projet Google Cloud avec l'API Drive activée et l'empreinte SHA-1 de signature de l'app.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Divider() = HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))

@Composable
private fun SettingToggle(
    label: String,
    description: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
