package fr.sonfire.downloader.domain

object EngineOutput {
    const val VIDEO = "application/x-sonfire-ytdlp"
    const val AUDIO = "audio/x-sonfire-ytdlp"
    fun isEngine(mime: String?) = mime == VIDEO || mime == AUDIO
    fun taskMime(item: MediaPreview): String? = if (item.mimeType == VIDEO &&
        (item.selectedFormat == "bestaudio" || item.formats.any { it.selector == item.selectedFormat && it.label.startsWith("Audio") })) AUDIO else item.mimeType
    fun audioMime(extension: String): String = when (extension.lowercase()) {
        "webm" -> "audio/webm"; "m4a", "mp4" -> "audio/mp4"; "mp3" -> "audio/mpeg"
        "opus", "ogg" -> "audio/ogg"; "mka", "mkv" -> "audio/x-matroska"; "aac" -> "audio/aac"
        "flac" -> "audio/flac"; "wav" -> "audio/wav"; else -> "application/octet-stream"
    }
}
