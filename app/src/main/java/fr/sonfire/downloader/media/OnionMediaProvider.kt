package fr.sonfire.downloader.media

import fr.sonfire.downloader.domain.*
import fr.sonfire.downloader.network.TorTransport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class OnionMediaProvider : MediaProvider {
    override val id = "onion-direct"
    override val capabilities = setOf(Capability.ANALYZE, Capability.VIDEO, Capability.AUDIO, Capability.IMAGE, Capability.PROXY)

    override suspend fun analyze(url: String, network: NetworkProfile): Result<MediaPreview> = withContext(Dispatchers.IO) {
        runCatching {
            require(TorTransport.isOnion(url))
            TorTransport.http.newCall(TorTransport.request(url, head = true)).execute().use { response ->
                check(response.isSuccessful) { "Tor HTTP ${response.code}" }
                val mime = response.header("Content-Type")?.substringBefore(';')?.trim()
                require(mime?.startsWith("video/") == true || mime?.startsWith("audio/") == true || mime?.startsWith("image/") == true) { "Page onion à analyser par le moteur" }
                // On conserve l'URL onion initiale, même si elle redirige vers un CDN.
                MediaPreview(url, UrlTools.safeFileName(response.request.url.pathSegments.lastOrNull().orEmpty()), mime,
                    response.header("Content-Length")?.toLongOrNull()?.takeIf { it >= 0 }, "Tor · fichier direct")
            }
        }
    }
}
