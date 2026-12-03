package fr.sonfire.downloader.domain

/** Clipboard data stays in memory; extraction never analyzes or downloads a link. */
object ClipboardLinks {
    const val MAX_TEXT_LENGTH = 65536
    fun parse(text: String): List<String> {
        require(text.length <= MAX_TEXT_LENGTH) { "CLIPBOARD_TOO_LARGE" }
        val links = UrlTools.extractAll(text)
        require(links.isNotEmpty()) { "CLIPBOARD_NO_LINK" }
        require(links.size <= 20) { "CLIPBOARD_TOO_MANY_LINKS" }
        return links
    }
}
