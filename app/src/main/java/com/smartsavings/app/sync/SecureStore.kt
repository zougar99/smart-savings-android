package com.smartsavings.app.sync

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/** Small encrypted key/value store for Drive tokens and the backup passphrase. */
object SecureStore {
    private const val NAME = "smart_savings_secure_prefs"
    private const val KEY_TOKEN = "drive_access_token"
    private const val KEY_ACCOUNT = "drive_account_hint"
    private const val KEY_PASSPHRASE = "backup_passphrase"
    private const val KEY_PIN_HASH = "app_pin_hash"
    private const val KEY_PIN_SALT = "app_pin_salt"
    private const val KEY_PIN_ENABLED = "app_pin_enabled"
    private const val KEY_PIN_FAILURES = "app_pin_failures"
    private const val KEY_PIN_LOCKED_UNTIL = "app_pin_locked_until"
    private const val PIN_KDF_ITERATIONS = 150_000
    private const val PIN_MAX_FAILURES = 5
    private const val PIN_BASE_LOCK_MS = 30_000L

    @Volatile
    private var prefs: SharedPreferences? = null

    private fun get(context: Context): SharedPreferences =
        prefs ?: synchronized(this) {
            prefs ?: open(context.applicationContext).also { prefs = it }
        }

    /** Recovers once from a corrupted keystore/prefs file (e.g. after an incomplete restore). */
    private fun open(context: Context): SharedPreferences {
        fun create() = EncryptedSharedPreferences.create(
            context,
            NAME,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        return runCatching { create() }.getOrElse {
            runCatching { context.deleteSharedPreferences(NAME) }
            prefs = null
            create()
        }
    }

    fun saveToken(context: Context, token: String) = get(context).edit().putString(KEY_TOKEN, token).apply()
    fun token(context: Context): String? = get(context).getString(KEY_TOKEN, null)
    fun clearToken(context: Context) = get(context).edit().remove(KEY_TOKEN).apply()

    fun saveAccount(context: Context, account: String?) = get(context).edit().putString(KEY_ACCOUNT, account).apply()
    fun account(context: Context): String? = get(context).getString(KEY_ACCOUNT, null)

    fun savePassphrase(context: Context, passphrase: String) = get(context).edit().putString(KEY_PASSPHRASE, passphrase).apply()
    fun passphrase(context: Context): String? = get(context).getString(KEY_PASSPHRASE, null)
    fun clearPassphrase(context: Context) = get(context).edit().remove(KEY_PASSPHRASE).apply()

    fun setPin(context: Context, pin: String) {
        require(pin.length in 4..8 && pin.all(Char::isDigit)) { "PIN must contain 4 to 8 digits." }
        val salt = ByteArray(16).also { java.security.SecureRandom().nextBytes(it) }
        get(context).edit()
            .putString(KEY_PIN_HASH, derivePin(pin, salt))
            .putString(KEY_PIN_SALT, android.util.Base64.encodeToString(salt, android.util.Base64.NO_WRAP))
            .putBoolean(KEY_PIN_ENABLED, true)
            .remove(KEY_PIN_FAILURES)
            .remove(KEY_PIN_LOCKED_UNTIL)
            .apply()
    }

    fun clearPin(context: Context) {
        get(context).edit()
            .remove(KEY_PIN_HASH).remove(KEY_PIN_SALT)
            .remove(KEY_PIN_FAILURES).remove(KEY_PIN_LOCKED_UNTIL)
            .putBoolean(KEY_PIN_ENABLED, false).apply()
    }

    fun pinEnabled(context: Context): Boolean =
        get(context).getBoolean(KEY_PIN_ENABLED, false) && !get(context).getString(KEY_PIN_HASH, null).isNullOrBlank()

    /** Remaining lockout time in milliseconds, or zero if another attempt is allowed. */
    fun pinLockRemaining(context: Context): Long =
        (get(context).getLong(KEY_PIN_LOCKED_UNTIL, 0L) - System.currentTimeMillis()).coerceAtLeast(0L)

    /** Uses salted PBKDF2; legacy unsalted hashes are upgraded after a successful check. */
    fun verifyPin(context: Context, pin: String): Boolean {
        val prefs = get(context)
        val now = System.currentTimeMillis()
        if (pinLockRemaining(context) > 0L) return false
        val stored = prefs.getString(KEY_PIN_HASH, null) ?: return false
        val saltText = prefs.getString(KEY_PIN_SALT, null)
        val valid = if (saltText.isNullOrBlank()) {
            // Compatibility with existing installations; successful legacy PIN entry rotates the stored hash.
            constantTimeEquals(stored, legacyHash(pin))
        } else {
            val salt = runCatching { android.util.Base64.decode(saltText, android.util.Base64.DEFAULT) }.getOrNull()
            salt != null && constantTimeEquals(stored, derivePin(pin, salt))
        }
        if (valid) {
            if (saltText.isNullOrBlank()) setPin(context, pin)
            prefs.edit().remove(KEY_PIN_FAILURES).remove(KEY_PIN_LOCKED_UNTIL).apply()
        } else {
            val failures = prefs.getInt(KEY_PIN_FAILURES, 0) + 1
            val editor = prefs.edit().putInt(KEY_PIN_FAILURES, failures)
            if (failures >= PIN_MAX_FAILURES) {
                val level = ((failures - PIN_MAX_FAILURES) / PIN_MAX_FAILURES).coerceAtMost(9)
                editor.putLong(KEY_PIN_LOCKED_UNTIL, now + PIN_BASE_LOCK_MS * (1L shl level))
            }
            editor.apply()
        }
        return valid
    }

    private fun derivePin(value: String, salt: ByteArray): String {
        val spec = javax.crypto.spec.PBEKeySpec(value.toCharArray(), salt, PIN_KDF_ITERATIONS, 256)
        return try {
            val bytes = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        } finally {
            spec.clearPassword()
        }
    }

    private fun legacyHash(value: String): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    private fun constantTimeEquals(a: String, b: String): Boolean =
        java.security.MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))
}
