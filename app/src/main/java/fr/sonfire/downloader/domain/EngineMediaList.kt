package fr.sonfire.downloader.domain

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** Indices yt-dlp conservés, y compris lorsque certaines entrées sont indisponibles. */
object EngineMediaList {
    fun parse(body: String, source: String, syndication: Boolean = false): List<MediaPreview> {
        val root = JsonParser.parseString(body).asJsonObject
        val entries = root.get("entries")?.takeIf { it.isJsonArray }?.asJsonArray
        val nodes = entries?.mapIndexedNotNull { index, node ->
            node.takeIf { it.isJsonObject }?.asJsonObject?.let { it to (it.number("playlist_index")?.takeIf { n -> n in 1..Int.MAX_VALUE }?.toInt() ?: (index + 1)) }
        } ?: listOf(root to null)
        return nodes.mapNotNull { (data, index) ->
            val formats = data.get("formats")?.takeIf { it.isJsonArray }?.asJsonArray?.mapNotNull { it.takeIf { it.isJsonObject }?.asJsonObject }.orEmpty()
            if (formats.isEmpty() && !UrlTools.isValid(data.text("url"))) return@mapNotNull null
            val hasAudio = formats.any { it.text("acodec").let { codec -> codec.isNotBlank() && codec != "none" } }
            val choices = formats.mapNotNull { f ->
                val id = f.text("format_id")
                if (!id.matches(Regex("[A-Za-z0-9_.-]+"))) return@mapNotNull null
                val video = f.text("vcodec") != "none"
                val audio = f.text("acodec") != "none"
                if (!video && !audio) return@mapNotNull null
                val merge = video && !audio && hasAudio
                val selector = if (merge) "$id+bestaudio/$id" else id
                val label = if (video) "${f.number("height") ?: 0}p · ${f.text("ext")} · ${if (audio) "audio inclus" else if (merge) "fusion audio" else "sans audio"}"
                    else "Audio · ${f.text("ext")}"
                MediaFormat(selector, label, f.number("filesize")?.takeIf { it > 0 && !merge })
            }.distinctBy { it.selector }
            val audioOnly = (formats.isNotEmpty() && formats.all { it.text("vcodec") == "none" } && hasAudio) ||
                (formats.isEmpty() && data.text("vcodec") == "none" && data.text("acodec").let { it.isNotBlank() && it != "none" })
            MediaPreview(source, data.text("title").ifBlank { root.text("title").ifBlank { "Média" } } + if (index != null) " — $index" else "",
                if (audioOnly) EngineOutput.AUDIO else EngineOutput.VIDEO, null, data.text("extractor").ifBlank { root.text("extractor").ifBlank { "yt-dlp" } }, choices,
                selectedFormat = if (audioOnly) "bestaudio" else null, syndication = syndication,
                thumbnailUrl = data.text("thumbnail").takeIf(UrlTools::isValid),
                author = data.text("uploader").takeIf { it.isNotBlank() },
                durationSeconds = data.number("duration")?.takeIf { it >= 0 },
                playlistIndex = index, convertToGif = GifOutput.detected(data))
        }.also { require(it.isNotEmpty()) { "Aucun média disponible dans la publication" } }
    }

    private fun JsonObject.text(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
    private fun JsonObject.number(key: String) = get(key)?.takeIf { it.isJsonPrimitive }?.asString?.toDoubleOrNull()?.toLong()
}
