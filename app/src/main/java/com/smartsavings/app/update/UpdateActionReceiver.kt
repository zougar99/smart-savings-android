package com.smartsavings.app.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.io.File

/**
 * Handles taps on the update notifications. Declared in the manifest so it works
 * even when the app process is not running.
 */
class UpdateActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_START_UPDATE -> {
                val apkUrl = intent.getStringExtra(EXTRA_APK_URL) ?: return
                val versionName = intent.getStringExtra(EXTRA_VERSION_NAME) ?: "0.0.0"
                val release = GitHubReleaseInfo(
                    tag = "v$versionName",
                    versionName = versionName,
                    versionCode = null,
                    body = "",
                    htmlUrl = "",
                    apkUrl = apkUrl,
                    apkName = intent.getStringExtra(EXTRA_APK_NAME),
                    publishedAt = null
                )
                UpdateInstaller.startDownload(context, release)
            }

            ACTION_INSTALL_UPDATE -> {
                val path = intent.getStringExtra(EXTRA_APK_PATH) ?: return
                UpdateInstaller.installApk(context, File(path))
                UpdateNotifications.cancelReady(context)
            }
        }
    }

    companion object {
        const val ACTION_START_UPDATE = "com.smartsavings.app.action.START_UPDATE"
        const val ACTION_INSTALL_UPDATE = "com.smartsavings.app.action.INSTALL_UPDATE"
        const val EXTRA_APK_URL = "apk_url"
        const val EXTRA_APK_NAME = "apk_name"
        const val EXTRA_APK_PATH = "apk_path"
        const val EXTRA_VERSION_NAME = "version_name"
    }
}
