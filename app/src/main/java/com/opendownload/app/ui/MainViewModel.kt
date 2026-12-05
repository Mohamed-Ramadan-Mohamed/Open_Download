package com.opendownload.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.opendownload.app.data.DownloadOutcome
import com.opendownload.app.data.QualityOption
import com.opendownload.app.data.ToolSetupResult
import com.opendownload.app.data.ToolsManager
import com.opendownload.app.data.ToolsStatus
import com.opendownload.app.data.VideoDownloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val urlInput: String = "",
    val selectedQuality: QualityOption = QualityOption.BEST,
    val toolsStatus: ToolsStatus = ToolsStatus(),
    val isSettingUpTools: Boolean = false,
    val toolsProgress: Float = 0f,
    val toolsStatusMessage: String = "جاري فحص الأداتين...",
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadPhaseMessage: String = "",
    val bannerMessage: String? = null,
    val isBannerError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val toolsManager = ToolsManager(application)
    private val downloader = VideoDownloader(application)
    private var activeProcessId: String? = null

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        initializeToolsOnStart()
    }

    private fun initializeToolsOnStart() {
        viewModelScope.launch {
            val status = toolsManager.ensureInitializedIfPreviouslyInstalled()
            _uiState.update {
                it.copy(
                    toolsStatus = status,
                    toolsStatusMessage = formatToolsMessage(status)
                )
            }
        }
    }

    fun installOrUpdateTools(isInitialInstall: Boolean) {
        if (_uiState.value.isSettingUpTools || _uiState.value.isDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSettingUpTools = true,
                    toolsProgress = 0.05f,
                    toolsStatusMessage = if (isInitialInstall) "جاري بدء التثبيت..." else "جاري التحقق من التحديثات...",
                    bannerMessage = null,
                    isBannerError = false
                )
            }

            when (val result = toolsManager.installOrUpdateTools(isInitialInstall) { progress, msg ->
                _uiState.update {
                    it.copy(toolsProgress = progress, toolsStatusMessage = msg)
                }
            }) {
                is ToolSetupResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSettingUpTools = false,
                            toolsProgress = 1f,
                            toolsStatus = result.status,
                            toolsStatusMessage = formatToolsMessage(result.status),
                            bannerMessage = result.message,
                            isBannerError = false
                        )
                    }
                }
                is ToolSetupResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSettingUpTools = false,
                            toolsProgress = 0f,
                            toolsStatus = result.status,
                            toolsStatusMessage = formatToolsMessage(result.status),
                            bannerMessage = result.message,
                            isBannerError = true
                        )
                    }
                }
            }
        }
    }

    fun onUrlChange(newUrl: String) {
        _uiState.update { it.copy(urlInput = newUrl, bannerMessage = null) }
    }

    fun onQualitySelected(quality: QualityOption) {
        _uiState.update { it.copy(selectedQuality = quality) }
    }

    fun showInfoBanner(message: String, isError: Boolean = false) {
        _uiState.update { it.copy(bannerMessage = message, isBannerError = isError) }
    }

    fun startDownload() {
        val state = _uiState.value
        if (state.isDownloading || state.isSettingUpTools) return

        if (!state.toolsStatus.isReady) {
            _uiState.update {
                it.copy(
                    bannerMessage = "يرجى تثبيت الأداتين أولًا قبل بدء التحميل.",
                    isBannerError = true
                )
            }
            return
        }

        if (!downloader.isValidUrl(state.urlInput)) {
            _uiState.update {
                it.copy(
                    bannerMessage = "يرجى إدخال رابط فيديو صحيح يبدأ بـ http أو https.",
                    isBannerError = true
                )
            }
            return
        }

        if (!toolsManager.isNetworkAvailable()) {
            _uiState.update {
                it.copy(
                    bannerMessage = "لا يوجد اتصال بالإنترنت حاليًا.",
                    isBannerError = true
                )
            }
            return
        }

        val processId = "od_${System.currentTimeMillis()}"
        activeProcessId = processId

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isDownloading = true,
                    downloadProgress = 0f,
                    downloadPhaseMessage = "جاري بدء التحميل...",
                    bannerMessage = null,
                    isBannerError = false
                )
            }

            val outcome = downloader.download(
                url = state.urlInput,
                quality = state.selectedQuality,
                processId = processId
            ) { progress, phase ->
                _uiState.update {
                    it.copy(downloadProgress = progress, downloadPhaseMessage = phase)
                }
            }

            activeProcessId = null
            when (outcome) {
                is DownloadOutcome.Success -> {
                    _uiState.update {
                        it.copy(
                            isDownloading = false,
                            downloadProgress = 1f,
                            downloadPhaseMessage = "اكتمل التحميل والدمج",
                            bannerMessage = "تم الحفظ بنجاح في مجلد التنزيلات (Downloads/OpenDownload).",
                            isBannerError = false
                        )
                    }
                }
                is DownloadOutcome.Cancelled -> {
                    _uiState.update {
                        it.copy(
                            isDownloading = false,
                            downloadProgress = 0f,
                            downloadPhaseMessage = "",
                            bannerMessage = outcome.message,
                            isBannerError = false
                        )
                    }
                }
                is DownloadOutcome.Error -> {
                    _uiState.update {
                        it.copy(
                            isDownloading = false,
                            downloadProgress = 0f,
                            downloadPhaseMessage = "",
                            bannerMessage = outcome.message,
                            isBannerError = true
                        )
                    }
                }
            }
        }
    }

    fun cancelDownload() {
        activeProcessId?.let { downloader.cancel(it) }
    }

    fun dismissBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    private fun formatToolsMessage(status: ToolsStatus): String {
        return if (status.isReady) {
            "الأداتان جاهزتان${status.ytDlpVersion?.let { v -> " (yt-dlp $v)" } ?: ""}"
        } else {
            "الأداتان (yt-dlp و FFmpeg) غير مثبتتين محليًا بعد."
        }
    }
}
