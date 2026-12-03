package fr.sonfire.downloader.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import fr.sonfire.downloader.MainActivity
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState

class DownloadNotifications(private val context: Context) {
    fun active(task: DownloadTask, tasks: List<DownloadTask>): Notification {
        val cancel = Intent(context, DownloadService::class.java).setAction(DownloadService.ACTION_CANCEL)
            .setData(Uri.parse("sonfire-task://cancel/${task.id}")).putExtra(DownloadService.EXTRA_ID, task.id)
        return NotificationCompat.Builder(context, ACTIVE_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(context.getString(R.string.notification_queue, tasks.count { it.state == TaskState.DOWNLOADING || it.state == TaskState.PROCESSING }, tasks.count { it.state == TaskState.READY || it.state == TaskState.WAITING }))
            .setContentText(task.statusDetail ?: task.title).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, task.progress ?: 0, task.progress == null || task.state == TaskState.PROCESSING)
            .setContentIntent(PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), FLAGS))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, context.getString(R.string.cancel), PendingIntent.getService(context, 0, cancel, FLAGS)).build()
    }

    fun finished(task: DownloadTask): Notification {
        require(task.state == TaskState.COMPLETED && task.contentUri != null)
        val uri = Uri.parse(task.contentUri)
        require(uri.scheme == "content")
        val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, task.mimeType ?: "application/octet-stream")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = ClipData.newRawUri(task.title, uri) }
        val send = Intent(Intent.ACTION_SEND).setType(task.mimeType ?: "application/octet-stream")
            .putExtra(Intent.EXTRA_STREAM, uri).apply { clipData = ClipData.newRawUri(task.title, uri) }
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, context.getString(R.string.share))
            .setData(Uri.parse("sonfire-task://share/${task.id}")).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val view = PendingIntent.getActivity(context, 0, open, FLAGS)
        return NotificationCompat.Builder(context, FINISHED_CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(if (task.error != null) R.string.notification_partial else R.string.notification_complete))
            .setContentText(task.title).setAutoCancel(true).setContentIntent(view)
            .addAction(android.R.drawable.ic_menu_view, context.getString(R.string.open), view)
            .addAction(android.R.drawable.ic_menu_share, context.getString(R.string.share), PendingIntent.getActivity(context, 0, chooser, FLAGS)).build()
    }

    fun completed(task: DownloadTask) {
        channels()
        if (androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            try { context.getSystemService(NotificationManager::class.java).notify(task.id, 1, finished(task)) }
            catch (_: SecurityException) { /* Permission retirée pendant l’export : le fichier reste terminé. */ }
        }
    }
    fun channels() {
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel(ACTIVE_CHANNEL, context.getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(FINISHED_CHANNEL, context.getString(R.string.notification_finished_channel), NotificationManager.IMPORTANCE_DEFAULT)))
    }
    companion object {
        const val ACTIVE_CHANNEL = "downloads"
        const val FINISHED_CHANNEL = "finished-downloads"
        private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}
