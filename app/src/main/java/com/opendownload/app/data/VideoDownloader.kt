package com.opendownload.app.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Patterns
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class QualityOption(val label: String, val formatArg: String, val isAudioOnly: Boolean = false) {
    BEST("أفضل جودة", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"),
    HD_720("720p", "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/best[height<=720]/best"),
    SD_480("480p", "bestvideo[height<=480][ext=mp4]+bestaudio[ext=m4a]/best[height<=480]/best"),
    AUDIO_ONLY("صوت فقط (MP3)", "bestaudio/best", isAudioOnly = true)
}

sealed interface DownloadOutcome {
    data class Success(val outputFolder: String) : DownloadOutcome
    data class Cancelled(val message: String = "تم إلغاء التحميل.") : DownloadOutcome
    data class Error(val message: String) : DownloadOutcome
}

class VideoDownloader(private val context: Context) {

    fun isValidUrl(url: String): Boolean {
        val trimmed = url.trim()
        return trimmed.isNotEmpty() &&
            (trimmed.startsWith("http://") || trimmed.startsWith("https://")) &&
            Patterns.WEB_URL.matcher(trimmed).matches()
    }

    suspend fun download(
        url: String,
        quality: QualityOption,
        processId: String,
        onProgress: (progress: Float, phaseText: String) -> Unit
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        val targetDir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "OpenDownload"
        )
        if (!targetDir.exists() && !targetDir.mkdirs()) {
            return@withContext DownloadOutcome.Error("تعذر الوصول إلى مجلد التنزيلات. تحقق من صلاحيات التخزين.")
        }

        val request = YoutubeDLRequest(url.trim()).apply {
            addOption("-o", "${targetDir.absolutePath}/%(title).80s.%(ext)s")
            addOption("--no-mtime")
            addOption("-f", quality.formatArg)
            if (quality.isAudioOnly) {
                addOption("-x")
                addOption("--audio-format", "mp3")
                addOption("--audio-quality", "0")
            } else {
                addOption("--merge-output-format", "mp4")
            }
        }

        try {
            onProgress(0f, "جاري تحليل الرابط...")
            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                val normalized = (progress / 100f).coerceIn(0f, 1f)
                val phase = when {
                    line.contains("Merger", ignoreCase = true) ||
                        line.contains("ExtractAudio", ignoreCase = true) ||
                        line.contains("ffmpeg", ignoreCase = true) ->
                        "جاري الدمج والمعالجة عبر FFmpeg..."
                    progress > 0f -> {
                        val etaText = if (etaInSeconds > 0) " (متبقي ~${etaInSeconds}ث)" else ""
                        "جاري التحميل ${progress.toInt()}%$etaText"
                    }
                    else -> "جاري تجهيز البث..."
                }
                onProgress(normalized, phase)
            }

            MediaScannerConnection.scanFile(
                context,
                arrayOf(targetDir.absolutePath),
                null,
                null
            )
            DownloadOutcome.Success(targetDir.absolutePath)
        } catch (e: Exception) {
            val msg = e.message.orEmpty()
            if ("cancelled" in msg.lowercase() || "destroyed" in msg.lowercase() || "interrupted" in msg.lowercase()) {
                DownloadOutcome.Cancelled()
            } else {
                DownloadOutcome.Error(mapDownloadError(msg))
            }
        }
    }

    fun cancel(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    private fun mapDownloadError(raw: String): String {
        val lower = raw.lowercase()
        return when {
            "unsupported url" in lower ->
                "الرابط غير مدعوم أو غير صالح."
            "ffmpeg" in lower || "merger" in lower ->
                "فشل دمج الصوت والصورة عبر FFmpeg. جرّب جودة أخرى أو حدّث الأداتين."
            "network" in lower || "timed out" in lower || "unable to download" in lower || "urlopen" in lower ->
                "انقطع الاتصال بالشبكة أثناء التحميل. تحقق من الإنترنت وحاول مجددًا."
            "permission denied" in lower || "eacces" in lower ->
                "لا توجد صلاحية للكتابة في مجلد التنزيلات."
            "private video" in lower || "sign in" in lower ->
                "هذا الفيديو خاص أو يتطلب تسجيل الدخول."
            else ->
                "تعذر إتمام التحميل. تأكد من صحة الرابط والاتصال ثم أعد المحاولة."
        }
    }
}
