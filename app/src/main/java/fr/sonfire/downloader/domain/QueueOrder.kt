package fr.sonfire.downloader.domain

object QueueOrder {
    val pendingStates = setOf(TaskState.READY, TaskState.WAITING)
    val activeStates = setOf(TaskState.ANALYZING, TaskState.DOWNLOADING, TaskState.PROCESSING)
    fun pending(tasks: List<DownloadTask>) = tasks.filter { it.state in pendingStates }
        .sortedWith(compareBy<DownloadTask> { it.queuePosition }.thenBy { it.createdAt }.thenBy { it.id })
    fun failures(tasks: List<DownloadTask>): List<DownloadTask> {
        val retried = tasks.mapNotNull { it.retryOf }.toSet()
        return tasks.filter { it.state == TaskState.FAILED && it.id !in retried }.sortedByDescending { it.createdAt }
    }
    fun move(tasks: List<DownloadTask>, id: String, direction: Int): List<DownloadTask> {
        require(direction == -1 || direction == 1)
        val ordered = pending(tasks).toMutableList()
        val index = ordered.indexOfFirst { it.id == id }
        if (index < 0 || index + direction !in ordered.indices) return ordered
        java.util.Collections.swap(ordered, index, index + direction)
        return ordered
    }
}
