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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import androidx.core.content.ContextCompat
import androidx.compose.ui.res.stringResource
import com.smartsavings.app.R
import com.smartsavings.app.sync.SecureStore
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.UpdateUiState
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
    var showPinDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }
    val pinEnabled = remember(exportStatus) { SecureStore.pinEnabled(context) }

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

    val encryptedExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            vm.exportJson { json ->
                runCatching {
                    val pass = SecureStore.passphrase(context)
                    require(!pass.isNullOrBlank()) { "Définissez une passphrase de backup d'abord." }
                    val encrypted = com.smartsavings.app.sync.CryptoUtils.encrypt(json, pass)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(encrypted.toByteArray()) }
                }.onSuccess { exportStatus = "Export chiffré terminé." }
                    .onFailure { exportStatus = "Export chiffré échoué : ${it.message}" }
            }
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
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                stringResource(R.string.settings_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        SectionCard(stringResource(R.string.appearance)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "system" to stringResource(R.string.system),
                    "light" to stringResource(R.string.light),
                    "dark" to stringResource(R.string.dark),
                    "ocean" to stringResource(R.string.ocean)
                ).forEach { (value, label) ->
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

        SectionCard(stringResource(R.string.language)) {
            val currentLang = AppCompatDelegate.getApplicationLocales().toLanguageTags().ifBlank { "system" }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    "" to "System",
                    "en" to "English",
                    "fr" to "Français",
                    "ar-MA" to "العربية"
                ).forEach { (tag, label) ->
                    val selected = if (tag.isEmpty()) currentLang.isBlank() || currentLang == "system" else currentLang.startsWith(tag)
                    FilterChip(
                        selected = selected,
                        onClick = {
                            val locales = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
                            AppCompatDelegate.setApplicationLocales(locales)
                        },
                        label = { Text(label) }
                    )
                }
            }
        }

        SectionCard(stringResource(R.string.currency)) {
            Text(
                stringResource(R.string.currency_desc),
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

        SectionCard(stringResource(R.string.multi_currency)) {
            val from = settings?.currency ?: "MAD"
            OutlinedTextField(value = convAmount, onValueChange = { convAmount = it }, label = { Text(stringResource(R.string.amount_in, from)) }, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                currencies.filter { it != from }.take(4).forEach { code ->
                    FilterChip(selected = convTo == code, onClick = { convTo = code }, label = { Text(code) })
                }
            }
            val amt = convAmount.replace(',', '.').toDoubleOrNull() ?: 0.0
            val converted = com.smartsavings.app.util.CurrencyConverter.convert(amt, from, convTo)
            Text("≈ ${String.format("%.2f", converted)} $convTo", fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.rate_static), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        DriveSyncSection(vm)

        val updateState by vm.updateState.collectAsState()
        SectionCard(stringResource(R.string.github_update)) {
            val currentVersion = com.smartsavings.app.BuildConfig.VERSION_NAME
            Text(stringResource(R.string.installed_version, currentVersion), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(stringResource(R.string.update_check_desc), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when (val st = updateState) {
                is UpdateUiState.Idle -> Text(stringResource(R.string.update_auto_check), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                is UpdateUiState.Checking -> Text(stringResource(R.string.checking_update), style = MaterialTheme.typography.bodySmall)
                is UpdateUiState.UpToDate -> Text(stringResource(R.string.up_to_date, st.currentVersion), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                is UpdateUiState.Error -> Text("${stringResource(R.string.error)}: ${st.message}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                is UpdateUiState.Available -> {
                    Text(stringResource(R.string.update_available, st.release.versionName), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                    if (st.release.body.isNotBlank()) Text(st.release.body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            val started = vm.downloadUpdate(st.release)
                            exportStatus = if (started) context.getString(R.string.download_started) else context.getString(R.string.apk_not_found)
                        }, enabled = st.release.apkUrl != null) { Text(stringResource(R.string.download_install)) }
                        TextButton(onClick = { vm.dismissUpdate(st.release.versionName) }) { Text(stringResource(R.string.ignore_update)) }
                    }
                    if (st.release.apkUrl == null) {
                        Text(stringResource(R.string.no_apk_attached), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.checkForUpdate(manual = true) }) { Text(stringResource(R.string.check_now)) }
            }
        }

        SectionCard(stringResource(R.string.smart_features)) {
            SettingToggle(stringResource(R.string.daily_reminder), stringResource(R.string.daily_reminder_desc), settings?.dailyReminderEnabled == true) { vm.toggleReminders(it) }
            Divider()
            SettingToggle(stringResource(R.string.budget_alerts), stringResource(R.string.budget_alerts_desc), settings?.budgetAlertsEnabled == true) { vm.toggleBudgetAlerts(it) }
            Divider()
            SettingToggle(stringResource(R.string.sms_analysis), stringResource(R.string.sms_analysis_desc), settings?.smsAnalysisEnabled == true) { vm.toggleSms(it) }
            Divider()
            SettingToggle(stringResource(R.string.sms_auto), stringResource(R.string.sms_auto_desc), settings?.smsAutoImport == true) { enabled ->
                when {
                    !enabled -> vm.toggleSmsAuto(false)
                    ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED -> vm.toggleSmsAuto(true)
                    else -> smsPermissionLauncher.launch(Manifest.permission.RECEIVE_SMS)
                }
            }
            Divider()
            SettingToggle(stringResource(R.string.voice_input), stringResource(R.string.voice_input_desc), settings?.voiceInputEnabled != false) { vm.toggleVoice(it) }
            Divider()
            SettingToggle(stringResource(R.string.gamification), stringResource(R.string.gamification_desc), settings?.gamificationEnabled != false) { vm.toggleGamification(it) }
            Divider()
            SettingToggle(stringResource(R.string.roundup_savings), stringResource(R.string.roundup_savings_desc), settings?.roundUpSavings == true) { vm.toggleRoundUp(it) }
            Divider()
            OutlinedButton(onClick = {
                com.smartsavings.app.notifications.NotificationHelper.show(
                    context, 9999,
                    context.getString(R.string.notification_test_title),
                    context.getString(R.string.notification_test_body_rich)
                )
                exportStatus = context.getString(R.string.notification_test_sent)
            }) { Text(stringResource(R.string.test_notification)) }
        }

        SectionCard(stringResource(R.string.security)) {
            SettingToggle(stringResource(R.string.biometric_lock), stringResource(R.string.biometric_lock_desc), settings?.biometricLock == true) { vm.toggleBiometric(it) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_pin), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    Text(if (pinEnabled) stringResource(R.string.pin_active) else stringResource(R.string.pin_create_desc), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pinInput = ""; showPinDialog = true }) { Text(if (pinEnabled) stringResource(R.string.change) else stringResource(R.string.set_pin)) }
                    if (pinEnabled) TextButton(onClick = { SecureStore.clearPin(context); exportStatus = context.getString(R.string.pin_disabled) }) { Text(stringResource(R.string.off)) }
                }
            }
            Text(stringResource(R.string.security_note), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionCard(stringResource(R.string.backup_exports)) {
            Text(stringResource(R.string.backup_exports_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { exportLauncher.launch("smart-savings-backup.json") }) { Text(stringResource(R.string.export_json)) }
                OutlinedButton(onClick = { importLauncher.launch(arrayOf("application/json", "text/*")) }) { Text(stringResource(R.string.import_json)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { csvExportLauncher.launch("smart-savings-expenses.csv") }) { Text(stringResource(R.string.export_csv)) }
                OutlinedButton(onClick = { csvImportLauncher.launch(arrayOf("text/*", "text/csv", "application/csv")) }) { Text(stringResource(R.string.import_csv)) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pdfExportLauncher.launch("smart-savings-report.pdf") }) { Text(stringResource(R.string.export_pdf)) }
                OutlinedButton(onClick = { encryptedExportLauncher.launch("smart-savings-backup-encrypted.json") }) { Text(stringResource(R.string.export_encrypted)) }
            }
            exportStatus?.let {
                Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        SectionCard(stringResource(R.string.about)) {
            val ver = com.smartsavings.app.BuildConfig.VERSION_NAME
            Text("${stringResource(R.string.app_name)} — v$ver", fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.about_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                stringResource(R.string.about_credits, ver),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                    .padding(12.dp)
            ) {
                Text(stringResource(R.string.about_tip), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (showPinDialog) {
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(stringResource(R.string.app_pin)) },
            text = {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter(Char::isDigit).take(8) },
                    label = { Text(stringResource(R.string.pin_digits_hint)) },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (pinInput.length < 4) exportStatus = context.getString(R.string.pin_too_short)
                    else { SecureStore.setPin(context, pinInput); exportStatus = context.getString(R.string.pin_saved) }
                    showPinDialog = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text(stringResource(R.string.cancel)) } }
        )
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
