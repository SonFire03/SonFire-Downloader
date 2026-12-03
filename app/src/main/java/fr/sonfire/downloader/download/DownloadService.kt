package fr.sonfire.downloader.download

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import fr.sonfire.downloader.MainActivity
import fr.sonfire.downloader.R
import fr.sonfire.downloader.SonFireApplication
import fr.sonfire.downloader.domain.TaskState
import fr.sonfire.downloader.domain.TransferStage
import fr.sonfire.downloader.media.DirectMediaProvider
import fr.sonfire.downloader.storage.StorageExporter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap
import java.io.File
import java.net.HttpURLConnection
import kotlin.math.roundToInt

class DownloadService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val jobs = ConcurrentHashMap<String, Job>()
    private val connections = ConcurrentHashMap<String, HttpURLConnection>()
    private val torCalls = ConcurrentHashMap<String, okhttp3.Call>()
    private val cancelled = ConcurrentHashMap.newKeySet<String>()
    private val engineCancellation = EngineCancellation { id -> fr.sonfire.downloader.media.YtDlpProvider(this).cancel(id) }
    private lateinit var limiter: DownloadLimiter
    private val notices get() = DownloadNotifications(this)
    private val exporter get() = fr.sonfire.downloader.storage.TaskExporter(this, store)
    private val store get() = (application as SonFireApplication).taskStore

    override fun onCreate() {
        super.onCreate(); notices.channels()
        limiter = DownloadLimiter((application as SonFireApplication).downloadPreferences.concurrency)
        scope.launch {
            store.tasks.collect { tasks ->
                tasks.firstOrNull { jobs.containsKey(it.id) && it.state in setOf(TaskState.DOWNLOADING, TaskState.PROCESSING) }?.let { current ->
                    try { getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notices.active(current, tasks)) }
                    catch (_: SecurityException) { /* Les notifications peuvent être désactivées. */ }
                }
            }
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val id = intent?.getStringExtra(EXTRA_ID) ?: return START_NOT_STICKY
        if (intent.action == ACTION_CANCEL) {
            cancelled.add(id)
            fr.sonfire.downloader.media.GifConverter.cancel(id)
            connections.remove(id)?.disconnect()
            torCalls.remove(id)?.cancel()
            engineCancellation.cancel(id)
            jobs[id]?.cancel()
            store.interrupt(id, TaskState.CANCELLED)
            return START_NOT_STICKY
        }
        val task = store.get(id) ?: return START_NOT_STICKY
        if (task.state !in fr.sonfire.downloader.domain.QueueOrder.pendingStates) return START_NOT_STICKY
        startForeground(NOTIFICATION_ID, notices.active(task.copy(progress = null), store.tasks.value))
        fr.sonfire.downloader.domain.QueueOrder.pending(store.tasks.value).forEach { queued ->
            if (!jobs.containsKey(queued.id)) {
                val job = scope.launch(start = CoroutineStart.LAZY) { limiter.run(queued.id, store.tasks) { download(queued.id) } }
                jobs[queued.id] = job
                job.invokeOnCompletion {
                    jobs.remove(queued.id, job)
                    android.os.Handler(mainLooper).post {
                        if (jobs.isEmpty()) { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE); stopSelf() }
                    }
                }
                job.start()
            }
        }
        return START_NOT_STICKY
    }

    private suspend fun download(id: String) {
        var task = store.get(id) ?: return
        val transferContext = currentCoroutineContext()
        transferContext.ensureActive()
        if (id in cancelled) return
        try {
            if (task.totalBytes != null && task.totalBytes!! > filesDir.usableSpace - 8L * 1024 * 1024) error("ENOSPC")
            task = task.copy(state = TaskState.DOWNLOADING, error = null, speedBytesPerSecond = null, etaSeconds = null, stage = if (fr.sonfire.downloader.domain.EngineOutput.isEngine(task.mimeType) || task.archivePlan != null) TransferStage.PREPARING else TransferStage.DOWNLOADING); store.upsert(task)
            val sampler = TransferSampler()
            if (task.archivePlan != null) {
                val plan = ArchivePlan.decode(task.archivePlan!!)
                val directory = File(filesDir, "downloads/$id").apply { mkdirs() }
                val target = File(directory, fr.sonfire.downloader.domain.UrlTools.safeFileName(plan.title) + ".zip")
                val engine = fr.sonfire.downloader.media.YtDlpProvider(this)
                val result = PlaylistZip.write(plan, target, progress = { number, total ->
                    task = task.copy(progress = null, speedBytesPerSecond = null, etaSeconds = null, stage = TransferStage.PREPARING,
                        statusDetail = getString(R.string.zip_track_progress, number, total) + " · " + plan.tracks[number - 1].title)
                    store.upsert(task)
                }, packaging = {
                    task = task.copy(stage = TransferStage.ARCHIVING, progress = null)
                    store.upsert(task)
                }) { track, index ->
                    currentCoroutineContext().ensureActive()
                    if (directory.usableSpace < 16L * 1024 * 1024) error("ENOSPC")
                    engine.download(track.url, id, File(directory, "track-$index"), "bestaudio", false, checkActive = { transferContext.ensureActive() }, metrics = { sample ->
                        task = task.copy(speedBytesPerSecond = sample.speed, etaSeconds = sample.eta)
                    }, stage = { step ->
                        if (transferContext.isActive && id !in cancelled && task.stage != step) { task = task.copy(stage = step); store.upsert(task) }
                    }) { progress ->
                        if (id in cancelled || !transferContext.isActive) engine.cancel(id) else {
                            task = task.copy(progress = progress)
                            store.upsert(task)
                        }
                    }
                }
                currentCoroutineContext().ensureActive()
                val warning = if (result.failed > 0) getString(R.string.zip_partial, result.completed, plan.tracks.size, result.failed) else null
                task = task.copy(state = TaskState.PROCESSING, mimeType = "application/zip", localPath = target.absolutePath,
                    bytesDownloaded = target.length(), totalBytes = target.length(), progress = null, error = warning,
                    archiveFailures = result.failed,
                    statusDetail = getString(R.string.zip_exporting, result.completed))
                store.upsert(task)
                task = task.copy(statusDetail = getString(R.string.zip_completed_count, result.completed, plan.tracks.size))
                completed(exporter.complete(task, target, "application/zip", target.name))
                directory.deleteRecursively()
                return
            }
            if (fr.sonfire.downloader.domain.EngineOutput.isEngine(task.mimeType)) {
                val directory = File(filesDir, "downloads/$id")
                val target = fr.sonfire.downloader.media.YtDlpProvider(this).download(task.url, id, directory, task.formatSelector, task.syndication, task.playlistIndex, checkActive = { transferContext.ensureActive() }, metrics = { sample ->
                    task = task.copy(bytesDownloaded = sample.bytes ?: task.bytesDownloaded, totalBytes = sample.total,
                        speedBytesPerSecond = sample.speed, etaSeconds = sample.eta)
                }, stage = { step ->
                    if (transferContext.isActive && id !in cancelled && task.stage != step) { task = task.copy(stage = step); store.upsert(task) }
                }) { progress ->
                    if (id in cancelled || !transferContext.isActive) engineCancellation.cancel(id)
                    else { task = task.copy(progress = progress); store.upsert(task) }
                }
                currentCoroutineContext().ensureActive()
                val mime = if (task.mimeType == fr.sonfire.downloader.domain.EngineOutput.AUDIO || task.formatSelector == "bestaudio")
                    fr.sonfire.downloader.domain.EngineOutput.audioMime(target.extension)
                else android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(target.extension.lowercase()) ?: "application/octet-stream"
                task = task.copy(state = TaskState.PROCESSING, mimeType = mime, localPath = target.absolutePath, bytesDownloaded = target.length())
                store.upsert(task)
                val name = fr.sonfire.downloader.domain.UrlTools.safeFileName(task.title) + "." + target.extension
                completed(exporter.complete(task, target, mime, name))
                target.delete()
                directory.delete()
                return
            }
            val dir = File(filesDir, "downloads/$id").apply { mkdirs() }
            val extension = extensionFor(task.mimeType)
            val target = collisionFree(dir, task.title.substringBeforeLast('.'), extension)
            if (fr.sonfire.downloader.network.TorTransport.isOnion(task.url)) {
                val call = fr.sonfire.downloader.network.TorTransport.http.newCall(fr.sonfire.downloader.network.TorTransport.request(task.url))
                torCalls[id] = call
                call.execute().use { response ->
                    check(response.isSuccessful) { "Tor HTTP ${response.code}" }
                    val body = response.body ?: error("Réponse Tor vide")
                    val total = body.contentLength().takeIf { it >= 0 }
                    var transferred = 0L
                    var lastUpdate = 0L
                    body.byteStream().use { input -> target.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            output.write(buffer, 0, count)
                            transferred += count
                            val now = System.currentTimeMillis()
                            if (now - lastUpdate >= 500) {
                                lastUpdate = now
                                val sample = sampler.sample(transferred, total)
                                task = task.copy(speedBytesPerSecond = sample.speed, etaSeconds = sample.eta, bytesDownloaded = transferred, totalBytes = total, progress = total?.takeIf { it > 0 }?.let { (transferred * 100.0 / it).toInt().coerceIn(0, 100) })
                                store.upsert(task)
                            }
                        }
                    } }
                    currentCoroutineContext().ensureActive()
                    check(total == null || total == transferred) { "Transfert Tor incomplet" }
                    task = task.copy(state = TaskState.PROCESSING, bytesDownloaded = transferred, totalBytes = total, localPath = target.absolutePath)
                    store.upsert(task)
                }
                completed(exporter.complete(task, target, task.mimeType, target.name))
                target.delete()
                return
            }
            val connection = DirectMediaProvider.open(task.url, fr.sonfire.downloader.domain.NetworkProfile()) as HttpURLConnection
            connections[id] = connection
            connection.instanceFollowRedirects = true; connection.connectTimeout = 20_000; connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "SonFire/0.1 Android")
            val total = connection.contentLengthLong.takeIf { it > 0 }
            if (connection.responseCode !in 200..299) error("Réponse HTTP ${connection.responseCode}")
            var bytes = 0L; var lastUpdate = 0L
            connection.inputStream.use { input -> target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer); if (count < 0) break
                    output.write(buffer, 0, count); bytes += count
                    val progress = total?.let { (bytes * 100.0 / it).roundToInt().coerceIn(0, 100) }
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (now - lastUpdate >= 500) {
                        lastUpdate = now
                        val sample = sampler.sample(bytes, total)
                        task = task.copy(progress = progress, bytesDownloaded = bytes, totalBytes = total, speedBytesPerSecond = sample.speed, etaSeconds = sample.eta); store.upsert(task)
                    }
                }
            } }
            currentCoroutineContext().ensureActive()
            if (total != null && bytes != total) error("Transfert incomplet. Relancez le téléchargement.")
            task = task.copy(state = TaskState.PROCESSING, progress = 100, bytesDownloaded = bytes, totalBytes = total, localPath = target.absolutePath)
            store.upsert(task)
            completed(exporter.complete(task, target, task.mimeType, target.name))
            target.delete()
        } catch (_: CancellationException) {
            store.interrupt(id, TaskState.CANCELLED)
        } catch (e: Exception) {
            val error = if (e.message == "GIF_CONVERSION_FAILED") getString(R.string.gif_conversion_failed)
                else if (fr.sonfire.downloader.network.TorTransport.isOnion(task.url)) getString(R.string.tor_failed)
                else fr.sonfire.downloader.domain.MediaErrors.message(e.message)
            store.interrupt(id, if (id in cancelled) TaskState.CANCELLED else TaskState.FAILED, if (id in cancelled) null else error)
        } finally {
            connections.remove(id)?.disconnect()
            torCalls.remove(id)?.cancel()
        }
    }

    private fun completed(task: fr.sonfire.downloader.domain.DownloadTask) {
        store.upsert(task)
        notices.completed(task)
    }
    override fun onDestroy() {
        jobs.keys.forEach { id ->
            fr.sonfire.downloader.media.GifConverter.cancel(id)
            engineCancellation.cancel(id)
        }
        engineCancellation.close()
        torCalls.values.forEach { it.cancel() }
        connections.values.forEach { it.disconnect() }
        scope.cancel()
        super.onDestroy()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        connections.values.forEach { it.disconnect() }
        torCalls.values.forEach { it.cancel() }
        jobs.keys.forEach { id ->
            fr.sonfire.downloader.media.GifConverter.cancel(id)
            engineCancellation.cancel(id)
            store.interrupt(id, TaskState.FAILED, getString(R.string.android_timeout))
        }
        stopSelf()
    }

    companion object {
        const val ACTION_START = "fr.sonfire.START"; const val ACTION_CANCEL = "fr.sonfire.CANCEL"; const val EXTRA_ID = "id"
        private const val CHANNEL = "downloads"; private const val NOTIFICATION_ID = 42
        fun collisionFree(dir: File, base: String, ext: String): File {
            var candidate = File(dir, "$base.$ext"); var suffix = 1
            while (candidate.exists()) candidate = File(dir, "$base ($suffix).$ext").also { suffix++ }
            return candidate
        }
        private fun extensionFor(mime: String?) = when (mime) {
            "video/mp4" -> "mp4"; "video/webm" -> "webm"; "audio/mpeg" -> "mp3"; "audio/mp4" -> "m4a"
            "image/jpeg" -> "jpg"; "image/png" -> "png"; "image/gif" -> "gif"; "image/webp" -> "webp"; else -> "bin"
        }
    }
}
