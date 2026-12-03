package fr.sonfire.downloader.domain

enum class SessionPlatform(val label: String, val domains: Set<String>, val sessionNames: Set<String>) {
    INSTAGRAM("Instagram", setOf("instagram.com"), setOf("sessionid")),
    YOUTUBE("YouTube", setOf("youtube.com"), setOf("SID", "SAPISID", "__Secure-1PSID", "__Secure-3PSID", "LOGIN_INFO")),
    X("X", setOf("x.com", "twitter.com"), setOf("auth_token")),
    REDDIT("Reddit", setOf("reddit.com"), setOf("reddit_session", "token_v2")),
    TIKTOK("TikTok", setOf("tiktok.com"), setOf("sid_tt", "sessionid", "sessionid_ss"));

    val storageId: String get() = name.lowercase()
    val temporaryFilePrefix: String get() = "sonfire-${storageId}-"
    fun allowsDomain(host: String) = domains.any { host == it || host.endsWith(".$it") }

    companion object {
        fun forUrl(url: String): SessionPlatform? {
            val uri = runCatching { java.net.URI(url) }.getOrNull() ?: return null
            if (uri.scheme != "https") return null
            val host = uri.host?.lowercase() ?: return null
            if (host == "youtu.be") return YOUTUBE
            return entries.firstOrNull { it.allowsDomain(host) }
        }
    }
}
