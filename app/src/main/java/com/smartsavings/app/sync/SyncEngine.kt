package com.smartsavings.app.sync

import android.content.Context
import com.smartsavings.app.data.SmartSavingsRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SyncOutcome(val direction: String, val message: String)

/**
 * Revision-based Drive sync.
 * - Higher revision wins.
 * - If both sides changed, the local snapshot is uploaded as a conflict copy
 *   before the remote version is restored, so no data is silently lost.
 * - Backups can be AES encrypted with a passphrase stored in encrypted prefs.
 */
class SyncEngine(
    private val repository: SmartSavingsRepository,
    private val drive: DriveService,
    private val context: Context
) {
    suspend fun sync(token: String): SyncOutcome {
        val state = repository.syncState()
        val remoteFile = drive.findFile(token, DriveAuth.BACKUP_FILE_NAME)
        if (remoteFile == null) {
            return push(token, state.revision + 1, null, "Première sauvegarde créée dans Google Drive.")
        }

        val remoteRaw = try {
            drive.download(token, remoteFile.id)
        } catch (e: DriveException) {
            if (e.message?.contains("404") == true) {
                return push(token, state.revision + 1, null, "Fichier Drive introuvable, nouvelle sauvegarde créée.")
            }
            throw e
        }
        val remotePlain = unwrap(remoteRaw)
        val remoteMeta = repository.metaFromJson(remotePlain)

        if (remoteMeta == null) {
            throw IllegalStateException("Le fichier Drive n'est pas une sauvegarde Smart Savings valide.")
        }

        return when {
            remoteMeta.revision > state.revision -> {
                if (state.dirty) {
                    push(
                        token = token,
                        revision = state.revision + 1,
                        fileId = null,
                        name = DriveAuth.CONFLICT_PREFIX + stamp(),
                        message = "Copie locale conservée dans Drive (conflit), version distante restaurée."
                    )
                }
                pull(token, remoteFile, remotePlain, remoteMeta.revision)
            }

            state.revision > remoteMeta.revision -> {
                push(token, state.revision + 1, remoteFile.id, "Modifications locales envoyées vers Google Drive.")
            }

            state.dirty -> {
                push(token, state.revision + 1, remoteFile.id, "Modifications locales envoyées vers Google Drive.")
            }

            else -> {
                repository.updateSyncState {
                    it.copy(
                        remoteFileId = remoteFile.id,
                        lastSyncedAt = System.currentTimeMillis(),
                        lastError = null,
                        lastResult = "Déjà à jour (révision ${state.revision})."
                    )
                }
                SyncOutcome("none", "Déjà à jour (révision ${state.revision}).")
            }
        }
    }

    suspend fun listHistory(token: String): List<DriveFile> =
        drive.listFiles(token, "name contains '${DriveAuth.HISTORY_PREFIX}' and trashed = false", 20)

    suspend fun testConnection(token: String): String {
        drive.listFiles(token, "trashed = false", 1)
        return "Connexion Google Drive OK."
    }

    suspend fun recreateBackup(token: String): SyncOutcome {
        val existing = drive.findFile(token, DriveAuth.BACKUP_FILE_NAME)
        // Create first: never delete the only good cloud copy before a replacement exists.
        repository.updateSyncState { it.copy(dirty = true) }
        val outcome = push(
            token = token,
            revision = repository.syncState().revision + 1,
            fileId = null,
            message = "Nouvelle sauvegarde créée sur Google Drive."
        )
        val replacement = drive.findFile(token, DriveAuth.BACKUP_FILE_NAME)
            ?: throw DriveException("La nouvelle sauvegarde a été envoyée mais reste introuvable dans Drive.")
        val verified = repository.metaFromJson(unwrap(drive.download(token, replacement.id)))
            ?: throw DriveException("La nouvelle sauvegarde n'a pas pu être vérifiée; l'ancienne copie est conservée.")
        if (verified.revision != repository.syncState().revision) {
            throw DriveException("La révision de la nouvelle sauvegarde ne correspond pas; ancienne copie conservée.")
        }
        if (existing != null && existing.id != replacement.id) {
            runCatching { drive.deleteFile(token, existing.id) }
        }
        return outcome.copy(message = "Sauvegarde recréée et vérifiée sur Google Drive.")
    }

    suspend fun restore(token: String, file: DriveFile): SyncOutcome {
        val plain = unwrap(drive.download(token, file.id))
        val meta = repository.metaFromJson(plain)
            ?: throw IllegalStateException("Sauvegarde illisible: ${file.name}")
        repository.importJson(plain)
        val mainId = drive.findFile(token, DriveAuth.BACKUP_FILE_NAME)?.id ?: file.id
        repository.updateSyncState {
            it.copy(
                revision = meta.revision,
                dirty = false,
                remoteFileId = mainId,
                lastSyncedAt = System.currentTimeMillis(),
                lastResult = "Restauré depuis ${file.name}"
            )
        }
        return SyncOutcome("pull", "Données restaurées depuis ${file.name}.")
    }

    private suspend fun push(
        token: String,
        revision: Long,
        fileId: String?,
        message: String,
        name: String = DriveAuth.BACKUP_FILE_NAME
    ): SyncOutcome {
        val state = repository.syncState()
        val now = System.currentTimeMillis()
        val raw = repository.exportJson(revision = revision, updatedAt = now, deviceId = state.deviceId)
        val payload = wrap(raw)
        val saved = if (fileId == null) {
            drive.createJsonFile(token, name, payload)
        } else {
            try {
                drive.updateJsonFile(token, fileId, payload)
            } catch (e: DriveException) {
                if (e.message?.contains("404") == true) {
                    drive.createJsonFile(token, name, payload)
                } else throw e
            }
        }

        repository.updateSyncState {
            it.copy(
                revision = revision,
                dirty = false,
                remoteFileId = saved.id,
                lastSyncedAt = now,
                lastError = null,
                lastResult = message
            )
        }

        if (name == DriveAuth.BACKUP_FILE_NAME) createHistorySnapshot(token, payload)
        return SyncOutcome("push", message)
    }

    private suspend fun pull(
        token: String,
        file: DriveFile,
        plain: String,
        revision: Long
    ): SyncOutcome {
        repository.importJson(plain)
        repository.updateSyncState {
            it.copy(
                revision = revision,
                dirty = false,
                remoteFileId = file.id,
                lastSyncedAt = System.currentTimeMillis(),
                lastError = null,
                lastResult = "Données reçues de Google Drive (révision $revision)."
            )
        }
        return SyncOutcome("pull", "Données synchronisées depuis Google Drive (révision $revision).")
    }

    private suspend fun createHistorySnapshot(token: String, payload: String) {
        runCatching {
            val name = DriveAuth.HISTORY_PREFIX + stamp() + ".json"
            drive.createJsonFile(token, name, payload)
            val snapshots = drive.listFiles(token, "name contains '${DriveAuth.HISTORY_PREFIX}' and trashed = false", 50)
            snapshots.drop(8).forEach { drive.deleteFile(token, it.id) }
        }
    }

    private suspend fun wrap(plain: String): String {
        if (!repository.syncState().encryptBackups) return plain
        val passphrase = SecureStore.passphrase(context)
            ?: throw IllegalStateException("Définissez une phrase secrète dans Réglages > Sécurité avant d'activer le chiffrement.")
        return CryptoUtils.encrypt(plain, passphrase)
    }

    private fun unwrap(raw: String): String {
        if (!CryptoUtils.isEncrypted(raw)) return raw
        val passphrase = SecureStore.passphrase(context)
            ?: throw IllegalStateException("Cette sauvegarde est chiffrée. Ajoutez la phrase secrète dans Réglages > Sécurité.")
        return CryptoUtils.decrypt(raw, passphrase)
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
}
