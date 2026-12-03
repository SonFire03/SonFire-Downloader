package fr.sonfire.downloader.domain

/** Resolve from the latest stored row, never from stale transfer progress. */
object TaskInterruption {
    fun apply(current: DownloadTask, state: TaskState, error: String? = null): DownloadTask {
        require(state == TaskState.CANCELLED || state == TaskState.FAILED)
        if (current.state in setOf(TaskState.COMPLETED, TaskState.CANCELLED) || (current.state == TaskState.FAILED && state == TaskState.CANCELLED)) return current
        return current.copy(state = state, error = error, progress = null, speedBytesPerSecond = null, etaSeconds = null, stage = null)
    }
}
