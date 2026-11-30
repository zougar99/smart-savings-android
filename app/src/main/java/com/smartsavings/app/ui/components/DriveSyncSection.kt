package com.smartsavings.app.ui.components

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.smartsavings.app.sync.DriveAuth
import com.smartsavings.app.sync.DriveFile
import com.smartsavings.app.sync.SecureStore
import com.smartsavings.app.ui.SmartSavingsViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val syncDateFormat = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.FRENCH)

/**
 * Google Drive backup card.
 *
 * The first authorization opens Google's consent sheet; afterwards the token is
 * cached in encrypted preferences and refreshes silently. Every backup is a full
 * JSON snapshot guarded by a revision number, and previous snapshots stay in
 * Drive history for point-in-time restore.
 */
@Composable
fun DriveSyncSection(vm: SmartSavingsViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by vm.syncState.collectAsState()

    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(SecureStore.token(context) != null) }
    var history by remember { mutableStateOf<List<DriveFile>>(emptyList()) }
    var showHistory by remember { mutableStateOf(false) }
    var showPassphrase by remember { mutableStateOf(false) }
    var passphrase by remember { mutableStateOf("") }
    var restoreTarget by remember { mutableStateOf<DriveFile?>(null) }

    suspend fun applyToken(token: String) {
        busy = true
        vm.syncNow(token).fold(
            onSuccess = { outcome ->
                status = outcome.message
                connected = true
            },
            onFailure = { error ->
                val message = error.message ?: "Erreur de synchronisation"
                status = message
                vm.recordSyncError(message)
                if (message.contains("expir", ignoreCase = true) || message.contains("401")) {
                    connected = false
                }
            }
        )
        busy = false
    }

    val authLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode != Activity.RESULT_OK) {
            status = "Connexion Google annulée."
            return@rememberLauncherForActivityResult
        }
        runCatching { DriveAuth.resultFromIntent(context, result.data) }
            .onSuccess { auth ->
                val token = auth.accessToken
                if (token.isNullOrBlank()) {
                    status = "Google n'a pas renvoyé de jeton d'accès."
                } else {
                    SecureStore.saveToken(context, token)
                    scope.launch { applyToken(token) }
                }
            }
            .onFailure { status = "Connexion Google échouée : ${it.message}" }
    }

    fun connect() {
        status = null
        busy = true
        runCatching { DriveAuth.authorize(context) }
            .onSuccess { task ->
                task.addOnSuccessListener { auth ->
                    val pending = auth.pendingIntent
                    if (auth.hasResolution() && pending != null) {
                        busy = false
                        authLauncher.launch(IntentSenderRequest.Builder(pending).build())
                    } else {
                        val token = auth.accessToken
                        if (token.isNullOrBlank()) {
                            busy = false
                            status = "Connexion impossible. Vérifiez que Google Play est à jour."
                        } else {
                            SecureStore.saveToken(context, token)
                            scope.launch { applyToken(token) }
                        }
                    }
                }.addOnFailureListener { error ->
                    busy = false
                    status = "Google : ${error.message}"
                }
            }
            .onFailure { error ->
                busy = false
                status = "Google indisponible : ${error.message}"
            }
    }

    fun syncNow() {
        if (busy) return
        scope.launch {
            busy = true
            val token = runCatching { DriveAuth.token(context) }.getOrNull()
            if (token == null) {
                busy = false
                status = "Autorisation Google requise."
                connect()
            } else {
                applyToken(token)
            }
        }
    }

    SectionCard("Google Drive") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (connected) Icons.Default.CloudDone else Icons.Default.CloudOff,
                contentDescription = null,
                tint = if (connected) Color(0xFF1B9E77) else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(28.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (connected) "Sauvegarde cloud active" else "Non connecté",
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    when {
                        state?.lastError != null -> state?.lastError ?: ""
                        state?.lastSyncedAt?.let { it > 0 } == true ->
                            "Dernière sync : ${syncDateFormat.format(Date(state!!.lastSyncedAt))} · rév. ${state?.revision}"
                        else -> "Connectez-vous pour sauvegarder vos données sur tous vos appareils."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (state?.lastError != null) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { syncNow() }, enabled = !busy, modifier = Modifier.weight(1f)) {
                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (connected) "Synchroniser" else "Connecter")
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        busy = true
                        val token = runCatching { DriveAuth.token(context) }.getOrNull()
                        if (token == null) {
                            status = "Autorisez Google Drive d'abord."
                        } else {
                            vm.driveHistory(token).fold(
                                onSuccess = { history = it; showHistory = true },
                                onFailure = { status = it.message }
                            )
                        }
                        busy = false
                    }
                },
                enabled = !busy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Historique")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = {
                scope.launch {
                    busy = true
                    val token = runCatching { DriveAuth.token(context) }.getOrNull()
                    if (token == null) status = "Autorisez Google Drive d'abord."
                    else vm.testDriveConnection(token).fold(onSuccess = { status = it }, onFailure = { status = it.message })
                    busy = false
                }
            }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Test") }
            OutlinedButton(onClick = { SecureStore.clearToken(context); connected = false; connect() }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Re-auth") }
            OutlinedButton(onClick = {
                scope.launch {
                    busy = true
                    val token = runCatching { DriveAuth.token(context) }.getOrNull()
                    if (token == null) status = "Autorisez Google Drive d'abord."
                    else vm.recreateDriveBackup(token).fold(onSuccess = { status = it.message; connected = true }, onFailure = { status = it.message })
                    busy = false
                }
            }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Recréer") }
        }

        Text(
            "Sauvegarde automatique",
            style = MaterialTheme.typography.bodyMedium
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Toutes les 12 heures", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Nécessite une connexion ; les modifications sont fusionnées par révision.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            androidx.compose.material3.Switch(
                checked = state?.autoSync == true,
                onCheckedChange = { vm.setAutoSync(it) }
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Chiffrer les sauvegardes", style = MaterialTheme.typography.labelLarge)
                Text(
                    if (vm.hasBackupPassphrase()) "Phrase secrète configurée (AES)."
                    else "AES-256 avec une phrase secrète locale.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            androidx.compose.material3.Switch(
                checked = state?.encryptBackups == true,
                onCheckedChange = { enabled ->
                    when {
                        enabled && !vm.hasBackupPassphrase() -> showPassphrase = true
                        enabled -> vm.setEncryptBackups(true)
                        else -> vm.clearBackupPassphrase()
                    }
                }
            )
        }

        if (state?.lastResult != null && state?.lastError == null) {
            Text(
                state?.lastResult ?: "",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (status != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(status ?: "", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (connected) {
            TextButton(
                onClick = {
                    SecureStore.clearToken(context)
                    connected = false
                    status = "Déconnecté de Google Drive."
                }
            ) {
                Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Déconnecter")
            }
        }
    }

    if (showPassphrase) {
        AlertDialog(
            onDismissRequest = { showPassphrase = false },
            title = { Text("Phrase secrète de sauvegarde") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Elle chiffre vos sauvegardes Drive. Notez-la : sans elle, les sauvegardes sont irrécupérables.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text("Phrase secrète") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.saveBackupPassphrase(passphrase)
                        showPassphrase = false
                        passphrase = ""
                    },
                    enabled = passphrase.length >= 6
                ) { Text("Activer") }
            },
            dismissButton = {
                TextButton(onClick = { showPassphrase = false }) { Text("Annuler") }
            }
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text("Historique Drive") },
            text = {
                if (history.isEmpty()) {
                    Text("Aucune sauvegarde dans l'historique pour l'instant.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        history.forEach { file ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.History,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(8.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(file.name, style = MaterialTheme.typography.labelLarge)
                                    Text(
                                        file.modifiedTime ?: "",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { restoreTarget = file }) {
                                    Icon(Icons.Default.Restore, contentDescription = "Restaurer", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text("Fermer") }
            }
        )
    }

    restoreTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { restoreTarget = null },
            title = { Text("Restaurer cette sauvegarde ?") },
            text = {
                Text(
                    "Les données actuelles seront remplacées par « ${file.name} ». " +
                        "Une copie locale récente reste envoyée vers Drive lors de la prochaine synchronisation.",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val target = file
                        restoreTarget = null
                        scope.launch {
                            busy = true
                            val token = runCatching { DriveAuth.token(context) }.getOrNull()
                            if (token == null) {
                                status = "Autorisation Google requise."
                            } else {
                                vm.restoreFromDrive(token, target).fold(
                                    onSuccess = { status = it.message; showHistory = false },
                                    onFailure = { status = it.message }
                                )
                            }
                            busy = false
                        }
                    }
                ) { Text("Restaurer") }
            },
            dismissButton = {
                TextButton(onClick = { restoreTarget = null }) { Text("Annuler") }
            }
        )
    }
}
