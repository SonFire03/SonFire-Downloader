package fr.sonfire.downloader.media

import fr.sonfire.downloader.domain.MediaPreview
import fr.sonfire.downloader.domain.NetworkProfile
import fr.sonfire.downloader.domain.UrlTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonParser
import java.net.HttpURLConnection
import java.net.URI

/** Adaptateur de médias publics ; une réponse refusée n'est jamais contournée. */
object RedditImages {
    fun endpoint(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.host?.lowercase() !in setOf("reddit.com", "www.reddit.com", "old.reddit.com")) return null
        val id = Regex("/(?:comments|gallery)/([a-zA-Z0-9]+)(?:/|$)").find(uri.path)?.groupValues?.get(1) ?: return null
        return "https://www.reddit.com/comments/$id.json?raw_json=1&limit=1"
    }

    suspend fun analyze(url: String, context: android.content.Context): List<MediaPreview> = withContext(Dispatchers.IO) {
        val endpoint = endpoint(url) ?: return@withContext emptyList()
        val connection = DirectMediaProvider.open(endpoint, NetworkProfile()) as HttpURLConnection
        try {
            connection.connectTimeout = 15000; connection.readTimeout = 15000
            connection.setRequestProperty("User-Agent", "android:fr.sonfire.downloader:0.4.0")
            connection.instanceFollowRedirects = false
            fr.sonfire.downloader.storage.InstagramSessionStore.forUrl(context, endpoint) { file ->
                if (file != null) {
                    val header = fr.sonfire.downloader.domain.InstagramCookies.requestHeader(file.readText(), endpoint)
                    if (header.isNotBlank()) connection.setRequestProperty("Cookie", header)
                }
            }
            if (connection.responseCode != 200) return@withContext emptyList()
            val body = connection.inputStream.bufferedReader().use { reader ->
                val chars = CharArray(2_000_001)
                var size = 0
                while (size < chars.size) {
                    val read = reader.read(chars, size, chars.size - size)
                    if (read < 0) break
                    size += read
                }
                require(size < chars.size) { "Réponse trop volumineuse" }
                String(chars, 0, size)
            }
            parse(body)
        } finally { connection.disconnect() }
    }

    fun parse(body: String): List<MediaPreview> {
        val post = JsonParser.parseString(body).path(0).path("data").path("children").path(0).path("data")
        val title = post.path("title").asText("Reddit")
        val metadata = post.path("media_metadata")
        val items = post.path("gallery_data").path("items")
        val result = mutableListOf<MediaPreview>()
        for ((index, item) in (if (items.isJsonArray) items.asJsonArray.toList() else emptyList()).withIndex()) {
            val media = metadata.path(item.path("media_id").asText())
            val mime = media.path("m").asText()
            // Les versions MP4 d'images animées ne sont pas présentées comme de vrais GIF.
            val source = media.path("s")
            val gif = source.path("gif").asText()
            val mp4 = source.path("mp4").asText()
            val link = when (mime) {
                "image/gif" -> gif.ifBlank { mp4 }
                "video/mp4" -> mp4.ifBlank { source.path("u").asText() }
                else -> source.path("u").asText()
            }
            val actualMime = if (mime == "image/gif" && gif.isBlank() && mp4.isNotBlank()) "video/mp4" else mime
            if ((actualMime.startsWith("image/") || actualMime == "video/mp4") && UrlTools.isValid(link)) {
                val thumbs = media.path("p")
                val thumb = if (thumbs.isJsonArray && thumbs.asJsonArray.size() > 0) thumbs.path(minOf(2, thumbs.asJsonArray.size() - 1)).path("u").asText() else ""
                result += MediaPreview(link, "$title — ${index + 1}", actualMime, null, "Reddit",
                    convertToGif = mime == "image/gif" && actualMime == "video/mp4",
                    thumbnailUrl = thumb.takeIf(UrlTools::isValid), author = post.path("author").asText().takeIf { it.isNotBlank() })
            }
        }
        if (result.isEmpty()) {
            val video = post.path("secure_media").path("reddit_video").takeUnless { it.isJsonNull }
                ?: post.path("media").path("reddit_video")
            val fallback = video.path("fallback_url").asText()
            if (video.path("is_gif").asBooleanOrFalse() && UrlTools.isValid(fallback)) {
                result += MediaPreview(fallback, title, "video/mp4", null, "Reddit", convertToGif = true)
            }
            val link = post.path("url_overridden_by_dest").asText()
            val uri = runCatching { URI(link) }.getOrNull()
            val mime = when (uri?.path?.substringAfterLast('.')?.lowercase()) {
                "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "gif" -> "image/gif"; "webp" -> "image/webp"; else -> null
            }
            if (uri?.host == "i.redd.it" && mime != null && UrlTools.isValid(link)) result += MediaPreview(link, title, mime, null, "Reddit")
        }
        return result
    }

    private fun JsonElement.path(key: String): JsonElement = if (isJsonObject) asJsonObject.get(key) ?: JsonNull.INSTANCE else JsonNull.INSTANCE
    private fun JsonElement.path(index: Int): JsonElement = if (isJsonArray && index < asJsonArray.size()) asJsonArray[index] else JsonNull.INSTANCE
    private fun JsonElement.asText(default: String = ""): String = if (isJsonPrimitive && asJsonPrimitive.isString) asString else default
    private fun JsonElement.asBooleanOrFalse(): Boolean = isJsonPrimitive && asJsonPrimitive.isBoolean && asBoolean
}
