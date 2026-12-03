package fr.sonfire.downloader.media

import fr.sonfire.downloader.domain.Capability
import fr.sonfire.downloader.domain.MediaPreview
import fr.sonfire.downloader.domain.MediaProvider
import fr.sonfire.downloader.domain.NetworkMode
import fr.sonfire.downloader.domain.NetworkProfile
import fr.sonfire.downloader.domain.UrlTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.net.URLConnection

class DirectMediaProvider : MediaProvider {
    override val id = "direct"
    override val capabilities = setOf(Capability.ANALYZE, Capability.VIDEO, Capability.AUDIO, Capability.IMAGE, Capability.PROXY)

    override suspend fun analyze(url: String, network: NetworkProfile): Result<MediaPreview> = withContext(Dispatchers.IO) {
        runCatching {
            require(UrlTools.isValid(url)) { "Lien invalide" }
            val connection = open(url, network) as HttpURLConnection
            try {
            connection.requestMethod = "HEAD"
            connection.instanceFollowRedirects = true
            connection.connectTimeout = 15_000; connection.readTimeout = 15_000
            connection.setRequestProperty("User-Agent", "SonFire/0.1 Android")
            val code = connection.responseCode
            if (code !in 200..399) error("Réponse HTTP $code")
            val mime = connection.contentType?.substringBefore(';')
            val supported = mime?.let { it.startsWith("video/") || it.startsWith("audio/") || it.startsWith("image/") } == true
            if (!supported) error("La ressource n’est pas un fichier multimédia direct (${mime ?: "type inconnu"}).")
            val pathName = URL(connection.url.toString()).path.substringAfterLast('/').ifBlank { "media" }
            MediaPreview(url, UrlTools.safeFileName(pathName), mime, connection.contentLengthLong.takeIf { it >= 0 }, connection.url.host,
                convertToGif = mime?.startsWith("video/") == true && (fr.sonfire.downloader.domain.GifOutput.animationUrl(url) || pathName.endsWith(".gif", true)))
            } finally { connection.disconnect() }
        }
    }

    companion object {
        fun open(url: String, profile: NetworkProfile): URLConnection {
            require(!fr.sonfire.downloader.network.TorTransport.isOnion(url)) { "Un lien onion exige le transport Tor" }
            val proxy = when (profile.mode) {
                NetworkMode.DIRECT -> Proxy.NO_PROXY
                NetworkMode.HTTP_PROXY -> Proxy(Proxy.Type.HTTP, InetSocketAddress(requireNotNull(profile.host), requireNotNull(profile.port)))
                NetworkMode.SOCKS_PROXY, NetworkMode.ORBOT -> Proxy(Proxy.Type.SOCKS, InetSocketAddress(profile.host ?: "127.0.0.1", profile.port ?: 9050))
            }
            return URL(url).openConnection(proxy)
        }
    }
}
