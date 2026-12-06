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
import java.util.Locale

enum class QualityOption(
    @StringRes val labelRes: Int? = null,
    val fixedLabel: String? = null,
    val heightLimit: Int? = null,
    val audioFormat: String? = null
) {
    BEST(labelRes = R.string.quality_best),
    UHD_4K(fixedLabel = "4K (2160p)", heightLimit = 2160),
    QHD_2K(fixedLabel = "2K (1440p)", heightLimit = 1440),
    FHD_1080(fixedLabel = "1080p", heightLimit = 1080),
    HD_720(fixedLabel = "720p", heightLimit = 720),
    SD_480(fixedLabel = "480p", heightLimit = 480),
    SD_360(fixedLabel = "360p", heightLimit = 360),
    SD_240(fixedLabel = "240p", heightLimit = 240),
    SD_144(fixedLabel = "144p", heightLimit = 144),
    AUDIO_MP3(labelRes = R.string.quality_audio_mp3, audioFormat = "mp3"),
    AUDIO_M4A(labelRes = R.string.quality_audio_m4a, audioFormat = "m4a");

    fun displayLabel(context: Context): String {
        return labelRes?.let { context.getString(it) } ?: fixedLabel.orEmpty()
    }

    fun buildFormatArg(appLang: String): String {
        return when (audioFormat) {
            "mp3" ->
                "bestaudio[language^=$appLang]/bestaudio[format_note*=original]/bestaudio/best"
            "m4a" ->
                "bestaudio[language^=$appLang][ext=m4a]/bestaudio[language^=$appLang]/" +
                    "bestaudio[format_note*=original][ext=m4a]/bestaudio[format_note*=original]/" +
                    "bestaudio[ext=m4a]/bestaudio/best"
            else -> {
                val h = heightLimit?.let { "[height<=$it]" } ?: ""
                "bestvideo$h+bestaudio[language^=$appLang]/" +
                    "bestvideo$h+bestaudio[format_note*=original]/" +
                    "bestvideo$h+bestaudio/" +
                    "best$h/best"
            }
        }
    }
}

sealed interface DownloadOutcome {
    data class Success(
        val outputFolder: String,
        val downloadedFilePath: String? = null,
        val isPlaylist: Boolean = false
    ) : DownloadOutcome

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

    private fun getNormalizedAppLanguage(): String {
        val lang = Locale.getDefault().language.lowercase(Locale.ROOT)
        return when (lang) {
            "in" -> "id"
            "iw" -> "he"
            "ji" -> "yi"
            "" -> "en"
            else -> lang
        }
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

        val appLang = getNormalizedAppLanguage()
        val formatArg = quality.buildFormatArg(appLang)

        val request = YoutubeDLRequest(url.trim()).apply {
            addOption("-o", "${targetDir.absolutePath}/%(playlist_title&{}/|)s%(title).80s.%(ext)s")
            addOption("--no-mtime")
            addOption("--windows-filenames")
            addOption("--socket-timeout", "30")
            addOption("-f", formatArg)
            if (quality.audioFormat != null) {
                addOption("-x")
                addOption("--audio-format", quality.audioFormat)
                addOption("--audio-quality", "0")
            } else {
                addOption("--merge-output-format", "mp4")
            }
        }

        var currentPlaylistIndex = 0
        var totalPlaylistCount = 0
        var destinationCount = 0
        var isDownloadingAudioStream = quality.audioFormat != null
        var lastDownloadedFilePath: String? = null

        try {
            onProgress(0f, context.getString(R.string.download_analyzing))
            YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
                val playlistMatch = PLAYLIST_ITEM_REGEX.find(line)
                if (playlistMatch != null) {
                    val newIndex = playlistMatch.groupValues[1].toIntOrNull() ?: currentPlaylistIndex
                    totalPlaylistCount = playlistMatch.groupValues[2].toIntOrNull() ?: totalPlaylistCount
                    if (newIndex != currentPlaylistIndex) {
                        currentPlaylistIndex = newIndex
                        destinationCount = 0
                        isDownloadingAudioStream = quality.audioFormat != null
                    }
                }

                if (line.contains("Downloading 1 format(s):", ignoreCase = true)) {
                    destinationCount = 0
                    isDownloadingAudioStream = quality.audioFormat != null
                }

                val destMatch = DESTINATION_REGEX.find(line)
                if (destMatch != null) {
                    val path = destMatch.groupValues[1].trim()
                    lastDownloadedFilePath = path
                    if (quality.audioFormat == null) {
                        destinationCount++
                        val ext = path.substringAfterLast('.', "").lowercase(Locale.ROOT)
                        isDownloadingAudioStream = ext in AUDIO_EXTENSIONS || destinationCount >= 2
                    }
                }

                val mergerMatch = MERGER_REGEX.find(line)
                if (mergerMatch != null) {
                    lastDownloadedFilePath = mergerMatch.groupValues[1].trim()
                }

                val extractAudioMatch = EXTRACT_AUDIO_REGEX.find(line)
                if (extractAudioMatch != null) {
                    lastDownloadedFilePath = extractAudioMatch.groupValues[1].trim()
                }

                val isMerging = line.contains("Merger", ignoreCase = true) ||
                    line.contains("ExtractAudio", ignoreCase = true) ||
                    line.contains("ffmpeg", ignoreCase = true)

                val normalized = when {
                    isMerging -> 0.95f
                    progress >= 0f -> (progress / 100f).coerceIn(0f, 1f)
                    else -> 0f
                }

                val mediaType = context.getString(
                    if (quality.audioFormat != null || isDownloadingAudioStream) {
                        R.string.media_type_audio
                    } else {
                        R.string.media_type_video
                    }
                )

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

            val finalFilePath = lastDownloadedFilePath?.takeIf { File(it).exists() }
            val pathsToScan = if (finalFilePath != null) {
                arrayOf(finalFilePath, targetDir.absolutePath)
            } else {
                arrayOf(targetDir.absolutePath)
            }
            MediaScannerConnection.scanFile(context, pathsToScan, null, null)

            DownloadOutcome.Success(
                outputFolder = targetDir.absolutePath,
                downloadedFilePath = finalFilePath,
                isPlaylist = totalPlaylistCount > 1
            )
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
        private val DESTINATION_REGEX = Regex("""\[download\]\s+Destination:\s+(.+)""")
        private val MERGER_REGEX = Regex("""\[Merger\]\s+Merging formats into\s+"(.+)"""")
        private val EXTRACT_AUDIO_REGEX = Regex("""\[ExtractAudio\]\s+Destination:\s+(.+)""")
        private val AUDIO_EXTENSIONS = setOf("m4a", "mp3", "opus", "ogg", "aac", "flac", "wav", "weba")
    }
}
