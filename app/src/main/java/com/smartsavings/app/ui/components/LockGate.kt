package com.smartsavings.app.ui.components

import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.smartsavings.app.R
import com.smartsavings.app.sync.SecureStore

/**
 * Blocks the app behind the device's biometric / PIN lock when the setting is on.
 *
 * Safety rules:
 *  - if no biometric or device credential is enrolled the gate opens instead of trapping the user,
 *  - the gate re-locks when the app goes to the background,
 *  - the biometric prompt is shown automatically once per locked session, and PIN stays as fallback.
 */
@Composable
fun LockGate(lockEnabled: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val pinEnabled = remember { SecureStore.pinEnabled(context) }
    val shouldLock = lockEnabled || pinEnabled
    if (!shouldLock) {
        content()
        return
    }

    val activity = remember(context) { context.findFragmentActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    var unlocked by rememberSaveable { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pin by remember { mutableStateOf("") }

    val biometricAvailable = remember(context) {
        runCatching {
            BiometricManager.from(context).canAuthenticate(allowedAuthenticators()) ==
                BiometricManager.BIOMETRIC_SUCCESS
        }.getOrDefault(false)
    }

    LaunchedEffect(biometricAvailable, activity, pinEnabled) {
        if (!biometricAvailable && !pinEnabled) unlocked = true
    }

    DisposableEffect(lifecycleOwner, shouldLock) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) { unlocked = false; pin = "" }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (unlocked) {
        content()
        return
    }

    val unlockTitle = stringResource(R.string.unlock_title)
    val unlockSubtitle = stringResource(R.string.unlock_subtitle)
    val unlockUnavailable = stringResource(R.string.unlock_unavailable)
    val pinIncorrect = stringResource(R.string.pin_incorrect)
    val promptInfo = remember(unlockTitle, unlockSubtitle) {
        BiometricPrompt.PromptInfo.Builder()
            .setTitle(unlockTitle)
            .setSubtitle(unlockSubtitle)
            .setAllowedAuthenticators(allowedAuthenticators())
            .build()
    }

    val unlockBiometric: () -> Unit = {
        if (activity == null) {
            error = unlockUnavailable
        } else {
            val prompt = BiometricPrompt(
                activity,
                ContextCompat.getMainExecutor(context),
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        error = null; unlocked = true
                    }

                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                            errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON
                        ) {
                            error = errString.toString()
                        }
                    }
                }
            )
            prompt.authenticate(promptInfo)
        }
    }

    // Show Face ID / fingerprint as soon as the gate appears (and again after returning
    // from background). It is a one-shot effect: cancelling the prompt does not retry.
    LaunchedEffect(unlocked, biometricAvailable, activity) {
        if (!unlocked && biometricAvailable && activity != null) unlockBiometric()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondary)))
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(
                modifier = Modifier.size(84.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) { Icon(Icons.Default.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(38.dp)) }
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White)
            Text(stringResource(R.string.unlock_protected), style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.85f), textAlign = TextAlign.Center)
            if (pinEnabled) {
                OutlinedTextField(
                    value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(8) },
                    label = { Text(stringResource(R.string.pin_label)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    if (SecureStore.verifyPin(context, pin)) { error = null; unlocked = true } else error = pinIncorrect
                }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) { Text(stringResource(R.string.unlock_pin)) }
            }
            if (biometricAvailable) {
                Button(onClick = unlockBiometric, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Text(if (pinEnabled) stringResource(R.string.unlock_biometric) else stringResource(R.string.unlock))
                }
            }
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Color(0xFFFFD5D5), textAlign = TextAlign.Center) }
        }
    }
}

private fun Context.findFragmentActivity(): FragmentActivity? {
    var current: Context? = this
    while (current is ContextWrapper) {
        if (current is FragmentActivity) return current
        current = current.baseContext
    }
    return current as? FragmentActivity
}

/**
 * DEVICE_CREDENTIAL can only be combined with biometrics on Android 11+.
 * On older devices we authenticate with biometrics only and rely on the app PIN fallback.
 */
private fun allowedAuthenticators(): Int =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
    } else {
        BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.BIOMETRIC_WEAK
    }
