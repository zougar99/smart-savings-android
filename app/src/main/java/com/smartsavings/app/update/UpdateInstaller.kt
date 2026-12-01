package com.smartsavings.app.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

object UpdateInstaller {
    const val PREFS_NAME = "update_prefs"
    const val KEY_DOWNLOAD_ID = "download_id"
    const val KEY_APK_PATH = "apk_path"
    const val KEY_VERSION_NAME = "version_name"
    const val KEY_APK_URL = "apk_url"
    const val KEY_APK_NAME = "apk_name"
    const val KEY_READY_POSTED = "ready_posted"
    const val KEY_NOTIFIED_VERSION = "notified_version"
    const val KEY_NOTIFIED_AT = "notified_at"

    @Volatile
    private var appInForeground = false

    fun setAppInForeground(foreground: Boolean) {
        appInForeground = foreground
    }

    fun startDownload(context: Context, release: GitHubReleaseInfo): Long? {
        val apkUrl = release.apkUrl ?: return null
        val safeName = File(release.apkName?.takeIf { it.endsWith(".apk", ignoreCase = true) }
            ?: "SmartSavings-${release.versionName}.apk").name

        val baseDir = context.getExternalFilesDir(null) ?: return null
        val updatesDir = File(baseDir, "updates")
        updatesDir.mkdirs()
        // Drop previous downloads so a stale APK is never installed.
        updatesDir.listFiles()?.forEach { it.delete() }
        val dest = File(updatesDir, safeName)

        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val previousId = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        if (previousId != -1L) runCatching { dm.remove(previousId) }
        prefs.edit()
            .putBoolean(KEY_READY_POSTED, false)
            .putString(KEY_VERSION_NAME, release.versionName)
            .putString(KEY_APK_URL, apkUrl)
            .putString(KEY_APK_NAME, safeName)
            .apply()

        val request = DownloadManager.Request(Uri.parse(apkUrl))
            .setTitle(context.getString(com.smartsavings.app.R.string.update_download_title, release.versionName))
            .setDescription(context.getString(com.smartsavings.app.R.string.update_downloading))
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationUri(Uri.fromFile(dest))
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)

        val downloadId = dm.enqueue(request)
        prefs.edit()
            .putLong(KEY_DOWNLOAD_ID, downloadId)
            .putString(KEY_APK_PATH, dest.absolutePath)
            .apply()
        UpdateNotifications.cancelAvailable(context)
        return downloadId
    }

    /**
     * Called by [DownloadCompleteReceiver] (and on app start, in case the broadcast
     * was missed). Shows the "ready to install" notification and, when the app is
     * open, opens the installer right away.
     */
    fun onDownloadComplete(context: Context, downloadId: Long) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val expectedId = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        if (expectedId == -1L || expectedId != downloadId) return

        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val status = queryStatus(dm, downloadId)
        val versionName = prefs.getString(KEY_VERSION_NAME, "").orEmpty().ifBlank { "1.2.0" }

        if (status == DownloadManager.STATUS_FAILED) {
            val apkUrl = prefs.getString(KEY_APK_URL, null)
            val apkName = prefs.getString(KEY_APK_NAME, null)
            clearState(context)
            UpdateNotifications.cancelAvailable(context)
            UpdateNotifications.notifyRetry(context, versionName, apkUrl, apkName)
            return
        }
        if (status != DownloadManager.STATUS_SUCCESSFUL) return

        val path = prefs.getString(KEY_APK_PATH, null) ?: return
        val apk = File(path)
        if (!apk.exists()) {
            clearState(context)
            return
        }

        if (!prefs.getBoolean(KEY_READY_POSTED, false)) {
            prefs.edit().putBoolean(KEY_READY_POSTED, true).apply()
            UpdateNotifications.notifyReady(context, path, versionName)
        }
        if (appInForeground) installApk(context, apk)
    }

    /** Reposts a ready notification after a reboot or if the broadcast was missed. */
    fun reconcile(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        val storedVersion = prefs.getString(KEY_VERSION_NAME, null)
        val currentVersion = GitHubUpdateChecker.currentVersionName(context)

        if (storedVersion != null && storedVersion == currentVersion) {
            // Update already installed.
            clearState(context)
            UpdateNotifications.cancelAll(context)
            return
        }
        if (id == -1L) return
        onDownloadComplete(context, id)
    }

    fun readyFile(context: Context): File? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val id = prefs.getLong(KEY_DOWNLOAD_ID, -1L)
        if (id == -1L) return null
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        if (queryStatus(dm, id) != DownloadManager.STATUS_SUCCESSFUL) return null
        val path = prefs.getString(KEY_APK_PATH, null) ?: return null
        return File(path).takeIf { it.exists() }
    }

    fun installApk(context: Context, file: File): Boolean {
        if (!file.exists()) return false
        // startActivity must run on the main thread.
        val appContext = context.applicationContext
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            launchInstaller(appContext, file)
        }
        return true
    }

    private fun launchInstaller(context: Context, file: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            val settingsIntent = Intent(
                android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            return runCatching { context.startActivity(settingsIntent); true }.getOrDefault(false)
        }
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }

    fun clearState(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_DOWNLOAD_ID)
            .remove(KEY_APK_PATH)
            .remove(KEY_VERSION_NAME)
            .remove(KEY_APK_URL)
            .remove(KEY_APK_NAME)
            .remove(KEY_READY_POSTED)
            .apply()
    }

    private fun queryStatus(dm: DownloadManager, id: Long): Int {
        return runCatching {
            dm.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
                if (!cursor.moveToFirst()) return@use DownloadManager.STATUS_FAILED
                cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            } ?: DownloadManager.STATUS_FAILED
        }.getOrDefault(DownloadManager.STATUS_FAILED)
    }
}
