package com.opendownload.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class DownloadState(
    val urlInput: String = "",
    val selectedQuality: QualityOption = QualityOption.BEST,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadPhaseMessage: String = "",
    val activeProcessId: String? = null,
    val bannerMessage: String? = null,
    val isBannerError: Boolean = false
)

object DownloadRepository {
    private val _state = MutableStateFlow(DownloadState())
    val state: StateFlow<DownloadState> = _state.asStateFlow()

    fun updateUrl(url: String) {
        _state.update { it.copy(urlInput = url, bannerMessage = null) }
    }

    fun updateQuality(quality: QualityOption) {
        _state.update { it.copy(selectedQuality = quality) }
    }

    fun showBanner(message: String, isError: Boolean) {
        _state.update { it.copy(bannerMessage = message, isBannerError = isError) }
    }

    fun dismissBanner() {
        _state.update { it.copy(bannerMessage = null) }
    }

    fun startDownload(url: String, quality: QualityOption, processId: String, initialPhase: String) {
        _state.update {
            it.copy(
                urlInput = url,
                selectedQuality = quality,
                isDownloading = true,
                downloadProgress = 0f,
                downloadPhaseMessage = initialPhase,
                activeProcessId = processId,
                bannerMessage = null,
                isBannerError = false
            )
        }
    }

    fun updateProgress(progress: Float, phaseMessage: String) {
        _state.update {
            it.copy(
                downloadProgress = progress,
                downloadPhaseMessage = phaseMessage
            )
        }
    }

    fun completeSuccess(phaseMessage: String, bannerMessage: String) {
        _state.update {
            it.copy(
                isDownloading = false,
                downloadProgress = 1f,
                downloadPhaseMessage = phaseMessage,
                activeProcessId = null,
                bannerMessage = bannerMessage,
                isBannerError = false
            )
        }
    }

    fun completeCancelled(message: String) {
        _state.update {
            it.copy(
                isDownloading = false,
                downloadProgress = 0f,
                downloadPhaseMessage = "",
                activeProcessId = null,
                bannerMessage = message,
                isBannerError = false
            )
        }
    }

    fun completeError(message: String) {
        _state.update {
            it.copy(
                isDownloading = false,
                downloadProgress = 0f,
                downloadPhaseMessage = "",
                activeProcessId = null,
                bannerMessage = message,
                isBannerError = true
            )
        }
    }
}
