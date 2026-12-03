package fr.sonfire.downloader.media

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import fr.sonfire.downloader.domain.MediaPreview
import fr.sonfire.downloader.domain.NetworkProfile
import fr.sonfire.downloader.domain.UrlTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI

/** Lit uniquement les médias explicitement attachés à la publication publique demandée. */
object InstagramPublicMedia {
    fun shortcode(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.host?.lowercase() !in setOf("instagram.com", "www.instagram.com")) return null
        return Regex("^/(?:p|reel|tv)/([A-Za-z0-9_-]+)/?$").find(uri.path)?.groupValues?.get(1)
    }

    suspend fun analyze(url: String): List<MediaPreview> = withContext(Dispatchers.IO) {
        val code = shortcode(url) ?: return@withContext emptyList()
        val connection = DirectMediaProvider.open("https://www.instagram.com/p/$code/", NetworkProfile()) as HttpURLConnection
        try {
            connection.connectTimeout = 12000; connection.readTimeout = 12000
            connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/131.0.0.0 Mobile Safari/537.36")
            if (connection.responseCode != 200 || connection.url.path.startsWith("/accounts/")) return@withContext emptyList()
            val html = connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(3_000_001)
                var size = 0
                while (size < buffer.size) {
                    val count = reader.read(buffer, size, buffer.size - size)
                    if (count < 0) break
                    size += count
                }
                require(size < buffer.size)
                String(buffer, 0, size)
            }
            parse(html, code)
        } finally { connection.disconnect() }
    }

    fun parse(html: String, code: String): List<MediaPreview> {
        val results = linkedMapOf<String, MediaPreview>()
        val scripts = Regex("<script\\b[^>]*>([\\s\\S]*?)</script>", RegexOption.IGNORE_CASE)
        fun media(node: JsonElement, index: Int) {
            if (!node.isJsonObject) return
            val data = node.asJsonObject
            fun value(key: String) = data.get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val video = value("is_video") == "true" || value("__typename") == "GraphVideo"
            val link = if (video) value("video_url") else value("display_url")
            if (link.startsWith("https://") && UrlTools.isValid(link)) {
                val host = URI(link).host.orEmpty()
                if (host.endsWith(".cdninstagram.com") || host.endsWith(".fbcdn.net")) {
                    val mime = if (video) "video/mp4" else when (URI(link).path.substringAfterLast('.').lowercase()) {
                        "png" -> "image/png"; "webp" -> "image/webp"; "jpg", "jpeg" -> "image/jpeg"; else -> return
                    }
                    results[link] = MediaPreview(link, "Instagram $code — $index", mime, null, "Instagram",
                        thumbnailUrl = value("display_url").takeIf { UrlTools.isValid(it) })
                }
            }
        }
        fun visit(node: JsonElement, depth: Int) {
            if (depth > 60) return
            if (node.isJsonObject) {
                val obj = node.asJsonObject
                if (obj.get("shortcode")?.takeIf { it.isJsonPrimitive }?.asString == code) {
                    val edges = obj.getAsJsonObject("edge_sidecar_to_children")?.getAsJsonArray("edges")
                    if (edges != null) edges.forEachIndexed { index, edge -> media(edge.asJsonObject.get("node"), index + 1) }
                    else media(node, 1)
                } else obj.entrySet().forEach { visit(it.value, depth + 1) }
            } else if (node.isJsonArray) node.asJsonArray.forEach { visit(it, depth + 1) }
        }
        scripts.findAll(html).forEach { match ->
            runCatching { visit(JsonParser.parseString(match.groupValues[1].trim()), 0) }
        }
        return results.values.toList()
    }
}
