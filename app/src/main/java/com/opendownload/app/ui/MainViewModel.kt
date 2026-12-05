package com.opendownload.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.opendownload.app.data.DownloadNotificationHelper
import com.opendownload.app.data.DownloadOutcome
import com.opendownload.app.data.EngineManager
import com.opendownload.app.data.EngineSetupResult
import com.opendownload.app.data.EngineStatus
import com.opendownload.app.data.QualityOption
import com.opendownload.app.data.VideoDownloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val urlInput: String = "",
    val selectedQuality: QualityOption = QualityOption.BEST,
    val engineStatus: EngineStatus = EngineStatus(),
    val isSettingUpEngine: Boolean = false,
    val engineProgress: Float = 0f,
    val engineStatusMessage: String = "جاري فحص المحرك...",
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadPhaseMessage: String = "",
    val bannerMessage: String? = null,
    val isBannerError: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val engineManager = EngineManager(application)
    private val downloader = VideoDownloader(application)
    private val notificationHelper = DownloadNotificationHelper(application)
    private var activeProcessId: String? = null

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    init {
        initializeEngineOnStart()
    }

    private fun initializeEngineOnStart() {
        viewModelScope.launch {
            val status = engineManager.ensureInitializedIfPreviouslyInstalled()
            _uiState.update {
                it.copy(
                    engineStatus = status,
                    engineStatusMessage = formatEngineMessage(status)
                )
            }
        }
    }

    fun installOrUpdateEngine(isInitialInstall: Boolean) {
        if (_uiState.value.isSettingUpEngine || _uiState.value.isDownloading) return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isSettingUpEngine = true,
                    engineProgress = 0.05f,
                    engineStatusMessage = if (isInitialInstall) "جاري بدء التثبيت..." else "جاري التحقق من التحديثات...",
                    bannerMessage = null,
                    isBannerError = false
                )
            }

            when (val result = engineManager.installOrUpdateEngine(isInitialInstall) { progress, msg ->
                _uiState.update {
                    it.copy(engineProgress = progress, engineStatusMessage = msg)
                }
            }) {
                is EngineSetupResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isSettingUpEngine = false,
                            engineProgress = 1f,
                            engineStatus = result.status,
                            engineStatusMessage = formatEngineMessage(result.status),
                            bannerMessage = result.message,
                            isBannerError = false
                        )
                    }
                }
                is EngineSetupResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isSettingUpEngine = false,
                            engineProgress = 0f,
                            engineStatus = result.status,
                            engineStatusMessage = formatEngineMessage(result.status),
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
        if (state.isDownloading || state.isSettingUpEngine) return

        if (!state.engineStatus.isReady) {
            _uiState.update {
                it.copy(
                    bannerMessage = "يرجى تثبيت المحرك أولًا قبل بدء التحميل.",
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

        if (!engineManager.isNetworkAvailable()) {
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
            notificationHelper.showProgress(0f, "جاري بدء التحميل...")

            val outcome = downloader.download(
                url = state.urlInput,
                quality = state.selectedQuality,
                processId = processId
            ) { progress, phase ->
                _uiState.update {
                    it.copy(downloadProgress = progress, downloadPhaseMessage = phase)
                }
                notificationHelper.showProgress(progress, phase)
            }

            activeProcessId = null
            when (outcome) {
                is DownloadOutcome.Success -> {
                    notificationHelper.showCompleted()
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
                    notificationHelper.showFailedOrCancelled(outcome.message)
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
                    notificationHelper.showFailedOrCancelled(outcome.message)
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

    private fun formatEngineMessage(status: EngineStatus): String {
        return if (status.isReady) {
            "المحرك جاهز${status.engineVersion?.let { v -> " (yt-dlp $v)" } ?: ""}"
        } else {
            "المحرك غير مثبت محليًا بعد."
        }
    }
}
