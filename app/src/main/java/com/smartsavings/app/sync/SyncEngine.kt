package com.smartsavings.app.sync

import android.content.Context
import com.smartsavings.app.R
import com.smartsavings.app.data.SmartSavingsRepository
import com.smartsavings.app.util.AppStrings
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
            return push(token, state.revision + 1, null, AppStrings.get(R.string.sync_first))
        }

        val remoteRaw = try {
            drive.download(token, remoteFile.id)
        } catch (e: DriveException) {
            if (e.message?.contains("404") == true) {
                return push(token, state.revision + 1, null, AppStrings.get(R.string.sync_recreated_file))
            }
            throw e
        }
        val remotePlain = unwrap(remoteRaw)
        val remoteMeta = repository.metaFromJson(remotePlain)

        if (remoteMeta == null) {
            throw IllegalStateException(AppStrings.get(R.string.sync_invalid_file))
        }

        return when {
            remoteMeta.revision > state.revision -> {
                if (state.dirty) {
                    push(
                        token = token,
                        revision = state.revision + 1,
                        fileId = null,
                        name = DriveAuth.CONFLICT_PREFIX + stamp(),
                        message = AppStrings.get(R.string.sync_conflict)
                    )
                }
                pull(token, remoteFile, remotePlain, remoteMeta.revision)
            }

            state.revision > remoteMeta.revision -> {
                push(token, state.revision + 1, remoteFile.id, AppStrings.get(R.string.sync_push))
            }

            state.dirty -> {
                push(token, state.revision + 1, remoteFile.id, AppStrings.get(R.string.sync_push))
            }

            else -> {
                repository.updateSyncState {
                    it.copy(
                        remoteFileId = remoteFile.id,
                        lastSyncedAt = System.currentTimeMillis(),
                        lastError = null,
                        lastResult = AppStrings.get(R.string.sync_up_to_date, state.revision)
                    )
                }
                SyncOutcome("none", AppStrings.get(R.string.sync_up_to_date, state.revision))
            }
        }
    }

    suspend fun listHistory(token: String): List<DriveFile> =
        drive.listFiles(token, "name contains '${DriveAuth.HISTORY_PREFIX}' and trashed = false", 20)

    suspend fun testConnection(token: String): String {
        drive.listFiles(token, "trashed = false", 1)
        return AppStrings.get(R.string.sync_test_ok)
    }

    suspend fun recreateBackup(token: String): SyncOutcome {
        val existing = drive.findFile(token, DriveAuth.BACKUP_FILE_NAME)
        // Create first: never delete the only good cloud copy before a replacement exists.
        repository.updateSyncState { it.copy(dirty = true) }
        val outcome = push(
            token = token,
            revision = repository.syncState().revision + 1,
            fileId = null,
            message = AppStrings.get(R.string.sync_recreate_new)
        )
        val replacement = drive.findFile(token, DriveAuth.BACKUP_FILE_NAME)
            ?: throw DriveException(AppStrings.get(R.string.sync_recreate_missing))
        val verified = repository.metaFromJson(unwrap(drive.download(token, replacement.id)))
            ?: throw DriveException(AppStrings.get(R.string.sync_recreate_verify))
        if (verified.revision != repository.syncState().revision) {
            throw DriveException(AppStrings.get(R.string.sync_recreate_revision))
        }
        if (existing != null && existing.id != replacement.id) {
            runCatching { drive.deleteFile(token, existing.id) }
        }
        return outcome.copy(message = AppStrings.get(R.string.sync_recreate_done))
    }

    suspend fun restore(token: String, file: DriveFile): SyncOutcome {
        val plain = unwrap(drive.download(token, file.id))
        val meta = repository.metaFromJson(plain)
            ?: throw IllegalStateException(AppStrings.get(R.string.sync_restore_unreadable, file.name))
        repository.importJson(plain)
        val mainId = drive.findFile(token, DriveAuth.BACKUP_FILE_NAME)?.id ?: file.id
        repository.updateSyncState {
            it.copy(
                revision = meta.revision,
                dirty = false,
                remoteFileId = mainId,
                lastSyncedAt = System.currentTimeMillis(),
                lastResult = AppStrings.get(R.string.sync_restore_done, file.name)
            )
        }
        return SyncOutcome("pull", AppStrings.get(R.string.sync_restore_done, file.name))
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
                lastResult = AppStrings.get(R.string.sync_pull_done, revision)
            )
        }
        return SyncOutcome("pull", AppStrings.get(R.string.sync_pull_done, revision))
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
            ?: throw IllegalStateException(AppStrings.get(R.string.sync_no_passphrase))
        return CryptoUtils.encrypt(plain, passphrase)
    }

    private fun unwrap(raw: String): String {
        if (!CryptoUtils.isEncrypted(raw)) return raw
        val passphrase = SecureStore.passphrase(context)
            ?: throw IllegalStateException(AppStrings.get(R.string.sync_encrypted_need_passphrase))
        return CryptoUtils.decrypt(raw, passphrase)
    }

    private fun stamp(): String =
        SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
}
