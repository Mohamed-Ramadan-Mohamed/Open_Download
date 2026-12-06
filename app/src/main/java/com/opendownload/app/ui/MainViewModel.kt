package com.opendownload.app.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.opendownload.app.R
import com.opendownload.app.data.AppUpdateChecker
import com.opendownload.app.data.DownloadRepository
import com.opendownload.app.data.DownloadService
import com.opendownload.app.data.EngineManager
import com.opendownload.app.data.EngineSetupResult
import com.opendownload.app.data.EngineStatus
import com.opendownload.app.data.QualityOption
import com.opendownload.app.data.VideoDownloader
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MainUiState(
    val urlInput: String = "",
    val selectedQuality: QualityOption = QualityOption.BEST,
    val engineStatus: EngineStatus = EngineStatus(),
    val isSettingUpEngine: Boolean = false,
    val engineProgress: Float = 0f,
    val engineStatusMessage: String = "",
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val downloadPhaseMessage: String = "",
    val bannerMessage: String? = null,
    val isBannerError: Boolean = false,
    val showWelcomeDialog: Boolean = false
)

private data class EngineUiState(
    val engineStatus: EngineStatus = EngineStatus(),
    val isSettingUpEngine: Boolean = false,
    val engineProgress: Float = 0f,
    val engineStatusMessage: String = "",
    val showWelcomeDialog: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val engineManager = EngineManager(application)
    private val downloader = VideoDownloader(application)

    private val _engineUiState = MutableStateFlow(
        EngineUiState(
            engineStatusMessage = application.getString(R.string.engine_checking),
            showWelcomeDialog = engineManager.isFirstLaunch()
        )
    )

    val uiState: StateFlow<MainUiState> = combine(
        DownloadRepository.state,
        _engineUiState
    ) { downloadState, engineState ->
        MainUiState(
            urlInput = downloadState.urlInput,
            selectedQuality = downloadState.selectedQuality,
            engineStatus = engineState.engineStatus,
            isSettingUpEngine = engineState.isSettingUpEngine,
            engineProgress = engineState.engineProgress,
            engineStatusMessage = engineState.engineStatusMessage,
            isDownloading = downloadState.isDownloading,
            downloadProgress = downloadState.downloadProgress,
            downloadPhaseMessage = downloadState.downloadPhaseMessage,
            bannerMessage = downloadState.bannerMessage,
            isBannerError = downloadState.isBannerError,
            showWelcomeDialog = engineState.showWelcomeDialog
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = MainUiState(
            engineStatusMessage = application.getString(R.string.engine_checking),
            showWelcomeDialog = _engineUiState.value.showWelcomeDialog
        )
    )

    init {
        initializeEngineOnStart()
        AppUpdateChecker.checkSilently(application)
    }

    private fun initializeEngineOnStart() {
        viewModelScope.launch {
            val status = engineManager.ensureInitializedIfPreviouslyInstalled()
            _engineUiState.update {
                it.copy(
                    engineStatus = status,
                    engineStatusMessage = formatEngineMessage(status)
                )
            }
        }
    }

    fun dismissWelcomeDialog() {
        engineManager.markFirstLaunchShown()
        _engineUiState.update { it.copy(showWelcomeDialog = false) }
    }

    fun installOrUpdateEngine(isInitialInstall: Boolean) {
        if (_engineUiState.value.isSettingUpEngine || DownloadRepository.state.value.isDownloading) return

        val app = getApplication<Application>()
        viewModelScope.launch {
            DownloadRepository.dismissBanner()
            _engineUiState.update {
                it.copy(
                    isSettingUpEngine = true,
                    engineProgress = 0.05f,
                    engineStatusMessage = app.getString(
                        if (isInitialInstall) R.string.engine_starting_install else R.string.engine_checking_updates
                    )
                )
            }

            when (val result = engineManager.installOrUpdateEngine(isInitialInstall) { progress, msg ->
                _engineUiState.update {
                    it.copy(engineProgress = progress, engineStatusMessage = msg)
                }
            }) {
                is EngineSetupResult.Success -> {
                    _engineUiState.update {
                        it.copy(
                            isSettingUpEngine = false,
                            engineProgress = 1f,
                            engineStatus = result.status,
                            engineStatusMessage = formatEngineMessage(result.status)
                        )
                    }
                    DownloadRepository.showBanner(result.message, isError = false)
                }
                is EngineSetupResult.Error -> {
                    _engineUiState.update {
                        it.copy(
                            isSettingUpEngine = false,
                            engineProgress = 0f,
                            engineStatus = result.status,
                            engineStatusMessage = formatEngineMessage(result.status)
                        )
                    }
                    DownloadRepository.showBanner(result.message, isError = true)
                }
            }
        }
    }

    fun onUrlChange(newUrl: String) {
        DownloadRepository.updateUrl(newUrl)
    }

    fun onQualitySelected(quality: QualityOption) {
        DownloadRepository.updateQuality(quality)
    }

    fun showInfoBanner(message: String, isError: Boolean = false) {
        DownloadRepository.showBanner(message, isError)
    }

    fun startDownload() {
        val state = uiState.value
        if (state.isDownloading || state.isSettingUpEngine) return

        val app = getApplication<Application>()
        if (!state.engineStatus.isReady) {
            DownloadRepository.showBanner(app.getString(R.string.err_install_engine_first), isError = true)
            return
        }

        if (!downloader.isValidUrl(state.urlInput)) {
            DownloadRepository.showBanner(app.getString(R.string.err_invalid_url), isError = true)
            return
        }

        if (!engineManager.isNetworkAvailable()) {
            DownloadRepository.showBanner(app.getString(R.string.err_no_internet), isError = true)
            return
        }

        DownloadService.startDownload(app, state.urlInput, state.selectedQuality)
    }

    fun cancelDownload() {
        DownloadService.cancelDownload(getApplication())
    }

    fun dismissBanner() {
        DownloadRepository.dismissBanner()
    }

    private fun formatEngineMessage(status: EngineStatus): String {
        val app = getApplication<Application>()
        return if (status.isReady) {
            val ready = app.getString(R.string.engine_ready)
            val version = status.engineVersion?.let { " (yt-dlp $it)" } ?: ""
            "$ready$version"
        } else {
            app.getString(R.string.engine_not_installed)
        }
    }
}
