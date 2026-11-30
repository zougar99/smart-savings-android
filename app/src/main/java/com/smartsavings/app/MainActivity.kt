package com.smartsavings.app

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.appcompat.app.AppCompatActivity
import com.smartsavings.app.ui.SmartSavingsApp
import com.smartsavings.app.ui.SmartSavingsViewModel
import com.smartsavings.app.ui.components.LockGate
import com.smartsavings.app.ui.theme.SmartSavingsTheme

class MainActivity : AppCompatActivity() {
    private val vm: SmartSavingsViewModel by viewModels {
        val container = (application as SmartSavingsApplication).container
        SmartSavingsViewModel.factory(container.repository, container)
    }

    private val requestNotificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* no-op: reminders degrade gracefully */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        val initialTab = if (intent?.getBooleanExtra("open_add", false) == true) 1 else 0
        setContent {
            val settings by vm.settings.collectAsState()
            SmartSavingsTheme(appearance = settings?.appearance ?: "system") {
                LockGate(lockEnabled = settings?.biometricLock == true) {
                    SmartSavingsApp(vm, initialTab = initialTab)
                }
            }
        }
    }
}
