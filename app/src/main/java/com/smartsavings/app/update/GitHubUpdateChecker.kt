package com.smartsavings.app.update

import android.content.Context
import android.os.Build
import com.smartsavings.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL

data class GitHubReleaseInfo(
    val tag: String,
    val versionName: String,
    val versionCode: Int?,
    val body: String,
    val htmlUrl: String,
    val apkUrl: String?,
    val apkName: String?,
    val publishedAt: String?
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object GitHubUpdateChecker {
    private const val LATEST_RELEASE_URL =
        "https://api.github.com/repos/zougar99/smart-savings-android/releases/latest"

    suspend fun check(context: Context): UpdateCheckResult = withContext(Dispatchers.IO) {
        val manifestUrl = BuildConfig.UPDATE_MANIFEST_URL.trim()
        var manifestError: String? = null

        // Preferred source: a small public JSON manifest (no source code exposed).
        if (manifestUrl.isNotBlank()) {
            when (val result = fetch(manifestUrl, isManifest = true, context = context)) {
                is FetchResult.Success -> return@withContext evaluate(context, result.release)
                is FetchResult.Failure -> manifestError = result.message
            }
        }

        when (val result = fetch(LATEST_RELEASE_URL, isManifest = false, context = context)) {
            is FetchResult.Success -> evaluate(context, result.release)
            is FetchResult.Failure -> {
                val message = when {
                    result.code == 404 && manifestUrl.isBlank() ->
                        "GitHub (HTTP 404) : dépôt privé ou release absente. Configure un manifeste public."
                    result.code == 404 ->
                        "Mise à jour indisponible (HTTP 404). Réessaie plus tard."
                    else -> manifestError ?: result.message
                }
                UpdateCheckResult.Error(message)
            }
        }
    }

    private fun evaluate(context: Context, release: GitHubReleaseInfo): UpdateCheckResult {
        val current = currentVersionName(context)
        val newer = if (release.versionCode != null && release.versionCode > 0) {
            release.versionCode > currentVersionCode(context)
        } else {
            isNewerVersion(release.versionName, current)
        }
        return if (newer) UpdateCheckResult.UpdateAvailable(release) else UpdateCheckResult.UpToDate(current)
    }

    private sealed class FetchResult {
        data class Success(val release: GitHubReleaseInfo) : FetchResult()
        data class Failure(val message: String, val code: Int = 0) : FetchResult()
    }

    private fun fetch(url: String, isManifest: Boolean, context: Context): FetchResult {
        return runCatching {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "SmartSavings/${currentVersionName(context)}")
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
            conn.disconnect()
            if (code !in 200..299) return FetchResult.Failure("Erreur HTTP $code", code)
            val json = JSONObject(body)
            FetchResult.Success(parse(json, isManifest))
        }.getOrElse {
            FetchResult.Failure(it.message ?: "Erreur de vérification", 0)
        }
    }

    private fun parse(json: JSONObject, isManifest: Boolean): GitHubReleaseInfo {
        val tag = json.optString("tag_name").ifBlank { json.optString("tag") }
        val versionName = json.optString("versionName").ifBlank {
            normalizeVersion(tag.ifBlank { json.optString("name") })
        }
        val versionCode = json.optInt("versionCode", 0).takeIf { it > 0 }

        var apkUrl = json.optString("apkUrl").takeIf { it.isNotBlank() }
        var apkName = json.optString("apkName").takeIf { it.isNotBlank() }
        if (apkUrl == null && !isManifest) {
            val assets = json.optJSONArray("assets")
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                        apkUrl = url
                        apkName = name
                        break
                    }
                }
            }
        }

        return GitHubReleaseInfo(
            tag = tag,
            versionName = versionName,
            versionCode = versionCode,
            body = json.optString("body")
                .ifBlank { json.optString("changelog") }
                .take(1000),
            htmlUrl = json.optString("html_url")
                .ifBlank { json.optString("htmlUrl") }
                .ifBlank { "https://github.com/zougar99/smart-savings-android/releases" },
            apkUrl = apkUrl,
            apkName = apkName,
            publishedAt = json.optString("published_at")
                .ifBlank { json.optString("publishedAt") }
                .takeIf { it.isNotBlank() }
        )
    }

    fun currentVersionName(context: Context): String = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.getPackageInfo(pkg, 0)
        }
        info.versionName ?: "0.0.0"
    }.getOrDefault("0.0.0")

    fun currentVersionCode(context: Context): Int = runCatching {
        val pm = context.packageManager
        val pkg = context.packageName
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(pkg, android.content.pm.PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION") pm.getPackageInfo(pkg, 0)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode.toInt()
        } else {
            @Suppress("DEPRECATION") info.versionCode
        }
    }.getOrDefault(0)

    fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore(' ').ifBlank { raw.trim() }

    fun isNewerVersion(remote: String, current: String): Boolean {
        val r = parseVersion(remote)
        val c = parseVersion(current)
        val max = maxOf(r.size, c.size)
        for (i in 0 until max) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun parseVersion(v: String): List<Int> =
        normalizeVersion(v).split('.').mapNotNull { it.filter(Char::isDigit).toIntOrNull() }
}
