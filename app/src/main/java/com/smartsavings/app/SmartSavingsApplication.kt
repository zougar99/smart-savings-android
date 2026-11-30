package com.smartsavings.app

import android.app.Application
import com.smartsavings.app.data.SmartSavingsDatabase
import com.smartsavings.app.data.SmartSavingsRepository
import com.smartsavings.app.notifications.NotificationHelper
import com.smartsavings.app.notifications.ReminderWorker
import com.smartsavings.app.sync.DriveService
import com.smartsavings.app.sync.SyncEngine
import com.smartsavings.app.sync.SyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class AppContainer(val context: Application) {
    val database by lazy { SmartSavingsDatabase.get(context) }
    val repository by lazy { SmartSavingsRepository(database.dao(), context) }
    val driveService by lazy { DriveService() }
    val syncEngine by lazy { SyncEngine(repository, driveService, context) }
}

class SmartSavingsApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannel(this)
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { container.repository.processRecurringExpenses() }
            val settings = container.repository.observeSettings().first()
            if (settings?.dailyReminderEnabled == true) {
                ReminderWorker.schedule(this@SmartSavingsApplication, settings.reminderHour, settings.reminderMinute)
            }
            if (container.repository.syncState().autoSync) {
                SyncWorker.schedule(this@SmartSavingsApplication)
            }
        }
    }
}

fun Application.appContainer(): AppContainer = (this as SmartSavingsApplication).container
