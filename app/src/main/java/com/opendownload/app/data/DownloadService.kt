package com.opendownload.app.data

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.opendownload.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var downloader: VideoDownloader
    private lateinit var engineManager: EngineManager
    private lateinit var notificationHelper: DownloadNotificationHelper
    private var activeDownloadJob: Job? = null

    @Volatile
    private var isCancelRequested = false

    override fun onCreate() {
        super.onCreate()
        downloader = VideoDownloader(applicationContext)
        engineManager = EngineManager(applicationContext)
        notificationHelper = DownloadNotificationHelper(applicationContext)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START_DOWNLOAD -> {
                val url = intent.getStringExtra(EXTRA_URL).orEmpty()
                val qualityName = intent.getStringExtra(EXTRA_QUALITY).orEmpty()
                val quality = QualityOption.entries.firstOrNull { it.name == qualityName } ?: QualityOption.BEST

                if (DownloadRepository.state.value.isDownloading) {
                    return START_NOT_STICKY
                }

                val initialPhase = getString(R.string.download_starting)
                val initialNotification = notificationHelper.buildProgressNotification(0f, initialPhase)
                val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                } else {
                    0
                }
                // Always enter foreground immediately after startForegroundService() to avoid ANR/crash
                ServiceCompat.startForeground(
                    this,
                    DownloadNotificationHelper.NOTIFICATION_ID,
                    initialNotification,
                    serviceType
                )

                if (url.isBlank()) {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    stopSelf(startId)
                    return START_NOT_STICKY
                }

                isCancelRequested = false
                val processId = "od_${System.currentTimeMillis()}"
                DownloadRepository.startDownload(url, quality, processId, initialPhase)
                notificationHelper.resetThrottle()

                activeDownloadJob = serviceScope.launch {
                    engineManager.ensureInitializedIfPreviouslyInstalled()
                    val outcome = if (isCancelRequested) {
                        DownloadOutcome.Cancelled(getString(R.string.download_cancelled))
                    } else {
                        downloader.download(
                            url = url,
                            quality = quality,
                            processId = processId
                        ) { progress, phase ->
                            DownloadRepository.updateProgress(progress, phase)
                            notificationHelper.showProgress(progress, phase)
                        }
                    }

                    ServiceCompat.stopForeground(this@DownloadService, ServiceCompat.STOP_FOREGROUND_DETACH)
                    when (outcome) {
                        is DownloadOutcome.Success -> {
                            notificationHelper.showCompleted(
                                downloadedFilePath = outcome.downloadedFilePath,
                                isPlaylist = outcome.isPlaylist
                            )
                            DownloadRepository.completeSuccess(
                                phaseMessage = getString(R.string.download_complete_phase),
                                bannerMessage = getString(R.string.download_saved_banner)
                            )
                        }
                        is DownloadOutcome.Cancelled -> {
                            notificationHelper.showFailedOrCancelled(outcome.message)
                            DownloadRepository.completeCancelled(outcome.message)
                        }
                        is DownloadOutcome.Error -> {
                            notificationHelper.showFailedOrCancelled(outcome.message)
                            DownloadRepository.completeError(outcome.message)
                        }
                    }
                    activeDownloadJob = null
                    stopSelf(startId)
                }
            }

            ACTION_CANCEL_DOWNLOAD -> {
                isCancelRequested = true
                val processId = DownloadRepository.state.value.activeProcessId
                if (processId != null) {
                    downloader.cancel(processId)
                } else {
                    activeDownloadJob?.cancel()
                    stopSelf(startId)
                }
            }

            else -> {
                if (!DownloadRepository.state.value.isDownloading) {
                    stopSelf(startId)
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Keep the foreground download service running even when the app is swiped from Recents.
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ACTION_START_DOWNLOAD = "com.opendownload.app.action.START_DOWNLOAD"
        private const val ACTION_CANCEL_DOWNLOAD = "com.opendownload.app.action.CANCEL_DOWNLOAD"
        private const val EXTRA_URL = "extra_url"
        private const val EXTRA_QUALITY = "extra_quality"

        fun startDownload(context: Context, url: String, quality: QualityOption) {
            val intent = Intent(context, DownloadService::class.java).apply {
                action = ACTION_START_DOWNLOAD
                putExtra(EXTRA_URL, url)
                putExtra(EXTRA_QUALITY, quality.name)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun createCancelIntent(context: Context): Intent {
            return Intent(context, DownloadService::class.java).apply {
                action = ACTION_CANCEL_DOWNLOAD
            }
        }

        fun cancelDownload(context: Context) {
            context.startService(createCancelIntent(context))
        }
    }
}
