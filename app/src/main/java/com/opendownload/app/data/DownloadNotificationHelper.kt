package com.opendownload.app.data

import android.Manifest
import android.app.DownloadManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.opendownload.app.MainActivity
import com.opendownload.app.R
import java.io.File
import java.util.Locale

class DownloadNotificationHelper(private val context: Context) {

    private var lastPercent = -1
    private var lastPhase = ""

    init {
        createChannels()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            val progressChannel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(progressChannel)

            val updateChannel = NotificationChannel(
                CHANNEL_ID_UPDATES,
                context.getString(R.string.notif_update_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notif_update_channel_desc)
            }
            manager.createNotificationChannel(updateChannel)
        }
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun contentIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MainActivity.EXTRA_FROM_NOTIFICATION, true)
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_APP,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun cancelDownloadIntent(): PendingIntent {
        val intent = DownloadService.createCancelIntent(context)
        return PendingIntent.getService(
            context,
            REQUEST_CODE_CANCEL,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun openDownloadedFileIntent(downloadedFilePath: String?, isPlaylist: Boolean): PendingIntent {
        if (!isPlaylist && !downloadedFilePath.isNullOrBlank()) {
            val file = File(downloadedFilePath)
            if (file.exists()) {
                val uri = runCatching {
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file
                    )
                }.getOrNull()

                if (uri != null) {
                    val ext = file.extension.lowercase(Locale.ROOT)
                    val mimeType = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                        ?: if (ext in setOf("mp3", "m4a", "aac", "ogg", "opus", "flac", "wav")) {
                            "audio/*"
                        } else {
                            "video/*"
                        }

                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, mimeType)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    return PendingIntent.getActivity(
                        context,
                        REQUEST_CODE_OPEN_DOWNLOADED,
                        viewIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                }
            }
        }

        val downloadsIntent = Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE_OPEN_DOWNLOADED,
            downloadsIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun buildProgressNotification(progress: Float, phaseText: String): Notification {
        val percent = (progress * 100).toInt().coerceIn(0, 100)
        val indeterminate = percent == 0 || phaseText.contains("FFmpeg", ignoreCase = true)
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(phaseText)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(100, percent, indeterminate)
            .setContentIntent(contentIntent())
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                context.getString(R.string.cancel),
                cancelDownloadIntent()
            )

        if (percent > 0) {
            builder.setSubText("$percent%")
        }

        return builder.build()
    }

    fun showProgress(progress: Float, phaseText: String) {
        if (!hasNotificationPermission()) return

        val percent = (progress * 100).toInt().coerceIn(0, 100)
        if (percent == lastPercent && phaseText == lastPhase) return
        lastPercent = percent
        lastPhase = phaseText

        val notification = buildProgressNotification(progress, phaseText)
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun showCompleted(downloadedFilePath: String? = null, isPlaylist: Boolean = false) {
        resetThrottle()
        if (!hasNotificationPermission()) return

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.notif_completed))
            .setOngoing(false)
            .setAutoCancel(true)
            .setProgress(0, 0, false)
            .setContentIntent(openDownloadedFileIntent(downloadedFilePath, isPlaylist))
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun showFailedOrCancelled(message: String) {
        resetThrottle()
        if (!hasNotificationPermission()) return

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(message)
            .setOngoing(false)
            .setAutoCancel(true)
            .setProgress(0, 0, false)
            .setContentIntent(contentIntent())
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        }
    }

    fun showUpdateAvailable(versionName: String, apkUrl: String, apkFileName: String) {
        if (!hasNotificationPermission()) return

        val updateIntent = AppUpdateReceiver.createIntent(context, apkUrl, apkFileName)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE_UPDATE,
            updateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID_UPDATES)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.app_name))
            .setContentText(context.getString(R.string.update_available_notif, versionName))
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(UPDATE_NOTIFICATION_ID, notification)
        }
    }

    fun resetThrottle() {
        lastPercent = -1
        lastPhase = ""
    }

    companion object {
        private const val CHANNEL_ID = "open_download_progress"
        private const val CHANNEL_ID_UPDATES = "open_download_updates"
        const val NOTIFICATION_ID = 1001
        const val UPDATE_NOTIFICATION_ID = 1002
        private const val REQUEST_CODE_OPEN_APP = 0
        private const val REQUEST_CODE_CANCEL = 1
        private const val REQUEST_CODE_OPEN_DOWNLOADED = 2
        private const val REQUEST_CODE_UPDATE = 3
    }
}
