package fr.sonfire.downloader.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState

/** Only exported files still referenced by SonFire history; never scans the phone. */
data class ManagedDownload(val task: DownloadTask, val bytes: Long?, val accessible: Boolean, val displayName: String? = null)

object ManagedDownloads {
    fun uniqueTasks(tasks: List<DownloadTask>): List<DownloadTask> = tasks
        .filter { it.state == TaskState.COMPLETED && it.contentUri?.startsWith("content://") == true }
        .distinctBy { it.contentUri }

    fun inventory(context: Context, tasks: List<DownloadTask>): List<ManagedDownload> = uniqueTasks(tasks).map { task ->
        runCatching {
            context.contentResolver.query(Uri.parse(task.contentUri), arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (!cursor.moveToFirst()) ManagedDownload(task, null, false)
                else {
                    val column = cursor.getColumnIndex(OpenableColumns.SIZE)
                    val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    ManagedDownload(task, if (column >= 0 && !cursor.isNull(column)) cursor.getLong(column).takeIf { it >= 0 } else null, true,
                        if (nameColumn >= 0 && !cursor.isNull(nameColumn)) cursor.getString(nameColumn) else null)
                }
            } ?: ManagedDownload(task, null, false)
        }.getOrElse { ManagedDownload(task, null, false) }
    }.sortedByDescending { it.bytes ?: -1 }

    internal fun isFileMime(mime: String?): Boolean = !mime.isNullOrBlank() &&
        mime != DocumentsContract.Document.MIME_TYPE_DIR && !mime.startsWith("vnd.android.cursor.dir")

    fun delete(context: Context, task: DownloadTask): Boolean {
        require(task.state == TaskState.COMPLETED)
        val uri = Uri.parse(requireNotNull(task.contentUri))
        require(uri.scheme == "content")
        val mime = context.contentResolver.getType(uri) ?: return false
        require(isFileMime(mime)) { "Suppression de dossier ou collection interdite" }
        return if (DocumentsContract.isDocumentUri(context, uri)) DocumentsContract.deleteDocument(context.contentResolver, uri)
        else context.contentResolver.delete(uri, null, null) > 0
    }
}
