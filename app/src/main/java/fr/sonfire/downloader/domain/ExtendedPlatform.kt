package fr.sonfire.downloader.domain

import java.net.URI

/** Public media handled by the bundled yt-dlp engine; no additional session is attached. */
enum class ExtendedPlatform(val label: String, private val domains: Set<String>) {
    FACEBOOK("Facebook", setOf("facebook.com", "fb.watch")),
    PINTEREST("Pinterest", setOf("pinterest.com", "pinterest.fr", "pinterest.ca", "pinterest.co.uk", "pin.it")),
    BLUESKY("Bluesky", setOf("bsky.app", "main.bsky.dev")),
    TWITCH("Twitch", setOf("twitch.tv")),
    SOUNDCLOUD("SoundCloud", setOf("soundcloud.com", "on.soundcloud.com", "snd.sc"));

    fun collection(url: String): Boolean {
        val path = runCatching { URI(url).path }.getOrDefault("").orEmpty()
        return this == SOUNDCLOUD && Regex("^/[^/]+/sets/[^/]+/?$").matches(path)
    }
    fun onDemand(url: String): Boolean {
        if (this != TWITCH) return true
        val uri = URI(url)
        return if (uri.host.equals("clips.twitch.tv", true)) Regex("^/[^/]+/?$").matches(uri.path)
            else Regex("^/(?:videos/[0-9]+|[^/]+/clip/[^/]+)/?$").matches(uri.path)
    }
    companion object {
        fun forUrl(url: String): ExtendedPlatform? {
            val uri = runCatching { URI(url) }.getOrNull() ?: return null
            if (uri.scheme?.lowercase() !in setOf("https", "http") || uri.rawUserInfo != null) return null
            val host = uri.host?.lowercase() ?: return null
            return entries.firstOrNull { platform -> platform.domains.any { host == it || host.endsWith(".$it") } }
        }
    }
}
