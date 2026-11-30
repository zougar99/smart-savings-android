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
    private const val KEY_PIN_ENABLED = "app_pin_enabled"

    @Volatile
    private var prefs: SharedPreferences? = null

    private fun get(context: Context): SharedPreferences =
        prefs ?: synchronized(this) {
            prefs ?: run {
                val masterKey = MasterKey.Builder(context.applicationContext)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context.applicationContext,
                    NAME,
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                ).also { prefs = it }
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
        get(context).edit().putString(KEY_PIN_HASH, hash(pin)).putBoolean(KEY_PIN_ENABLED, true).apply()
    }
    fun clearPin(context: Context) {
        get(context).edit().remove(KEY_PIN_HASH).putBoolean(KEY_PIN_ENABLED, false).apply()
    }
    fun pinEnabled(context: Context): Boolean = get(context).getBoolean(KEY_PIN_ENABLED, false) && !get(context).getString(KEY_PIN_HASH, null).isNullOrBlank()
    fun verifyPin(context: Context, pin: String): Boolean = get(context).getString(KEY_PIN_HASH, null) == hash(pin)

    private fun hash(value: String): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        return md.digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
