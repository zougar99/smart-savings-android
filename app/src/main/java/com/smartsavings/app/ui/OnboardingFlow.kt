package com.smartsavings.app.ui

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Sms
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import com.smartsavings.app.R

private const val PREFS_NAME = "smart_savings_prefs"
private const val KEY_ONBOARDING_DONE = "onboarding_done"

fun isOnboardingDone(context: Context): Boolean =
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean(KEY_ONBOARDING_DONE, false)

private fun markOnboardingDone(context: Context) {
    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        .edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
}

/** First-run welcome + privacy disclosure + language choice. Shown once. */
@Composable
fun OnboardingFlow(onFinished: () -> Unit) {
    val context = LocalContext.current
    var page by remember { mutableIntStateOf(0) }
    val titles = listOf(
        stringResource(R.string.onboard_welcome_title),
        stringResource(R.string.onboard_privacy_title),
        stringResource(R.string.onboard_language_title)
    )
    val bodies = listOf(
        stringResource(R.string.onboard_welcome_body),
        stringResource(R.string.onboard_privacy_body),
        stringResource(R.string.onboard_sms_body)
    )
    val icons: List<ImageVector> = listOf(Icons.Default.Savings, Icons.Default.Lock, Icons.Default.Sms)

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(24.dp))
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(icons[page], contentDescription = null,
                    modifier = Modifier.size(84.dp), tint = MaterialTheme.colorScheme.primary)
                Text(titles[page], style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(bodies[page], style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                if (page == 2) LanguagePicker()
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { i ->
                        Text(
                            if (i == page) "●" else "○",
                            color = if (i == page) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline,
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                }
            }
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (page < 2) page++
                        else { markOnboardingDone(context); onFinished() }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (page < 2) stringResource(R.string.onboard_next)
                         else stringResource(R.string.onboard_start))
                }
                OutlinedButton(
                    onClick = { markOnboardingDone(context); onFinished() },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.onboard_skip)) }
            }
        }
    }
}

@Composable
private fun LanguagePicker() {
    val current by remember {
        mutableStateOf(AppCompatDelegate.getApplicationLocales().toLanguageTags().ifBlank { "system" })
    }
    val options = listOf(
        "system" to stringResource(R.string.locale_system),
        "en" to stringResource(R.string.locale_en),
        "fr" to stringResource(R.string.locale_fr),
        "ar-MA" to stringResource(R.string.locale_ar)
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.onboard_language_title), style = MaterialTheme.typography.labelLarge)
        listOf(options.take(2), options.drop(2)).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { (tag, label) ->
                    FilterChip(
                        selected = if (tag == "system") current.isBlank() || current == "system"
                        else current.startsWith(tag),
                        onClick = {
                            AppCompatDelegate.setApplicationLocales(
                                if (tag == "system") LocaleListCompat.getEmptyLocaleList()
                                else LocaleListCompat.forLanguageTags(tag)
                            )
                        },
                        label = { Text(label) }
                    )
                }
            }
        }
    }
}
