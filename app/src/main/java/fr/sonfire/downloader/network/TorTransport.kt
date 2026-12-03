package fr.sonfire.downloader.network

import fr.sonfire.downloader.domain.UrlTools
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URI
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

object TorTransport {
    const val PROXY_URL = "socks5h://127.0.0.1:9050"
    fun isOnion(url: String): Boolean = runCatching {
        URI(url).host?.lowercase()?.trimEnd('.')?.endsWith(".onion") == true
    }.getOrDefault(false)

    fun client(port: Int = 9050): OkHttpClient = OkHttpClient.Builder()
        .proxy(Proxy(Proxy.Type.SOCKS, InetSocketAddress("127.0.0.1", port)))
        // Un appel DNS local pour une destination est une erreur, pas un repli.
        .dns(object : okhttp3.Dns {
            override fun lookup(hostname: String): List<java.net.InetAddress> = throw UnknownHostException("Résolution locale interdite pour le profil Tor")
        })
        .connectTimeout(45, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS)
        .retryOnConnectionFailure(false)
        .build()

    val http by lazy { client() }

    fun request(url: String, head: Boolean = false): Request {
        require(UrlTools.isValid(url))
        return Request.Builder().url(url).header("User-Agent", "SonFire/0.10")
            .apply { if (head) head() }.build()
    }
}
