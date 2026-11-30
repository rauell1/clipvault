package com.clipvault.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.clipvault.app.MainActivity
import com.clipvault.app.R
import com.clipvault.app.data.model.MediaKind

/** Builds the download progress / result notifications. */
object NotificationHelper {

    const val CHANNEL_DOWNLOADS = "downloads"
    const val CHANNEL_UPDATES = "updates"

    const val NOTIFICATION_ID_PROGRESS = 7001
    const val NOTIFICATION_ID_RESULT = 7002
    const val NOTIFICATION_ID_UPDATE = 7003
    const val NOTIFICATION_ID_ENGINE = 7004

    fun ensureChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val downloads = NotificationChannel(
            CHANNEL_DOWNLOADS,
            context.getString(R.string.channel_downloads),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = context.getString(R.string.channel_downloads_desc)
            setShowBadge(false)
            enableVibration(false)
        }
        val updates = NotificationChannel(
            CHANNEL_UPDATES,
            "App updates",
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = "ClipVault release notifications"
            setShowBadge(true)
        }
        manager.createNotificationChannel(downloads)
        manager.createNotificationChannel(updates)
    }

    fun buildProgress(
        context: Context,
        title: String,
        progress: Int,
        etaSeconds: Long,
        kind: MediaKind,
    ): Notification {
        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(MainActivity.EXTRA_NAVIGATE_TO, "download")
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val cancelIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, DownloadService::class.java).apply {
                action = DownloadService.ACTION_CANCEL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val etaText = when {
            etaSeconds > 0 -> " · ${formatEta(etaSeconds)} left"
            else -> ""
        }
        val kindLabel = if (kind == MediaKind.AUDIO) "Audio" else "Video"

        return NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(title.ellipsize(48))
            .setContentText("$kindLabel · $progress%$etaText")
            .setContentIntent(openApp)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(100, progress.coerceIn(0, 100), progress <= 0)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, context.getString(R.string.notif_cancel), cancelIntent)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun buildResult(
        context: Context,
        title: String,
        success: Boolean,
        savedName: String?,
        fileUri: String?,
        mimeType: String?,
        message: String?,
    ): Notification {
        val openIntent = if (success && fileUri != null) {
            val uri = Uri.parse(fileUri)
            PendingIntent.getActivity(
                context,
                2,
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mimeType ?: "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        } else {
            PendingIntent.getActivity(
                context,
                3,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    putExtra(MainActivity.EXTRA_NAVIGATE_TO, "download")
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(R.drawable.ic_stat_download)
            .setContentTitle(if (success) "Saved · $title".ellipsize(52) else "Could not save")
            .setContentText(
                (if (success) savedName ?: title else message ?: "The download failed.").ellipsize(90)
            )
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    if (success) savedName ?: title else message ?: "The download failed.",
                ),
            )
            .setAutoCancel(true)
            .setContentIntent(openIntent)

        if (success && fileUri != null) {
            builder.addAction(0, context.getString(R.string.action_open_file), openIntent)
        }

        return builder.build()
    }

    fun notifyResult(context: Context, notification: Notification) {
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_RESULT, notification)
        }
    }

    private fun String.ellipsize(max: Int): String =
        if (length <= max) this else take(max - 1).trimEnd() + "…"

    fun formatEta(seconds: Long): String {
        if (seconds <= 0) return ""
        val minutes = seconds / 60
        val remaining = seconds % 60
        return if (minutes > 0) "${minutes}m ${remaining}s" else "${remaining}s"
    }
}
