package fr.sonfire.downloader.domain

object MediaSelection {
    fun tasks(items: List<MediaPreview>, selectedKeys: Set<String>, newId: () -> String): List<DownloadTask> =
        items.filter { it.selectionKey in selectedKeys }.map { task(it, newId()) }

    fun task(item: MediaPreview, id: String) = DownloadTask(id, item.url, item.title, EngineOutput.taskMime(item), TaskState.READY,
        totalBytes = item.sizeBytes, formatSelector = item.selectedFormat, syndication = item.syndication, playlistIndex = item.playlistIndex, convertToGif = item.convertToGif)

    fun engineOptions(index: Int?): List<Pair<String, String?>> {
        if (index == null) return listOf("--no-playlist" to null)
        require(index > 0)
        return listOf("--yes-playlist" to null, "--playlist-items" to index.toString())
    }
}
