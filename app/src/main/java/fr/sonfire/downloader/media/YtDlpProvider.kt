package fr.sonfire.downloader.media

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.ffmpeg.FFmpeg
import fr.sonfire.downloader.domain.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.net.URI
import fr.sonfire.downloader.storage.InstagramSessionStore

class YtDlpProvider(private val context: Context) : MediaProvider {
    override val id = "yt-dlp"
    override val capabilities = setOf(Capability.ANALYZE, Capability.VIDEO, Capability.AUDIO)

    private fun initialize() {
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)
    }

    suspend fun update(): String = withContext(Dispatchers.IO) {
        initialize()
        YoutubeDL.getInstance().updateYoutubeDL(context, YoutubeDL.UpdateChannel.STABLE)
        YoutubeDL.getInstance().versionName(context) ?: "version actualisée"
    }

    suspend fun analyzePlaylist(url: String, processId: String? = null): Result<PlaylistPreview> = withContext(Dispatchers.IO) {
        runCatching {
            val canonical = YouTubePlaylist.canonical(url) ?: error("Lien de playlist YouTube requis")
            initialize()
            val request = YoutubeDLRequest(canonical)
            request.addOption("--yes-playlist")
            request.addOption("--flat-playlist")
            request.addOption("--dump-single-json")
            request.addOption("--ignore-errors")
            InstagramSessionStore.forUrl(context, canonical) { cookies ->
                cookies?.let { request.addOption("--cookies", it.absolutePath) }
                YouTubePlaylist.parse(YoutubeDL.getInstance().execute(request, processId, null).out)
            }
        }
    }

    override suspend fun analyze(url: String, network: NetworkProfile): Result<MediaPreview> =
        analyzeAll(url, network).map { it.first() }

    suspend fun analyzeAll(url: String, network: NetworkProfile, processId: String? = null): Result<List<MediaPreview>> = withContext(Dispatchers.IO) {
        runCatching {
            require(network.mode == NetworkMode.DIRECT)
            initialize()
            val analysisContext = kotlinx.coroutines.currentCoroutineContext()
            val source = SocialLinks.normalize(url)
            val host = URI(source).host?.lowercase()
            val xPost = host in setOf("x.com", "www.x.com", "twitter.com", "www.twitter.com")
            val extended = ExtendedPlatform.forUrl(source)
            require(extended?.onDemand(source) != false) { "TWITCH_ON_DEMAND_ONLY" }
            val socialPost = xPost || host in setOf("instagram.com", "www.instagram.com", "reddit.com", "www.reddit.com", "old.reddit.com")
            InstagramSessionStore.forUrl(context, source) { cookies ->
                EngineAnalysisFallback.analyze(source, xPost) { syndication ->
                    analysisContext.ensureActive()
                    val request = YoutubeDLRequest(source)
                    configureTor(request, source)
                    request.addOption(if (socialPost || extended?.collection(source) == true) "--yes-playlist" else "--no-playlist")
                    request.addOption("--dump-single-json")
                    if (socialPost && !xPost) request.addOption("--ignore-errors")
                    if (syndication) request.addOption("--extractor-args", "twitter:api=syndication")
                    cookies?.let { request.addOption("--cookies", it.absolutePath) }
                    val response = YoutubeDL.getInstance().execute(request, processId, null)
                    check(response.out.isNotBlank()) { response.err.ifBlank { "Réponse moteur vide" } }
                    response.out
                }
            }
        }
    }

    fun download(url: String, id: String, directory: File, selector: String?, syndication: Boolean, playlistIndex: Int? = null, maxBytes: Long? = null, metrics: (fr.sonfire.downloader.download.TransferMetrics) -> Unit = {}, stage: (TransferStage) -> Unit = {}, checkActive: () -> Unit = {}, progress: (Int?) -> Unit): File {
        checkActive()
        initialize()
        checkActive()
        directory.mkdirs()
        val source = SocialLinks.normalize(url)
        val request = YoutubeDLRequest(source)
        configureTor(request, source)
        if (syndication && URI(source).host?.lowercase() in setOf("x.com", "www.x.com", "twitter.com", "www.twitter.com")) {
            request.addOption("--extractor-args", "twitter:api=syndication")
        }
        MediaSelection.engineOptions(playlistIndex).forEach { (option, value) ->
            if (value == null) request.addOption(option) else request.addOption(option, value)
        }
        request.addOption("--no-overwrites")
        maxBytes?.let { request.addOption("--max-filesize", it.toString()) }
        request.addOption("--progress-template", "download:SONFIRE_PROGRESS:%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.speed)s|%(progress.eta)s")
        request.addOption("--newline")
        request.addOption("-f", selector ?: "bestvideo+bestaudio/best")
        request.addOption("--merge-output-format", "mp4")
        request.addOption("-o", File(directory, "media.%(ext)s").absolutePath)
        InstagramSessionStore.forUrl(context, source) { cookies ->
            cookies?.let { request.addOption("--cookies", it.absolutePath) }
            checkActive()
            YoutubeDL.getInstance().execute(request, id) { value, eta, line ->
                fr.sonfire.downloader.download.EngineProgress.stage(line)?.let(stage)
                val sample = fr.sonfire.downloader.download.EngineProgress.parse(line, eta)
                metrics(sample)
                val percent = if (sample.bytes != null && sample.total != null) (sample.bytes * 100.0 / sample.total).toInt().coerceIn(0, 100) else null
                progress(percent ?: value.takeIf { it >= 0 }?.toInt()?.coerceIn(0, 100))
            }
        }
        return directory.listFiles()?.singleOrNull { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") }
            ?: error("Aucun fichier final produit par yt-dlp.")
    }

    fun cancel(id: String) { YoutubeDL.getInstance().destroyProcessById(id) }

    private fun configureTor(request: YoutubeDLRequest, url: String) {
        if (fr.sonfire.downloader.network.TorTransport.isOnion(url)) {
            request.addOption("--proxy", fr.sonfire.downloader.network.TorTransport.PROXY_URL)
            request.addOption("--socket-timeout", "60")
            request.addOption("--retries", "1")
            // Évite qu'un sous-processus FFmpeg ouvre une URL réseau lui-même.
            request.addOption("--downloader", "native")
        }
    }
}
