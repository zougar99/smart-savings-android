package com.smartsavings.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.SectionCard
import com.smartsavings.app.util.ExpenseCategorizer
import com.smartsavings.app.util.OcrHelper
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun AddExpenseScreen(vm: SmartSavingsViewModel, modifier: Modifier = Modifier, onSaved: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by vm.settings.collectAsState()
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Food") }
    var smsText by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("manual") }
    var ocrBusy by remember { mutableStateOf(false) }
    var ocrHint by remember { mutableStateOf<String?>(null) }

    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
        if (spoken.isNotBlank()) {
            note = if (note.isBlank()) spoken else "$note $spoken"
            category = vm.suggestCategory(note)
            source = "voice"
            val amountMatch = Regex("""(\d+(?:[.,]\d+)?)""").find(spoken)
            if (amountMatch != null && amount.isBlank()) amount = amountMatch.groupValues[1].replace(',', '.')
        }
    }

    val launchVoice: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "fr-MA")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Dites le montant et la dépense")
        }
        voiceLauncher.launch(intent)
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) launchVoice()
    }

    // Real on-device OCR: ML Kit reads the receipt, OcrHelper extracts amount/merchant/category.
    val ocrLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()) { bitmap ->
        if (bitmap == null) return@rememberLauncherForActivityResult
        ocrBusy = true
        ocrHint = null
        scope.launch {
            val scan = runCatching { OcrHelper.scan(bitmap) }.getOrNull()
            ocrBusy = false
            if (scan == null) {
                ocrHint = "Lecture impossible, réessayez avec plus de lumière."
                return@launch
            }
            scan.amount?.let { amount = formatAmount(it) }
            if (!scan.merchant.isNullOrBlank()) note = scan.merchant
            if (note.isBlank()) note = "Reçu scanné"
            category = scan.category
            source = "ocr"
            ocrHint = if (scan.amount != null) {
                "Reçu lu · confiance ${(scan.confidence * 100).toInt()} %"
            } else {
                "Aucun montant détecté, vérifiez la saisie."
            }
        }
    }

    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) ocrLauncher.launch(null)
    }

    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        SectionCard("Nouvelle dépense") {
            OutlinedTextField(
                value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == '.' || c == ',' } },
                label = { Text("Montant (MAD)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
            OutlinedTextField(
                value = note, onValueChange = {
                    note = it
                    if (it.length >= 3) category = vm.suggestCategory(it)
                },
                label = { Text("Note / marchand") }, modifier = Modifier.fillMaxWidth()
            )
            Text("Catégorie")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ExpenseCategorizer.categories.forEach { c ->
                    FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) })
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (settings?.voiceInputEnabled != false) {
                    OutlinedButton(onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) launchVoice() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
                    }) { Text("🎙️ Voix") }
                }
                OutlinedButton(
                    enabled = !ocrBusy,
                    onClick = {
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) ocrLauncher.launch(null)
                        else cameraPermission.launch(Manifest.permission.CAMERA)
                    }
                ) {
                    if (ocrBusy) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Lecture…")
                    } else {
                        Text("📷 Scanner un reçu")
                    }
                }
            }
            ocrHint?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Button(
                onClick = {
                    val value = amount.replace(',', '.').toDoubleOrNull() ?: return@Button
                    vm.addExpense(value, category, note.trim(), source)
                    amount = ""; note = ""; category = "Food"; source = "manual"; smsText = ""; ocrHint = null
                    onSaved()
                },
                enabled = amount.replace(',', '.').toDoubleOrNull()?.let { it > 0 } == true,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Enregistrer la dépense") }
        }

        SectionCard("Analyse SMS bancaire") {
            OutlinedTextField(
                value = smsText, onValueChange = { smsText = it },
                label = { Text("Collez le SMS bancaire ici") }, modifier = Modifier.fillMaxWidth(), minLines = 3
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    val parsed = vm.parseSms(smsText)
                    parsed.amount?.let { amount = formatAmount(it) }
                    parsed.merchant?.let { note = it }
                    category = parsed.category
                    source = "sms"
                }) { Text("Analyser SMS") }
            }
            Text(
                "Astuce: collez un SMS reçu de votre banque, l'app extrait montant, marchand et catégorie.",
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(Modifier.height(20.dp))
    }
}

private fun formatAmount(value: Double): String =
    if (value % 1.0 == 0.0) value.toLong().toString() else String.format(Locale.US, "%.2f", value)
