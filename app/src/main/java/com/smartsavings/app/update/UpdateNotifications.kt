package com.smartsavings.app.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.smartsavings.app.R

object UpdateNotifications {
    private const val CHANNEL_ID = "smart_savings_updates"
    const val AVAILABLE_NOTIFICATION_ID = 4101
    const val READY_NOTIFICATION_ID = 4102
    const val FAILED_NOTIFICATION_ID = 4103

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.update_channel),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.update_channel_description)
            enableVibration(true)
        }
        manager.createNotificationChannel(channel)
    }

    fun notifyAvailable(context: Context, release: GitHubReleaseInfo) {
        if (release.apkUrl.isNullOrBlank()) return
        if (!canNotify(context)) return
        if (!markNotifiedIfNew(context, release.versionName)) return

        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val downloadIntent = Intent(context, UpdateActionReceiver::class.java).apply {
            action = UpdateActionReceiver.ACTION_START_UPDATE
            data = Uri.parse("smartsavings://update/start/${Uri.encode(release.versionName)}")
            putExtra(UpdateActionReceiver.EXTRA_APK_URL, release.apkUrl)
            putExtra(UpdateActionReceiver.EXTRA_APK_NAME, release.apkName)
            putExtra(UpdateActionReceiver.EXTRA_VERSION_NAME, release.versionName)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            AVAILABLE_NOTIFICATION_ID,
            downloadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.update_notification_title, release.versionName))
            .setContentText(context.getString(R.string.update_notification_body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.update_notification_body)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setContentIntent(pending)
            .addAction(0, context.getString(R.string.update_notification_action), pending)
            .setAutoCancel(true)
            .build()
        manager.notify(AVAILABLE_NOTIFICATION_ID, notification)
    }

    fun notifyReady(context: Context, filePath: String, versionName: String) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val installIntent = Intent(context, UpdateActionReceiver::class.java).apply {
            action = UpdateActionReceiver.ACTION_INSTALL_UPDATE
            data = Uri.parse("smartsavings://update/install/${Uri.encode(versionName)}")
            putExtra(UpdateActionReceiver.EXTRA_APK_PATH, filePath)
        }
        val pending = PendingIntent.getBroadcast(
            context,
            READY_NOTIFICATION_ID,
            installIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.update_ready_title))
            .setContentText(context.getString(R.string.update_ready_body, versionName))
            .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.update_ready_body, versionName)))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setContentIntent(pending)
            .addAction(0, context.getString(R.string.update_install_action), pending)
            .setAutoCancel(true)
            .build()
        manager.notify(READY_NOTIFICATION_ID, notification)
    }

    fun cancelAvailable(context: Context) = cancel(context, AVAILABLE_NOTIFICATION_ID)

    fun cancelReady(context: Context) = cancel(context, READY_NOTIFICATION_ID)

    fun notifyRetry(
        context: Context,
        versionName: String,
        apkUrl: String?,
        apkName: String?
    ) {
        if (!canNotify(context)) return
        ensureChannel(context)
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val intent = if (apkUrl.isNullOrBlank()) {
            Intent(context, com.smartsavings.app.MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
        } else {
            Intent(context, UpdateActionReceiver::class.java).apply {
                action = UpdateActionReceiver.ACTION_START_UPDATE
                data = Uri.parse("smartsavings://update/retry/${Uri.encode(versionName)}")
                putExtra(UpdateActionReceiver.EXTRA_APK_URL, apkUrl)
                putExtra(UpdateActionReceiver.EXTRA_APK_NAME, apkName)
                putExtra(UpdateActionReceiver.EXTRA_VERSION_NAME, versionName)
            }
        }
        val pending = if (apkUrl.isNullOrBlank()) {
            PendingIntent.getActivity(
                context,
                FAILED_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        } else {
            PendingIntent.getBroadcast(
                context,
                FAILED_NOTIFICATION_ID,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(context.getString(R.string.update_failed_title))
            .setContentText(context.getString(R.string.update_failed_body, versionName))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pending)
            .addAction(0, context.getString(R.string.update_retry_action), pending)
            .setAutoCancel(true)
            .build()
        manager.notify(FAILED_NOTIFICATION_ID, notification)
    }

    fun cancelAll(context: Context) {
        cancelAvailable(context)
        cancelReady(context)
        cancel(context, FAILED_NOTIFICATION_ID)
    }

    private fun cancel(context: Context, id: Int) {
        context.getSystemService(NotificationManager::class.java)?.cancel(id)
    }

    private fun canNotify(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** Returns true only the first time we announce a given version. */
    private fun markNotifiedIfNew(context: Context, versionName: String): Boolean {
        val prefs = context.getSharedPreferences(UpdateInstaller.PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getString(UpdateInstaller.KEY_NOTIFIED_VERSION, null) == versionName) return false
        prefs.edit()
            .putString(UpdateInstaller.KEY_NOTIFIED_VERSION, versionName)
            .putLong(UpdateInstaller.KEY_NOTIFIED_AT, System.currentTimeMillis())
            .apply()
        return true
    }
}
