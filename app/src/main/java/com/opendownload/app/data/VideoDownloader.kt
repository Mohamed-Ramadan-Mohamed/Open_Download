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

enum class QualityOption(
    val label: String,
    val formatArg: String,
    val audioFormat: String? = null
) {
    BEST("أفضل جودة", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"),
    UHD_4K("4K (2160p)", "bestvideo[height<=2160][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=2160]+bestaudio/best[height<=2160]/best"),
    QHD_2K("2K (1440p)", "bestvideo[height<=1440][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1440]+bestaudio/best[height<=1440]/best"),
    FHD_1080("1080p", "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]/best"),
    HD_720("720p", "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720]/best"),
    SD_480("480p", "bestvideo[height<=480][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=480]+bestaudio/best[height<=480]/best"),
    SD_360("360p", "bestvideo[height<=360][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=360]+bestaudio/best[height<=360]/best"),
    SD_240("240p", "bestvideo[height<=240][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=240]+bestaudio/best[height<=240]/best"),
    SD_144("144p", "bestvideo[height<=144][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=144]+bestaudio/best[height<=144]/best"),
    AUDIO_MP3("صوت (MP3)", "bestaudio/best", audioFormat = "mp3"),
    AUDIO_M4A("صوت (M4A)", "bestaudio[ext=m4a]/bestaudio/best", audioFormat = "m4a")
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
            addOption("--no-playlist")
            addOption("--windows-filenames")
            addOption("--socket-timeout", "30")
            addOption("-f", quality.formatArg)
            if (quality.audioFormat != null) {
                addOption("-x")
                addOption("--audio-format", quality.audioFormat)
                addOption("--audio-quality", "0")
            } else {
                addOption("--merge-output-format", "mp4")
            }
        }

        try {
            onProgress(0f, "جاري تحليل الرابط...")
            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                val isMerging = line.contains("Merger", ignoreCase = true) ||
                    line.contains("ExtractAudio", ignoreCase = true) ||
                    line.contains("ffmpeg", ignoreCase = true)

                val normalized = when {
                    isMerging -> 0.95f
                    progress >= 0f -> (progress / 100f).coerceIn(0f, 1f)
                    else -> 0f
                }
                val phase = when {
                    isMerging -> "جاري الدمج والمعالجة عبر FFmpeg..."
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
                "تعذر إتمام التحميل: ${raw.lineSequence().lastOrNull()?.take(120) ?: "تأكد من صحة الرابط والاتصال"}"
        }
    }
}
