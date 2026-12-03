package fr.sonfire.downloader.domain

import java.net.URI

object UrlTools {
    private val candidate = Regex("https?://[^\\s<>\\\"]+", RegexOption.IGNORE_CASE)
    private val trailing = charArrayOf('.', ',', ';', ':', '!', '?', ')', ']', '}')

    fun extract(text: String): String? = candidate.find(text)?.value
        ?.trimEnd(*trailing)
        ?.takeIf(::isValid)

    fun extractAll(text: String): List<String> = candidate.findAll(text).map { it.value.trimEnd(*trailing) }
        .filter(::isValid).distinct().toList()

    fun isValid(value: String): Boolean = runCatching {
        val uri = URI(value)
        (uri.scheme == "http" || uri.scheme == "https") && !uri.host.isNullOrBlank()
    }.getOrDefault(false)

    fun safeFileName(value: String): String {
        val cleaned = value.replace(Regex("[\\p{Cntrl}\\\\/:*?\"<>|]"), "_").trim().trim('.')
        return cleaned.take(100).ifBlank { "media" }
    }
}
