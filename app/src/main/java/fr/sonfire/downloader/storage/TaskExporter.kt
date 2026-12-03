package fr.sonfire.downloader.storage

import android.content.Context
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState
import fr.sonfire.downloader.data.TaskStore
import fr.sonfire.downloader.domain.GifOutput
import fr.sonfire.downloader.media.GifConverter
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File

class TaskExporter(private val context: Context, private val store: TaskStore) {
    suspend fun complete(task: DownloadTask, source: File, mime: String?, name: String): DownloadTask = mutex.withLock {
        var working = task.copy(state = TaskState.PROCESSING, progress = null)
        var file = source
        var actualMime = mime
        val extension = source.extension.ifBlank { name.substringAfterLast('.', "bin") }
        var actualName = task.exportBaseName?.let { base ->
            val stem = if (base.endsWith(".$extension", ignoreCase = true)) base.dropLast(extension.length + 1) else base
            "$stem.$extension"
        } ?: name
        if (task.convertToGif || mime == "image/gif") {
            if (!GifOutput.isGif(source)) {
                working = task.copy(state = TaskState.PROCESSING, progress = null, localPath = source.absolutePath,
                    stage = fr.sonfire.downloader.domain.TransferStage.GIF,
                    statusDetail = context.getString(fr.sonfire.downloader.R.string.gif_converting))
                store.upsert(working)
                file = GifConverter.convert(context, source, task.id, task.gifWidth, task.gifFps)
            }
            actualMime = "image/gif"
            actualName = actualName.substringBeforeLast('.', actualName).removeSuffix(".gif") + ".gif"
            working = working.copy(mimeType = actualMime, localPath = file.absolutePath, bytesDownloaded = file.length(), totalBytes = file.length())
            store.upsert(working)
        }
        currentCoroutineContext().ensureActive()
        working = working.copy(stage = fr.sonfire.downloader.domain.TransferStage.EXPORTING)
        store.upsert(working)
        val coroutine = currentCoroutineContext()
        val target = StorageExporter(context).export(file, actualMime, actualName, task.exportFolder, checkActive = { coroutine.ensureActive() })
        try { currentCoroutineContext().ensureActive() }
        catch (cancel: kotlinx.coroutines.CancellationException) {
            runCatching { if (android.provider.DocumentsContract.isDocumentUri(context, target)) android.provider.DocumentsContract.deleteDocument(context.contentResolver, target) else context.contentResolver.delete(target, null, null) }
            throw cancel
        }
        val completed = working.copy(state = TaskState.COMPLETED, progress = 100, localPath = null, contentUri = target.toString(),
            mimeType = actualMime, speedBytesPerSecond = null, etaSeconds = null, stage = null,
            statusDetail = if (working.statusDetail == context.getString(fr.sonfire.downloader.R.string.gif_converting)) null else working.statusDetail)
        // Persist the URI before deleting the converted recovery file.
        store.upsert(completed)
        if (file != source) file.delete()
        completed
    }
    companion object { private val mutex = Mutex() }
}
