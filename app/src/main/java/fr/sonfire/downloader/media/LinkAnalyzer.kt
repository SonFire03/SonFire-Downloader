package fr.sonfire.downloader.media

import android.content.Context
import fr.sonfire.downloader.domain.*
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

data class LinkListing(val source: String, val items: List<MediaPreview>, val playlistTitle: String? = null, val skipped: Int = 0)
enum class AnalysisProblem { REDDIT_LINK, PLAYLIST, TELEGRAM_PRIVATE, TWITCH_LINK }
class LinkAnalysisFailure(val problem: AnalysisProblem, cause: Throwable? = null) : Exception(problem.name, cause)

class LinkAnalyzer(private val context: Context) {
    suspend fun analyze(input: String, processId: String? = null): LinkListing {
        val source = try { SocialLinks.resolve(input, context) }
        catch (failure: Exception) { currentCoroutineContext().ensureActive(); throw LinkAnalysisFailure(AnalysisProblem.REDDIT_LINK, failure) }
        currentCoroutineContext().ensureActive()
        val extended = ExtendedPlatform.forUrl(source)
        if (extended?.onDemand(source) == false) throw LinkAnalysisFailure(AnalysisProblem.TWITCH_LINK)
        if (extended != null) {
            val items = YtDlpProvider(context).analyzeAll(source, NetworkProfile(), processId).getOrThrow()
            currentCoroutineContext().ensureActive()
            return LinkListing(source, items)
        }
        if (YouTubePlaylist.canonical(source) != null) {
            val playlist = YtDlpProvider(context).analyzePlaylist(source, processId).getOrElse {
                currentCoroutineContext().ensureActive(); throw LinkAnalysisFailure(AnalysisProblem.PLAYLIST, it)
            }
            return LinkListing(source, playlist.items, playlist.title, playlist.skipped)
        }
        if (TelegramPublicMedia.isTelegram(source)) {
            if (TelegramPublicMedia.publicPost(source) == null) throw LinkAnalysisFailure(AnalysisProblem.TELEGRAM_PRIVATE)
            val items = runCatching { TelegramPublicMedia.analyze(source) }.getOrDefault(emptyList())
            currentCoroutineContext().ensureActive()
            if (items.isNotEmpty()) return LinkListing(source, items)
        }
        val instagram = runCatching { InstagramPublicMedia.analyze(source) }.getOrDefault(emptyList())
        currentCoroutineContext().ensureActive()
        if (instagram.isNotEmpty()) return LinkListing(source, instagram)
        val reddit = runCatching { RedditImages.analyze(source, context) }.getOrDefault(emptyList())
        currentCoroutineContext().ensureActive()
        if (reddit.isNotEmpty()) return LinkListing(source, reddit)
        val direct = if (fr.sonfire.downloader.network.TorTransport.isOnion(source)) OnionMediaProvider().analyze(source, NetworkProfile())
            else DirectMediaProvider().analyze(source, NetworkProfile())
        currentCoroutineContext().ensureActive()
        val items = direct.getOrNull()?.let(::listOf) ?: YtDlpProvider(context).analyzeAll(source, NetworkProfile(), processId).getOrThrow()
        currentCoroutineContext().ensureActive()
        require(items.isNotEmpty())
        return LinkListing(source, items)
    }
}
