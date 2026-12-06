package com.opendownload.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object AppUpdateChecker {

    private const val GITHUB_LATEST_RELEASE_API =
        "https://api.github.com/repos/Mohamed-Ramadan-Mohamed/Open_Download/releases/latest"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var hasCheckedThisSession = false

    fun checkSilently(context: Context) {
        if (hasCheckedThisSession) return
        hasCheckedThisSession = true

        val appContext = context.applicationContext
        scope.launch {
            runCatching {
                if (!isNetworkAvailable(appContext)) return@runCatching

                val connection = (URL(GITHUB_LATEST_RELEASE_API).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10_000
                    readTimeout = 10_000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "OpenDownload-Android")
                }

                try {
                    if (connection.responseCode != HttpURLConnection.HTTP_OK) return@runCatching
                    val body = connection.inputStream.bufferedReader().use { it.readText() }
                    val json = JSONObject(body)

                    if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) {
                        return@runCatching
                    }

                    val tagName = json.optString("tag_name", "").trim()
                    val remoteVersion = normalizeVersion(tagName)
                    if (remoteVersion.isBlank()) return@runCatching

                    val currentVersion = runCatching {
                        val info = appContext.packageManager.getPackageInfo(appContext.packageName, 0)
                        normalizeVersion(info.versionName.orEmpty())
                    }.getOrDefault("")

                    if (currentVersion.isBlank() || !isNewerVersion(remoteVersion, currentVersion)) {
                        return@runCatching
                    }

                    val assets = json.optJSONArray("assets") ?: return@runCatching
                    var apkUrl: String? = null
                    var apkName: String? = null
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "").trim()
                        val downloadUrl = asset.optString("browser_download_url", "").trim()
                        if (name.endsWith(".apk", ignoreCase = true) && downloadUrl.isNotBlank()) {
                            apkUrl = downloadUrl
                            apkName = name
                            break
                        }
                    }

                    if (apkUrl != null && apkName != null) {
                        DownloadNotificationHelper(appContext).showUpdateAvailable(
                            versionName = tagName.ifBlank { remoteVersion },
                            apkUrl = apkUrl,
                            apkFileName = apkName
                        )
                    }
                } finally {
                    connection.disconnect()
                }
            }
        }
    }

    private fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun normalizeVersion(raw: String): String {
        return raw.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
            .trim()
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val remoteParts = remote.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val currentParts = current.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(remoteParts.size, currentParts.size)
        for (i in 0 until maxLen) {
            val r = remoteParts.getOrElse(i) { 0 }
            val c = currentParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }
}
