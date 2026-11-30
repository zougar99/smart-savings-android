package com.smartsavings.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.smartsavings.app.SmartSavingsApplication
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Imports bank SMS notifications as expenses when the user opted in.
 *
 * Design rules:
 *  - only runs when both [smsAnalysisEnabled] and [smsAutoImport] are on,
 *  - reads multipart SMS correctly by joining the parts of one sender,
 *  - deduplicates with a SHA-256 of sender + body so a redelivered SMS is ignored,
 *  - never blocks or crashes the system broadcast (goAsync + finish in finally).
 */
class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val messages = runCatching { Telephony.Sms.Intents.getMessagesFromIntent(intent) }.getOrNull()
        if (messages.isNullOrEmpty()) return

        val app = context.applicationContext as? SmartSavingsApplication ?: return
        val repository = app.container.repository
        val pending = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = repository.observeSettings().first() ?: return@launch
                if (!settings.smsAnalysisEnabled || !settings.smsAutoImport) return@launch

                messages.groupBy { it.originatingAddress.orEmpty() }.forEach { (address, parts) ->
                    val body = parts.joinToString(separator = "") { it.displayMessageBody.orEmpty() }
                    if (body.isBlank()) return@forEach
                    repository.importSmsExpense(body, sha256("$address|$body"), "sms_auto")
                }
            } catch (_: Throwable) {
                // A malformed SMS must never take down the receiver.
            } finally {
                pending.finish()
            }
        }
    }

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
