package com.smartsavings.app.sync

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Google Drive authorization using the modern AuthorizationClient flow.
 * Authentication (who the user is) and authorization (Drive access) are kept separate,
 * as recommended by Google. The token returned here is short-lived; call [token] again
 * on each sync — the Play services cache usually refreshes it without user interaction.
 */
object DriveAuth {
    const val DRIVE_APPDATA_SCOPE = "https://www.googleapis.com/auth/drive.appdata"
    const val BACKUP_FILE_NAME = "smart-savings-backup.json"
    const val HISTORY_PREFIX = "smart-savings-history-"
    const val CONFLICT_PREFIX = "smart-savings-conflict-"

    // Keep Drive authorization independent from Sheets. Requesting the broad Sheets
    // scope here can block Drive backup when Sheets is disabled or its consent is
    // not configured, even though Drive only needs the appData scope.
    private val scopes = listOf(Scope(DRIVE_APPDATA_SCOPE))

    /** Starts (or silently continues) the Drive authorization flow. */
    fun authorize(context: Context): Task<AuthorizationResult> =
        Identity.getAuthorizationClient(context)
            .authorize(AuthorizationRequest.builder().setRequestedScopes(scopes).build())

    /** Must be called from the Activity that received the consent PendingIntent. */
    fun resultFromIntent(context: Context, intent: Intent?): AuthorizationResult =
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(intent)

    /** Returns a usable access token, or null when the user must grant access first. */
    suspend fun token(context: Context): String? = runCatching {
        val result = authorize(context).awaitTask()
        if (result.hasResolution()) {
            null
        } else {
            result.accessToken?.takeIf { it.isNotBlank() }?.also { SecureStore.saveToken(context, it) }
        }
    }.getOrNull()

    fun accountHint(context: Context): String? = SecureStore.account(context)
}

internal suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { value -> if (cont.isActive) cont.resume(value) }
    addOnFailureListener { error -> if (cont.isActive) cont.resumeWithException(error) }
}
