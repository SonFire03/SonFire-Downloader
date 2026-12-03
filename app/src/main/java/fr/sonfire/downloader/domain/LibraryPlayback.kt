package fr.sonfire.downloader.domain

data class LibraryPlayback(val items: List<DownloadTask>, val index: Int) {
    init { require(items.isNotEmpty() && index in items.indices) }
    val current: DownloadTask get() = items[index]
    fun move(delta: Int): LibraryPlayback = copy(index = (index + delta).coerceIn(items.indices))
    companion object {
        fun playable(task: DownloadTask) = task.state == TaskState.COMPLETED && task.contentUri?.startsWith("content://") == true &&
            listOf("image/", "video/", "audio/").any { task.mimeType?.startsWith(it) == true }
        fun open(task: DownloadTask, tasks: List<DownloadTask>): LibraryPlayback? {
            if (!playable(task)) return null
            val group = task.galleryGroup?.let { id -> tasks.filter { it.galleryGroup == id && playable(it) }.sortedBy { it.galleryIndex } }.orEmpty()
            val items = if (group.any { it.id == task.id }) group else listOf(task)
            return LibraryPlayback(items, items.indexOfFirst { it.id == task.id })
        }
    }
}
