package com.opendownload.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ToolsStatus(
    val isYtDlpInstalled: Boolean = false,
    val isFfmpegInstalled: Boolean = false,
    val ytDlpVersion: String? = null,
    val isReady: Boolean = false
)

sealed interface ToolSetupResult {
    data class Success(val message: String, val status: ToolsStatus) : ToolSetupResult
    data class Error(val message: String, val status: ToolsStatus) : ToolSetupResult
}

class ToolsManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("open_download_prefs", Context.MODE_PRIVATE)

    @Volatile
    private var librariesInitializedInProcess = false

    fun checkLocalTools(): ToolsStatus {
        val setupCompleted = prefs.getBoolean(KEY_TOOLS_INITIALIZED, false)
        val version = prefs.getString(KEY_YTDLP_VERSION, null)
        val ready = setupCompleted && librariesInitializedInProcess

        return ToolsStatus(
            isYtDlpInstalled = ready,
            isFfmpegInstalled = ready,
            ytDlpVersion = version,
            isReady = ready
        )
    }

    suspend fun ensureInitializedIfPreviouslyInstalled(): ToolsStatus = withContext(Dispatchers.IO) {
        val setupCompleted = prefs.getBoolean(KEY_TOOLS_INITIALIZED, false)
        if (!setupCompleted) {
            return@withContext checkLocalTools()
        }

        if (!librariesInitializedInProcess) {
            runCatching {
                YoutubeDL.getInstance().init(context)
                FFmpeg.getInstance().init(context)
                val version = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
                if (!version.isNullOrBlank()) {
                    prefs.edit().putString(KEY_YTDLP_VERSION, version).apply()
                }
                librariesInitializedInProcess = true
            }.onFailure {
                librariesInitializedInProcess = false
            }
        }
        checkLocalTools()
    }

    suspend fun installOrUpdateTools(
        isInitialInstall: Boolean,
        onProgress: (Float, String) -> Unit
    ): ToolSetupResult = withContext(Dispatchers.IO) {
        if (!isInitialInstall && !isNetworkAvailable()) {
            return@withContext ToolSetupResult.Error(
                message = "لا يوجد اتصال بالإنترنت. تحقق من الشبكة ثم أعد المحاولة.",
                status = checkLocalTools()
            )
        }

        try {
            onProgress(0.20f, if (isInitialInstall) "جاري تهيئة بيئة yt-dlp..." else "جاري التحقق من yt-dlp...")
            YoutubeDL.getInstance().init(context)

            onProgress(0.45f, "جاري تهيئة أداة الدمج FFmpeg...")
            FFmpeg.getInstance().init(context)
            librariesInitializedInProcess = true

            val bundledVersion = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
            prefs.edit()
                .putBoolean(KEY_TOOLS_INITIALIZED, true)
                .apply {
                    if (!bundledVersion.isNullOrBlank()) {
                        putString(KEY_YTDLP_VERSION, bundledVersion)
                    }
                }
                .apply()

            if (!isNetworkAvailable()) {
                onProgress(1.0f, "تم التثبيت محليًا")
                return@withContext ToolSetupResult.Success(
                    message = "تم تثبيت الأداتين محليًا بنجاح. يمكنك تحديثهما لاحقًا عند توفر الإنترنت.",
                    status = checkLocalTools()
                )
            }

            onProgress(0.70f, "جاري فحص وتنزيل أحدث إصدار من yt-dlp عبر الإنترنت...")
            val updateResult = runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
            }

            val latestVersion = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
            if (!latestVersion.isNullOrBlank()) {
                prefs.edit().putString(KEY_YTDLP_VERSION, latestVersion).apply()
            }

            val currentStatus = checkLocalTools()
            onProgress(1.0f, "اكتمل الإعداد بنجاح")

            updateResult.fold(
                onSuccess = { updateStatus ->
                    val verLabel = latestVersion?.let { " ($it)" } ?: ""
                    val msg = when {
                        isInitialInstall ->
                            "تم تثبيت وتجهيز الأداتين (yt-dlp$verLabel و FFmpeg) بنجاح."
                        updateStatus == YoutubeDL.UpdateStatus.DONE ->
                            "تم تحديث yt-dlp من الإنترنت إلى أحدث إصدار$verLabel، وFFmpeg جاهز."
                        else ->
                            "الأداتان محدّثتان بالفعل لأحدث إصدار$verLabel."
                    }
                    ToolSetupResult.Success(msg, currentStatus)
                },
                onFailure = { error ->
                    if (isInitialInstall) {
                        ToolSetupResult.Success(
                            message = "تم تثبيت الأداتين بنجاح (الإصدار المدمج)، وتعذر جلب التحديث من الإنترنت حاليًا.",
                            status = currentStatus
                        )
                    } else {
                        ToolSetupResult.Error(
                            message = mapToolError(error),
                            status = currentStatus
                        )
                    }
                }
            )
        } catch (e: Exception) {
            ToolSetupResult.Error(
                message = mapToolError(e),
                status = checkLocalTools()
            )
        }
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun mapToolError(e: Throwable): String {
        val raw = e.message?.lowercase().orEmpty()
        return when {
            "unknownhost" in raw || "connect" in raw || "timeout" in raw || "ssl" in raw ->
                "تعذر الاتصال بالخادم لتحديث الأداتين. تأكد من استقرار الإنترنت."
            "space" in raw || "enospc" in raw ->
                "المساحة التخزينية غير كافية لتثبيت الأداتين."
            else ->
                "حدث خطأ أثناء إعداد الأداتين: ${e.localizedMessage ?: "خطأ غير معروف"}"
        }
    }

    companion object {
        private const val KEY_TOOLS_INITIALIZED = "tools_initialized"
        private const val KEY_YTDLP_VERSION = "ytdlp_version"
    }
}
