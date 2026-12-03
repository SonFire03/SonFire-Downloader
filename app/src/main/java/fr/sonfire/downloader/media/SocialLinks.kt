package fr.sonfire.downloader.media

import android.content.Context
import fr.sonfire.downloader.domain.InstagramCookies
import fr.sonfire.downloader.domain.NetworkProfile
import fr.sonfire.downloader.storage.InstagramSessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

object SocialLinks {
    fun normalize(url: String): String {
        val uri = URI(url)
        if (uri.host?.lowercase() in setOf("x.com", "www.x.com", "m.x.com", "mobile.x.com", "twitter.com", "www.twitter.com", "m.twitter.com", "mobile.twitter.com")) {
            val match = Regex("^/([A-Za-z0-9_]+)/status/([0-9]+)(/video/[0-9]+)?/?$").find(uri.path)
            if (match != null) return "https://x.com/${match.groupValues[1]}/status/${match.groupValues[2]}"
        }
        return url
    }

    fun isRedditShort(url: String): Boolean {
        val uri = URI(url)
        return uri.host?.lowercase() == "redd.it" ||
            (uri.host?.lowercase() in setOf("reddit.com", "www.reddit.com", "old.reddit.com") && Regex("/(?:s)/[A-Za-z0-9]+/?$").containsMatchIn(uri.path))
    }

    fun allowedRedditRedirect(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        return uri.scheme == "https" && uri.rawUserInfo == null && uri.host?.lowercase() in setOf("reddit.com", "www.reddit.com", "old.reddit.com", "redd.it")
    }

    suspend fun resolve(url: String, context: Context): String = withContext(Dispatchers.IO) {
        if (!isRedditShort(url)) return@withContext normalize(url)
        var current = url
        repeat(6) {
            require(allowedRedditRedirect(current)) { "Redirection Reddit non autorisée" }
            val connection = DirectMediaProvider.open(current, NetworkProfile()) as HttpURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000; connection.readTimeout = 15000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) SonFire/0.11.2")
                InstagramSessionStore.forUrl(context, current) { file ->
                    file?.let {
                        val header = InstagramCookies.requestHeader(it.readText(), current)
                        if (header.isNotBlank()) connection.setRequestProperty("Cookie", header)
                    }
                }
                val code = connection.responseCode
                if (code in setOf(301, 302, 303, 307, 308)) {
                    val location = connection.getHeaderField("Location") ?: error("Redirection Reddit vide")
                    current = URI(current).resolve(location).toString()
                    require(allowedRedditRedirect(current)) { "Redirection Reddit non autorisée" }
                    if (!isRedditShort(current)) return@withContext current
                } else if (code == 200 && !isRedditShort(connection.url.toString())) {
                    return@withContext connection.url.toString()
                } else error("Résolution du lien partagé Reddit HTTP $code")
            } finally { connection.disconnect() }
        }
        error("Trop de redirections Reddit")
    }
}
