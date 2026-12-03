package fr.sonfire.downloader.domain

/** Retain history on refused/failed file deletion; remove all references only after success. */
object LibraryFileRemoval {
    fun delete(task: DownloadTask, references: List<DownloadTask>, playingUris: Set<String>,
        deleteFile: (DownloadTask) -> Boolean, removeHistory: (String) -> Unit): Boolean {
        val uri = task.contentUri ?: return false
        if (task.state != TaskState.COMPLETED || !uri.startsWith("content://") || uri in playingUris) return false
        val matching = references.filter { it.contentUri == uri }
        if (matching.any { it.state !in setOf(TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED) }) return false
        if (!deleteFile(task)) return false
        (matching.filter { it.state == TaskState.COMPLETED }.map { it.id } + task.id).distinct().forEach(removeHistory)
        return true
    }
}
