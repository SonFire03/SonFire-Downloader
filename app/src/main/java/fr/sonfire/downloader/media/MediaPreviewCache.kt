package fr.sonfire.downloader.media

import android.content.Context
import fr.sonfire.downloader.domain.MediaPreview
import fr.sonfire.downloader.network.TorTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/** Lecture uniquement depuis un fichier local : le lecteur ne fait aucune requête réseau. */
class MediaPreviewCache(private val context: Context) {
    private val calls = ConcurrentHashMap<String, okhttp3.Call>()
    private val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()

    suspend fun load(item: MediaPreview, id: String): File = withContext(Dispatchers.IO) {
        val transferContext = currentCoroutineContext()
        val directory = directory(id).apply { mkdirs() }
        try {
            val file = if (fr.sonfire.downloader.domain.EngineOutput.isEngine(item.mimeType)) {
                YtDlpProvider(context).download(item.url, id, directory, if (item.mimeType == fr.sonfire.downloader.domain.EngineOutput.AUDIO) "bestaudio" else "best[height<=360][acodec!=none]/bestvideo[height<=360]+bestaudio/worst", item.syndication,
                    item.playlistIndex, maxBytes = MAX_BYTES, checkActive = { transferContext.ensureActive() }, metrics = { sample ->
                        if (sample.bytes != null && sample.bytes > MAX_BYTES) YtDlpProvider(context).cancel(id)
                    }) { }
            } else {
                val call = (if (TorTransport.isOnion(item.url)) TorTransport.http else client)
                    .newCall(Request.Builder().url(item.url).header("User-Agent", "SonFire/0.17").build())
                calls[id] = call
                call.execute().use { response ->
                    check(response.isSuccessful)
                    val body = requireNotNull(response.body)
                    check(body.contentLength() <= MAX_BYTES) { "PREVIEW_TOO_LARGE" }
                    val mime = body.contentType()?.toString()?.substringBefore(';') ?: item.mimeType.orEmpty()
                    require(mime.startsWith("image/") || mime.startsWith("video/") || mime.startsWith("audio/"))
                    val extension = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime) ?: "media"
                    val target = File(directory, "preview.$extension")
                    var bytes = 0L
                    body.byteStream().use { input -> target.outputStream().use { output ->
                        val buffer = ByteArray(65536)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val count = input.read(buffer)
                            if (count < 0) break
                            bytes += count
                            check(bytes <= MAX_BYTES) { "PREVIEW_TOO_LARGE" }
                            output.write(buffer, 0, count)
                        }
                    } }
                    target
                }
            }
            currentCoroutineContext().ensureActive()
            check(file.length() <= MAX_BYTES) { "PREVIEW_TOO_LARGE" }
            file
        } catch (failure: Exception) { directory.deleteRecursively(); throw failure }
        finally { calls.remove(id) }
    }

    fun cancel(id: String) {
        calls[id]?.cancel()
        YtDlpProvider(context).cancel(id)
    }
    fun clean(id: String) { directory(id).deleteRecursively() }
    private fun directory(id: String) = File(context.cacheDir, "media-previews/$id")
    companion object { const val MAX_BYTES = 24L * 1024 * 1024 }
}
