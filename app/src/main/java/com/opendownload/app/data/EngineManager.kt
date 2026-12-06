package com.opendownload.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.opendownload.app.R
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class EngineStatus(
    val isReady: Boolean = false,
    val engineVersion: String? = null
)

sealed interface EngineSetupResult {
    data class Success(val message: String, val status: EngineStatus) : EngineSetupResult
    data class Error(val message: String, val status: EngineStatus) : EngineSetupResult
}

class EngineManager(private val context: Context) {

    private val prefs = context.getSharedPreferences("open_download_prefs", Context.MODE_PRIVATE)

    @Volatile
    private var librariesInitializedInProcess = false

    fun isFirstLaunch(): Boolean {
        return !prefs.getBoolean(KEY_FIRST_LAUNCH_SHOWN, false)
    }

    fun markFirstLaunchShown() {
        prefs.edit().putBoolean(KEY_FIRST_LAUNCH_SHOWN, true).apply()
    }

    fun checkLocalEngine(): EngineStatus {
        val setupCompleted = prefs.getBoolean(KEY_ENGINE_INSTALLED, false)
        val version = prefs.getString(KEY_ENGINE_VERSION, null)
        val ready = setupCompleted && librariesInitializedInProcess

        return EngineStatus(
            isReady = ready,
            engineVersion = version
        )
    }

    suspend fun ensureInitializedIfPreviouslyInstalled(): EngineStatus = withContext(Dispatchers.IO) {
        val setupCompleted = prefs.getBoolean(KEY_ENGINE_INSTALLED, false)
        if (!setupCompleted) {
            return@withContext checkLocalEngine()
        }

        if (!librariesInitializedInProcess) {
            runCatching {
                YoutubeDL.getInstance().init(context)
                FFmpeg.getInstance().init(context)
                val version = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()
                if (!version.isNullOrBlank()) {
                    prefs.edit().putString(KEY_ENGINE_VERSION, version).apply()
                }
                librariesInitializedInProcess = true
            }.onFailure {
                librariesInitializedInProcess = false
            }
        }
        checkLocalEngine()
    }

    suspend fun installOrUpdateEngine(
        isInitialInstall: Boolean,
        onProgress: (Float, String) -> Unit
    ): EngineSetupResult = withContext(Dispatchers.IO) {
        if (!isNetworkAvailable()) {
            return@withContext EngineSetupResult.Error(
                message = context.getString(R.string.engine_no_internet),
                status = checkLocalEngine()
            )
        }

        try {
            onProgress(0.20f, context.getString(R.string.engine_init_env))
            YoutubeDL.getInstance().init(context)

            onProgress(0.45f, context.getString(R.string.engine_init_ffmpeg))
            FFmpeg.getInstance().init(context)
            librariesInitializedInProcess = true

            onProgress(
                0.70f,
                if (isInitialInstall) {
                    context.getString(R.string.engine_downloading)
                } else {
                    context.getString(R.string.engine_searching_update)
                }
            )
            val updateResult = runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
            }

            val latestVersion = runCatching { YoutubeDL.getInstance().version(context) }.getOrNull()

            updateResult.fold(
                onSuccess = { updateStatus ->
                    prefs.edit()
                        .putBoolean(KEY_ENGINE_INSTALLED, true)
                        .apply {
                            if (!latestVersion.isNullOrBlank()) {
                                putString(KEY_ENGINE_VERSION, latestVersion)
                            }
                        }
                        .apply()

                    val currentStatus = checkLocalEngine()
                    onProgress(1.0f, context.getString(R.string.engine_setup_done))
                    val verLabel = latestVersion?.let { " ($it)" } ?: ""
                    val msg = when {
                        isInitialInstall ->
                            context.getString(R.string.engine_install_success, verLabel)
                        updateStatus == YoutubeDL.UpdateStatus.DONE ->
                            context.getString(R.string.engine_update_success, verLabel)
                        else ->
                            context.getString(R.string.engine_already_latest, verLabel)
                    }
                    EngineSetupResult.Success(msg, currentStatus)
                },
                onFailure = { error ->
                    if (isInitialInstall) {
                        prefs.edit()
                            .putBoolean(KEY_ENGINE_INSTALLED, true)
                            .apply {
                                if (!latestVersion.isNullOrBlank()) {
                                    putString(KEY_ENGINE_VERSION, latestVersion)
                                }
                            }
                            .apply()
                        EngineSetupResult.Success(
                            message = context.getString(R.string.engine_install_fallback),
                            status = checkLocalEngine()
                        )
                    } else {
                        EngineSetupResult.Error(
                            message = mapEngineError(error),
                            status = checkLocalEngine()
                        )
                    }
                }
            )
        } catch (e: Exception) {
            EngineSetupResult.Error(
                message = mapEngineError(e),
                status = checkLocalEngine()
            )
        }
    }

    fun isNetworkAvailable(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun mapEngineError(e: Throwable): String {
        val raw = e.message?.lowercase().orEmpty()
        return when {
            "unknownhost" in raw || "connect" in raw || "timeout" in raw || "ssl" in raw ->
                context.getString(R.string.engine_err_network)
            "space" in raw || "enospc" in raw ->
                context.getString(R.string.engine_err_space)
            else ->
                context.getString(
                    R.string.engine_err_unknown,
                    e.localizedMessage ?: context.getString(R.string.unknown_error)
                )
        }
    }

    companion object {
        private const val KEY_ENGINE_INSTALLED = "engine_installed"
        private const val KEY_ENGINE_VERSION = "engine_version"
        private const val KEY_FIRST_LAUNCH_SHOWN = "first_launch_shown"
    }
}
