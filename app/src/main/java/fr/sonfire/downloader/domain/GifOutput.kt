package fr.sonfire.downloader.domain

import com.google.gson.JsonObject
import java.net.URI
import java.io.File

object GifOutput {
    fun detected(data: JsonObject): Boolean {
        fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
        if (data.text("media_type") == "animated_gif" || data.text("ext") == "gif" || data.text("is_gif") == "true") return true
        val urls = buildList {
            add(data.text("url"))
            data.get("formats")?.takeIf { it.isJsonArray }?.asJsonArray?.forEach { if (it.isJsonObject) add(it.asJsonObject.text("url")) }
        }
        return urls.any(::animationUrl)
    }

    fun animationUrl(url: String): Boolean {
        val uri = runCatching { URI(url) }.getOrNull()
        return uri?.host == "video.twimg.com" && uri.path.orEmpty().startsWith("/tweet_video/")
    }

    fun isGif(file: File): Boolean = file.inputStream().use { input ->
        val header = ByteArray(6)
        input.read(header) == 6 && String(header, Charsets.US_ASCII) in setOf("GIF87a", "GIF89a")
    }

    fun arguments(source: File, target: File, width: Int = 640, fps: Int = 15): List<String> {
        require(width in listOf(320, 480, 640, 960) && fps in listOf(10, 15, 20, 25))
        return listOf(
        "-nostdin", "-hide_banner", "-loglevel", "error", "-n", "-threads", "1",
        "-protocol_whitelist", "file,pipe", "-i", source.absolutePath, "-an", "-filter_complex_threads", "1",
        "-filter_complex", "fps=$fps,scale=w='min($width,iw)':h=-1:flags=lanczos,split[a][b];[a]palettegen=stats_mode=diff[p];[b][p]paletteuse=dither=sierra2_4a",
        "-loop", "0", "-f", "gif", target.absolutePath)
    }
}
