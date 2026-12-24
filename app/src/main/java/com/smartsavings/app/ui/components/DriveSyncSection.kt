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

private val syncDateFormat = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.getDefault())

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
                val message = error.message ?: context.getString(R.string.drive_error_generic)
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
            status = context.getString(R.string.drive_cancelled)
            return@rememberLauncherForActivityResult
        }
        runCatching { DriveAuth.resultFromIntent(context, result.data) }
            .onSuccess { auth ->
                val token = auth.accessToken
                if (token.isNullOrBlank()) {
                    status = context.getString(R.string.drive_no_token)
                } else {
                    SecureStore.saveToken(context, token)
                    scope.launch { applyToken(token) }
                }
            }
            .onFailure { status = context.getString(R.string.drive_signin_failed, it.message.orEmpty()) }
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
                            status = context.getString(R.string.drive_play_services)
                        } else {
                            SecureStore.saveToken(context, token)
                            scope.launch { applyToken(token) }
                        }
                    }
                }.addOnFailureListener { error ->
                    busy = false
                    status = context.getString(R.string.drive_google_error, error.message.orEmpty())
                }
            }
            .onFailure { error ->
                busy = false
                status = context.getString(R.string.drive_google_unavailable, error.message.orEmpty())
            }
    }

    fun syncNow() {
        if (busy) return
        scope.launch {
            busy = true
            val token = runCatching { DriveAuth.token(context) }.getOrNull()
            if (token == null) {
                busy = false
                status = context.getString(R.string.drive_auth_required)
                connect()
            } else {
                applyToken(token)
            }
        }
    }

    SectionCard(context.getString(R.string.drive_title)) {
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
                    if (connected) context.getString(R.string.drive_connected) else context.getString(R.string.drive_disconnected),
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    when {
                        state?.lastError != null -> state?.lastError ?: ""
                        state?.lastSyncedAt?.let { it > 0 } == true ->
                            context.getString(R.string.drive_last_sync, syncDateFormat.format(Date(state!!.lastSyncedAt)), state?.revision ?: 0L)
                        else -> context.getString(R.string.drive_connect_hint)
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
                Text(context.getString(if (connected) R.string.drive_sync else R.string.drive_connect))
            }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        busy = true
                        val token = runCatching { DriveAuth.token(context) }.getOrNull()
                        if (token == null) {
                            status = context.getString(R.string.drive_auth_first)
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
                Text(context.getString(R.string.drive_history_btn))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = {
                scope.launch {
                    busy = true
                    val token = runCatching { DriveAuth.token(context) }.getOrNull()
                    if (token == null) status = context.getString(R.string.drive_auth_first)
                    else vm.testDriveConnection(token).fold(onSuccess = { status = it }, onFailure = { status = it.message })
                    busy = false
                }
            }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(context.getString(R.string.drive_test)) }
            OutlinedButton(onClick = { SecureStore.clearToken(context); connected = false; connect() }, enabled = !busy, modifier = Modifier.weight(1f)) { Text("Re-auth") }
            OutlinedButton(onClick = {
                scope.launch {
                    busy = true
                    val token = runCatching { DriveAuth.token(context) }.getOrNull()
                    if (token == null) status = context.getString(R.string.drive_auth_first)
                    else vm.recreateDriveBackup(token).fold(onSuccess = { status = it.message; connected = true }, onFailure = { status = it.message })
                    busy = false
                }
            }, enabled = !busy, modifier = Modifier.weight(1f)) { Text(context.getString(R.string.drive_recreate)) }
        }

        Text(
            context.getString(R.string.drive_auto_backup),
            style = MaterialTheme.typography.bodyMedium
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(context.getString(R.string.drive_every_12h), style = MaterialTheme.typography.labelLarge)
                Text(
                    context.getString(R.string.drive_auto_desc),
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
                Text(context.getString(R.string.drive_encrypt), style = MaterialTheme.typography.labelLarge)
                Text(
                    if (vm.hasBackupPassphrase()) context.getString(R.string.drive_passphrase_set)
                    else context.getString(R.string.drive_passphrase_desc),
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
                    status = context.getString(R.string.drive_disconnected_status)
                }
            ) {
                Icon(Icons.Default.CloudOff, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(context.getString(R.string.drive_disconnect))
            }
        }
    }

    if (showPassphrase) {
        AlertDialog(
            onDismissRequest = { showPassphrase = false },
            title = { Text(context.getString(R.string.drive_passphrase_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        context.getString(R.string.drive_passphrase_warn),
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = { passphrase = it },
                        label = { Text(context.getString(R.string.drive_passphrase_label)) },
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
                ) { Text(context.getString(R.string.drive_enable)) }
            },
            dismissButton = {
                TextButton(onClick = { showPassphrase = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            title = { Text(context.getString(R.string.drive_history_title)) },
            text = {
                if (history.isEmpty()) {
                    Text(context.getString(R.string.drive_history_empty))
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
                                    Icon(Icons.Default.Restore, contentDescription = context.getString(R.string.drive_restore), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistory = false }) { Text(stringResource(R.string.close)) }
            }
        )
    }

    restoreTarget?.let { file ->
        AlertDialog(
            onDismissRequest = { restoreTarget = null },
            title = { Text(context.getString(R.string.drive_restore_title)) },
            text = {
                Text(
                    context.getString(R.string.drive_restore_body, file.name),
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
                                status = context.getString(R.string.drive_auth_required)
                            } else {
                                vm.restoreFromDrive(token, target).fold(
                                    onSuccess = { status = it.message; showHistory = false },
                                    onFailure = { status = it.message }
                                )
                            }
                            busy = false
                        }
                    }
                ) { Text(context.getString(R.string.drive_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { restoreTarget = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
}
