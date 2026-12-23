package com.example.engine

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.Formatters

object DownloadNotificationHelper {
    const val CHANNEL_DOWNLOADS = "voltdm_downloads"
    const val CHANNEL_FLOATING = "voltdm_floating"
    const val FLOATING_NOTIFICATION_ID = 7001

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            val downloadChannel = NotificationChannel(
                CHANNEL_DOWNLOADS,
                context.getString(R.string.notif_channel_downloads),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_downloads_desc)
                setShowBadge(false)
            }
            val floatingChannel = NotificationChannel(
                CHANNEL_FLOATING,
                context.getString(R.string.notif_channel_floating),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notif_channel_floating_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(downloadChannel)
            nm.createNotificationChannel(floatingChannel)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun buildFloatingServiceNotification(
        context: Context,
        activeCount: Int,
        totalSpeedBytesPerSec: Long
    ): Notification {
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val statusText = if (activeCount > 0) {
            "$activeCount active • ${Formatters.formatSpeed(totalSpeedBytesPerSec)}"
        } else {
            "Floating capture ready • Tap to open VoltDM"
        }
        return NotificationCompat.Builder(context, CHANNEL_FLOATING)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("VoltDM Floating Monitor")
            .setContentText(statusText)
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    fun notifyProgress(
        context: Context,
        taskId: Long,
        fileName: String,
        downloaded: Long,
        total: Long,
        speed: Long
    ) {
        if (!canPostNotifications(context)) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_task_id", taskId)
        }
        val pi = PendingIntent.getActivity(
            context,
            taskId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val indeterminate = total <= 0
        val progress = if (total > 0) ((downloaded * 100L) / total).toInt().coerceIn(0, 100) else 0
        val text = if (total > 0) {
            "$progress% • ${Formatters.formatBytes(downloaded)} / ${Formatters.formatBytes(total)} • ${Formatters.formatSpeed(speed)}"
        } else {
            "${Formatters.formatBytes(downloaded)} • ${Formatters.formatSpeed(speed)}"
        }

        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(fileName)
            .setContentText(text)
            .setProgress(100, progress, indeterminate)
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(10000 + taskId.toInt(), notif)
        }
    }

    fun notifyComplete(
        context: Context,
        taskId: Long,
        fileName: String,
        totalBytes: Long,
        vibrate: Boolean
    ) {
        if (vibrate) {
            runCatching {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator?.vibrate(90)
                }
            }
        }
        if (!canPostNotifications(context)) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_task_id", taskId)
        }
        val pi = PendingIntent.getActivity(
            context,
            20000 + taskId.toInt(),
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_DOWNLOADS)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("Download complete")
            .setContentText("$fileName (${Formatters.formatBytes(totalBytes)})")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(10000 + taskId.toInt(), notif)
        }
    }

    fun cancelNotification(context: Context, taskId: Long) {
        runCatching {
            NotificationManagerCompat.from(context).cancel(10000 + taskId.toInt())
        }
    }
}
