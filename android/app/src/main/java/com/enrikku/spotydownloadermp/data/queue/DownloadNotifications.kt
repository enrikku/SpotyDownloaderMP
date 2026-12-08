package com.enrikku.spotydownloadermp.data.queue

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.enrikku.spotydownloadermp.MainActivity
import com.enrikku.spotydownloadermp.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadNotifications @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun createChannels() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PROGRESS, "Descargas en curso", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Progreso de la cola de descarga"
                setShowBadge(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_DONE, "Descargas terminadas", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Resumen al terminar la cola"
            },
        )
    }

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java)
            .setAction(MainActivity.ACTION_OPEN_DOWNLOADS)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun progress(summary: QueueSummary, phase: String?, cancelIntent: PendingIntent): Notification {
        val title = if (summary.total == 0) "Preparando la descarga" else "Descargando ${summary.finished}/${summary.total}"
        val text = phase ?: summaryText(summary)
        return NotificationCompat.Builder(context, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(title)
            .setContentText(text)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, (summary.progress * 100).toInt(), summary.total == 0)
            .setContentIntent(openApp())
            .addAction(R.drawable.ic_close, "Cancelar", cancelIntent)
            .build()
    }

    fun notifyFinished(summary: QueueSummary, cancelled: Boolean) {
        if (summary.total == 0 || !canNotify()) return
        val notification = NotificationCompat.Builder(context, CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_download_filled)
            .setContentTitle(if (cancelled) "Descarga cancelada" else "Descarga terminada")
            .setContentText(summaryText(summary))
            .setAutoCancel(true)
            .setContentIntent(openApp())
            .build()
        @Suppress("MissingPermission")
        NotificationManagerCompat.from(context).notify(FINISHED_ID, notification)
    }

    private fun canNotify() = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    companion object {
        const val CHANNEL_PROGRESS = "downloads_progress"
        const val CHANNEL_DONE = "downloads_done"
        const val PROGRESS_ID = 1
        const val FINISHED_ID = 2

        fun summaryText(summary: QueueSummary): String = buildList {
            add("${summary.completed} completadas")
            if (summary.alreadyExisted > 0) add("${summary.alreadyExisted} ya existían")
            if (summary.failed > 0) add("${summary.failed} fallidas")
        }.joinToString(" · ")
    }
}
