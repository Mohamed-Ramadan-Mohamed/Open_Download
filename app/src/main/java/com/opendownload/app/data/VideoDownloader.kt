package com.opendownload.app.data

import android.content.Context
import android.media.MediaScannerConnection
import android.os.Environment
import android.util.Patterns
import androidx.annotation.StringRes
import com.opendownload.app.R
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class QualityOption(
    @StringRes val labelRes: Int? = null,
    val fixedLabel: String? = null,
    val formatArg: String,
    val audioFormat: String? = null
) {
    BEST(labelRes = R.string.quality_best, formatArg = "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best"),
    UHD_4K(fixedLabel = "4K (2160p)", formatArg = "bestvideo[height<=2160][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=2160]+bestaudio/best[height<=2160]/best"),
    QHD_2K(fixedLabel = "2K (1440p)", formatArg = "bestvideo[height<=1440][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1440]+bestaudio/best[height<=1440]/best"),
    FHD_1080(fixedLabel = "1080p", formatArg = "bestvideo[height<=1080][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=1080]+bestaudio/best[height<=1080]/best"),
    HD_720(fixedLabel = "720p", formatArg = "bestvideo[height<=720][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=720]+bestaudio/best[height<=720]/best"),
    SD_480(fixedLabel = "480p", formatArg = "bestvideo[height<=480][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=480]+bestaudio/best[height<=480]/best"),
    SD_360(fixedLabel = "360p", formatArg = "bestvideo[height<=360][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=360]+bestaudio/best[height<=360]/best"),
    SD_240(fixedLabel = "240p", formatArg = "bestvideo[height<=240][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=240]+bestaudio/best[height<=240]/best"),
    SD_144(fixedLabel = "144p", formatArg = "bestvideo[height<=144][ext=mp4]+bestaudio[ext=m4a]/bestvideo[height<=144]+bestaudio/best[height<=144]/best"),
    AUDIO_MP3(labelRes = R.string.quality_audio_mp3, formatArg = "bestaudio/best", audioFormat = "mp3"),
    AUDIO_M4A(labelRes = R.string.quality_audio_m4a, formatArg = "bestaudio[ext=m4a]/bestaudio/best", audioFormat = "m4a");

    fun displayLabel(context: Context): String {
        return labelRes?.let { context.getString(it) } ?: fixedLabel.orEmpty()
    }
}

sealed interface DownloadOutcome {
    data class Success(val outputFolder: String) : DownloadOutcome
    data class Cancelled(val message: String) : DownloadOutcome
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
            return@withContext DownloadOutcome.Error(context.getString(R.string.err_storage_access))
        }

        val request = YoutubeDLRequest(url.trim()).apply {
            addOption("-o", "${targetDir.absolutePath}/%(title).80s.%(ext)s")
            addOption("--no-mtime")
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

        val mediaType = context.getString(
            if (quality.audioFormat != null) R.string.media_type_audio else R.string.media_type_video
        )
        var currentPlaylistIndex = 0
        var totalPlaylistCount = 0

        try {
            onProgress(0f, context.getString(R.string.download_analyzing))
            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                val playlistMatch = PLAYLIST_ITEM_REGEX.find(line)
                if (playlistMatch != null) {
                    currentPlaylistIndex = playlistMatch.groupValues[1].toIntOrNull() ?: currentPlaylistIndex
                    totalPlaylistCount = playlistMatch.groupValues[2].toIntOrNull() ?: totalPlaylistCount
                }

                val isMerging = line.contains("Merger", ignoreCase = true) ||
                    line.contains("ExtractAudio", ignoreCase = true) ||
                    line.contains("ffmpeg", ignoreCase = true)

                val normalized = when {
                    isMerging -> 0.95f
                    progress >= 0f -> (progress / 100f).coerceIn(0f, 1f)
                    else -> 0f
                }

                val basePhase = when {
                    isMerging -> context.getString(R.string.download_merging)
                    progress > 0f -> {
                        val etaText = formatEta(etaInSeconds)
                        context.getString(
                            R.string.phase_downloading_progress,
                            mediaType,
                            progress.toInt().coerceIn(0, 100),
                            etaText
                        )
                    }
                    else -> context.getString(R.string.download_preparing)
                }

                val phase = if (totalPlaylistCount > 1 && currentPlaylistIndex > 0) {
                    val playlistPrefix = context.getString(
                        R.string.playlist_item_progress,
                        currentPlaylistIndex,
                        totalPlaylistCount
                    )
                    "$playlistPrefix • $basePhase"
                } else {
                    basePhase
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
                DownloadOutcome.Cancelled(context.getString(R.string.download_cancelled))
            } else {
                DownloadOutcome.Error(mapDownloadError(msg))
            }
        }
    }

    fun cancel(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    private fun formatEta(etaInSeconds: Long): String {
        if (etaInSeconds <= 0L) return ""
        return if (etaInSeconds >= 60L) {
            val minutes = etaInSeconds / 60L
            val seconds = etaInSeconds % 60L
            context.getString(R.string.eta_minutes_seconds, minutes, seconds)
        } else {
            context.getString(R.string.eta_seconds, etaInSeconds)
        }
    }

    private fun mapDownloadError(raw: String): String {
        val lower = raw.lowercase()
        return when {
            "unsupported url" in lower ->
                context.getString(R.string.err_unsupported_url)
            "ffmpeg" in lower || "merger" in lower ->
                context.getString(R.string.err_ffmpeg_merge)
            "network" in lower || "timed out" in lower || "unable to download" in lower || "urlopen" in lower ->
                context.getString(R.string.err_network_interrupted)
            "permission denied" in lower || "eacces" in lower ->
                context.getString(R.string.err_permission_denied)
            "private video" in lower || "sign in" in lower ->
                context.getString(R.string.err_private_video)
            else ->
                context.getString(
                    R.string.err_download_failed,
                    raw.lineSequence().lastOrNull()?.take(120) ?: context.getString(R.string.err_check_url)
                )
        }
    }

    companion object {
        private val PLAYLIST_ITEM_REGEX = Regex(
            """Downloading\s+(?:item|video)\s+(\d+)\s+of\s+(\d+)""",
            RegexOption.IGNORE_CASE
        )
    }
}
