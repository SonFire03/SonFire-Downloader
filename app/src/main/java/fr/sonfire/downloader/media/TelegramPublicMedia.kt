package fr.sonfire.downloader.media

import fr.sonfire.downloader.domain.MediaPreview
import fr.sonfire.downloader.domain.UrlTools
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URI
import java.util.concurrent.TimeUnit

/** Médias explicitement publiés dans le widget web officiel d'un message public. */
object TelegramPublicMedia {
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val hosts = setOf("t.me", "www.t.me", "telegram.me", "www.telegram.me")

    fun isTelegram(url: String) = runCatching { URI(url).host?.lowercase() in hosts }.getOrDefault(false)

    fun publicPost(url: String): String? {
        val uri = runCatching { URI(url) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host?.lowercase() !in hosts || uri.rawUserInfo != null) return null
        val match = Regex("^/(?:s/)?([A-Za-z][A-Za-z0-9_]{3,31})/([0-9]+)/?$").matchEntire(uri.path) ?: return null
        if (match.groupValues[1] in setOf("joinchat", "addlist", "share", "proxy", "socks")) return null
        return "https://t.me/${match.groupValues[1]}/${match.groupValues[2]}"
    }

    suspend fun analyze(url: String): List<MediaPreview> = withContext(Dispatchers.IO) {
        val canonical = publicPost(url) ?: return@withContext emptyList()
        val single = URI(url).rawQuery?.split('&')?.any { it.substringBefore('=') == "single" } == true
        val request = Request.Builder().url("$canonical?embed=1${if (single) "&single=1" else ""}").header("User-Agent", "Mozilla/5.0 SonFire/0.13").build()
        http.newCall(request).execute().use { response ->
            check(response.isSuccessful) { "Telegram HTTP ${response.code}" }
            val body = response.body ?: return@use emptyList()
            val bytes = body.byteStream().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    require(output.size() + read <= 2_000_000) { "Aperçu Telegram trop volumineux" }
                    output.write(buffer, 0, read)
                }
                output.toByteArray()
            }
            parse(bytes.toString(Charsets.UTF_8), canonical)
        }
    }

    private fun attributes(tag: String): Map<String, String> = Regex("([A-Za-z_:][A-Za-z0-9_:.-]*)\\s*=\\s*([\"'])(.*?)\\2", RegexOption.DOT_MATCHES_ALL)
        .findAll(tag).associate { it.groupValues[1].lowercase() to decode(it.groupValues[3]) }

    private fun decode(value: String) = value.replace("&amp;", "&").replace("&#39;", "'").replace("&quot;", "\"")

    fun parse(html: String, canonicalUrl: String): List<MediaPreview> {
        val canonical = publicPost(canonicalUrl) ?: return emptyList()
        val channel = URI(canonical).path.split('/')[1]
        val postId = canonical.substringAfterLast('/')
        val result = linkedMapOf<String, MediaPreview>()
        val markup = Regex("<script\\b[^>]*>[\\s\\S]*?</script>", RegexOption.IGNORE_CASE).replace(html, "")
        for (match in Regex("<(?:a|video)\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(markup)) {
            val tag = match.value
            val attr = attributes(tag)
            val video = tag.startsWith("<video", true)
            val classes = attr["class"].orEmpty().split(Regex("\\s+"))
            if (!video && "tgme_widget_message_photo_wrap" !in classes) continue
            val link = if (video) attr["src"] else Regex("background-image\\s*:\\s*url\\(\\s*['\"]?([^'\")]+)", RegexOption.IGNORE_CASE)
                .find(attr["style"].orEmpty())?.groupValues?.get(1)
            if (link == null || !UrlTools.isValid(link)) continue
            val uri = URI(link)
            val host = uri.host.lowercase()
            if (uri.scheme != "https" || !setOf("cdn-telegram.org", "telegram-cdn.org", "telesco.pe", "t.me").any { host == it || host.endsWith(".$it") }) continue
            val extension = uri.path.substringAfterLast('.').lowercase()
            val mime = if (video) when (extension) {
                "mp4" -> "video/mp4"; "webm" -> "video/webm"; else -> continue
            } else when (extension) {
                "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"; "gif" -> "image/gif"; else -> continue
            }
            result[link] = MediaPreview(link, "Telegram $channel / $postId — ${result.size + 1}", mime, null, "Telegram",
                thumbnailUrl = if (video) attr["poster"]?.takeIf(UrlTools::isValid) else link, author = "@$channel")
        }
        return result.values.toList()
    }
}
