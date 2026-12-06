package com.opendownload.app.data

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.app.NotificationManagerCompat
import com.opendownload.app.R

class AppUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val apkUrl = intent.getStringExtra(EXTRA_APK_URL)?.trim().orEmpty()
        val apkName = intent.getStringExtra(EXTRA_APK_NAME)?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: "OpenDownload-update.apk"

        if (!apkUrl.startsWith("https://") && !apkUrl.startsWith("http://")) return

        runCatching {
            NotificationManagerCompat.from(context).cancel(DownloadNotificationHelper.UPDATE_NOTIFICATION_ID)
        }

        runCatching {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager ?: return
            val request = DownloadManager.Request(Uri.parse(apkUrl)).apply {
                setTitle(apkName)
                setDescription(context.getString(R.string.update_downloading_desc))
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, apkName)
                setMimeType("application/vnd.android.package-archive")
                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }
            dm.enqueue(request)
        }
    }

    companion object {
        private const val EXTRA_APK_URL = "extra_apk_url"
        private const val EXTRA_APK_NAME = "extra_apk_name"

        fun createIntent(context: Context, apkUrl: String, apkFileName: String): Intent {
            return Intent(context, AppUpdateReceiver::class.java).apply {
                putExtra(EXTRA_APK_URL, apkUrl)
                putExtra(EXTRA_APK_NAME, apkFileName)
            }
        }
    }
}
