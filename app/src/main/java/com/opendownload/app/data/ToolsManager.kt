package com.opendownload.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class ToolsStatus(
    val isYtDlpInstalled: Boolean = false,
    val isFfmpegInstalled: Boolean = false,
    val ytDlpVersion: String? = null,
    val isReady: Boolean = false
)

sealed interface ToolSetupResult {
    data class Success(val message: String, val status: ToolsStatus) : ToolSetupResult
    data class Error(val message: String) : ToolSetupResult
}

class ToolsManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("open_download_prefs", Context.MODE_PRIVATE)

    fun checkLocalTools(): ToolsStatus {
        val setupCompleted = prefs.getBoolean(KEY_TOOLS_INITIALIZED, false)
        val ytDlpBinary = File(context.noBackupFilesDir, "youtubedl-android/packages/yt-dlp")
        val ffmpegLib = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")

        val ytDlpPresent = setupCompleted && ytDlpBinary.exists()
        val ffmpegPresent = setupCompleted && ffmpegLib.exists()
        val version = prefs.getString(KEY_YTDLP_VERSION, null)

        return ToolsStatus(
            isYtDlpInstalled = ytDlpPresent,
            isFfmpegInstalled = ffmpegPresent,
            ytDlpVersion = version,
            isReady = ytDlpPresent && ffmpegPresent
        )
    }

    suspend fun installOrUpdateTools(
        isInitialInstall: Boolean,
        onProgress: (Float, String) -> Unit
    ): ToolSetupResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext ToolSetupResult.Error("لا يوجد اتصال بالإنترنت. تحقق من الشبكة ثم أعد المحاولة.")
        }

        try {
            onProgress(0.15f, if (isInitialInstall) "جاري تهيئة بيئة yt-dlp..." else "جاري التحقق من yt-dlp...")
            YoutubeDL.getInstance().init(context)

            onProgress(0.40f, "جاري تهيئة أداة الدمج FFmpeg...")
            FFmpeg.getInstance().init(context)

            onProgress(0.65f, "جاري فحص وتنزيل أحدث إصدار من yt-dlp...")
            val updateStatus = YoutubeDL.getInstance().updateYoutubeDL(
                context,
                YoutubeDL.UpdateChannel.STABLE
            )

            val version = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
            prefs.edit()
                .putBoolean(KEY_TOOLS_INITIALIZED, true)
                .putString(KEY_YTDLP_VERSION, version)
                .apply()

            onProgress(1.0f, "اكتمل الإعداد بنجاح")
            val status = checkLocalTools()

            val msg = when {
                isInitialInstall -> "تم تثبيت وتجهيز الأداتين (yt-dlp و FFmpeg) بنجاح."
                updateStatus == YoutubeDL.UpdateStatus.DONE ->
                    "تم تحديث yt-dlp إلى أحدث إصدار${version?.let { " ($it)" } ?: ""}، وFFmpeg جاهز."
                else ->
                    "الأداتان محدّثتان بالفعل لأحدث إصدار${version?.let { " ($it)" } ?: ""}."
            }
            ToolSetupResult.Success(msg, status)
        } catch (e: Exception) {
            ToolSetupResult.Error(mapToolError(e))
        }
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun mapToolError(e: Exception): String {
        val raw = e.message?.lowercase().orEmpty()
        return when {
            "unknownhost" in raw || "connect" in raw || "timeout" in raw ->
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
