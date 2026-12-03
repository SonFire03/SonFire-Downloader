package fr.sonfire.downloader.domain

import java.net.URI
import java.time.LocalDate

enum class FolderOrganization { NONE, PLATFORM, PLATFORM_PLAYLIST }
enum class FileNaming { TITLE, PLATFORM_TITLE, DATE_TITLE }

object ExportOrganization {
    fun platform(provider: String, url: String): String {
        ExtendedPlatform.forUrl(url)?.let { return it.label }
        val text = provider.lowercase() + " " + runCatching { URI(url).host.orEmpty().lowercase() }.getOrDefault("")
        return when {
            "youtube" in text || "youtu.be" in text -> "YouTube"
            "instagram" in text || "fbcdn" in text -> "Instagram"
            "twitter" in text || "twimg" in text || runCatching { URI(url).host in setOf("x.com", "www.x.com") }.getOrDefault(false) -> "X"
            "reddit" in text || "redd.it" in text -> "Reddit"
            "tiktok" in text -> "TikTok"
            "telegram" in text || "t.me" in text -> "Telegram"
            else -> "Autres"
        }
    }
    fun folder(mode: FolderOrganization, platform: String, playlist: String?): String? = when (mode) {
        FolderOrganization.NONE -> null
        FolderOrganization.PLATFORM -> segment(platform)
        FolderOrganization.PLATFORM_PLAYLIST -> listOfNotNull(segment(platform), playlist?.let(::segment)).joinToString("/")
    }
    fun baseName(style: FileNaming, platform: String, title: String, date: LocalDate = LocalDate.now()): String =
        UrlTools.safeFileName(when (style) {
            FileNaming.TITLE -> title
            FileNaming.PLATFORM_TITLE -> "$platform - $title"
            FileNaming.DATE_TITLE -> "$date - $title"
        })
    fun segments(folder: String?): List<String> = folder?.split('/')?.map(::segment).orEmpty()
    private fun segment(value: String) = UrlTools.safeFileName(value).take(64)
}
