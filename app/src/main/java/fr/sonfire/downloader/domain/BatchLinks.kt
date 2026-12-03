package fr.sonfire.downloader.domain

import fr.sonfire.downloader.download.ArchivePlan
import fr.sonfire.downloader.download.ArchiveTrack
import fr.sonfire.downloader.media.LinkListing

data class BatchLink(val url: String, val selected: Boolean = true, val listing: LinkListing? = null, val error: String? = null)
data class BatchState(val input: String = "", val links: List<BatchLink> = emptyList(), val analyzing: Boolean = false,
    val current: Int = 0, val total: Int = 0, val queueing: Boolean = false, val submitted: Boolean = false,
    val notice: String? = null, val error: String? = null, val id: String = java.util.UUID.randomUUID().toString())

object BatchLinks {
    const val MAX_LINKS = 20
    fun parse(text: String): List<BatchLink> {
        val urls = UrlTools.extractAll(text)
        require(urls.isNotEmpty()) { "NO_LINKS" }
        require(urls.size <= MAX_LINKS) { "TOO_MANY_LINKS" }
        return urls.map { BatchLink(it) }
    }
    fun tasks(listing: LinkListing, newId: () -> String): List<DownloadTask> {
        require(listing.items.isNotEmpty())
        val title = listing.playlistTitle
        if (title != null) {
            val plan = ArchivePlan(title, listing.items.map { ArchiveTrack(it.title, it.url) })
            return listOf(DownloadTask(newId(), listing.source, title, "application/x-sonfire-playlist-zip", TaskState.READY, archivePlan = plan.encode()))
        }
        val group = if (listing.items.size > 1) newId() else null
        return listing.items.mapIndexed { index, item -> MediaSelection.task(item, newId()).copy(galleryGroup = group, galleryIndex = index) }
    }
}
