package fr.sonfire.downloader.domain

import com.google.gson.JsonParser
import java.net.URI

data class PlaylistPreview(val title: String, val items: List<MediaPreview>, val skipped: Int)

object YouTubePlaylist {
    fun canonical(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host?.lowercase() !in setOf("youtube.com", "www.youtube.com", "music.youtube.com", "m.youtube.com", "youtu.be")) return null
        val list = uri.rawQuery?.split('&')?.firstOrNull { it.substringBefore('=') == "list" }?.substringAfter('=', "") ?: return null
        if (!list.matches(Regex("[A-Za-z0-9_-]{2,150}"))) return null
        return "https://www.youtube.com/playlist?list=$list"
    }

    fun parse(json: String): PlaylistPreview {
        val root = JsonParser.parseString(json).asJsonObject
        val entries = root.getAsJsonArray("entries") ?: error("La playlist ne contient aucun titre accessible")
        var skipped = 0
        val items = entries.mapNotNull { element ->
            if (!element.isJsonObject) { skipped++; return@mapNotNull null }
            val entry = element.asJsonObject
            fun text(key: String) = entry.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val id = text("id")
            val title = text("title")
            if (!id.matches(Regex("[A-Za-z0-9_-]{11}")) || text("availability") in setOf("private", "premium_only", "subscriber_only", "needs_auth") || title in setOf("[Private video]", "[Deleted video]")) {
                skipped++; return@mapNotNull null
            }
            MediaPreview("https://www.youtube.com/watch?v=$id", title.ifBlank { id }, "application/x-sonfire-ytdlp", null, "YouTube · audio",
                formats = listOf(MediaFormat("bestaudio", "Audio · meilleur format original disponible", null)), selectedFormat = "bestaudio",
                author = text("uploader").ifBlank { text("channel") }.takeIf { it.isNotBlank() },
                durationSeconds = entry.get("duration")?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.asLong,
                thumbnailUrl = entry.getAsJsonArray("thumbnails")?.lastOrNull()?.takeIf { it.isJsonObject }?.asJsonObject?.get("url")?.asString?.takeIf(UrlTools::isValid))
        }
        require(items.isNotEmpty()) { "La playlist ne contient aucun titre accessible" }
        return PlaylistPreview(root.get("title")?.takeIf { it.isJsonPrimitive }?.asString ?: "Playlist YouTube", items.distinctBy { it.url }, skipped)
    }
}
