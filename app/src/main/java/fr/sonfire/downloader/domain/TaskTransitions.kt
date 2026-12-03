package fr.sonfire.downloader.domain

object TaskTransitions {
    private val allowed = mapOf(
        TaskState.WAITING to setOf(TaskState.ANALYZING, TaskState.CANCELLED),
        TaskState.ANALYZING to setOf(TaskState.READY, TaskState.FAILED, TaskState.CANCELLED),
        TaskState.READY to setOf(TaskState.DOWNLOADING, TaskState.CANCELLED),
        TaskState.DOWNLOADING to setOf(TaskState.PROCESSING, TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED),
        TaskState.PROCESSING to setOf(TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED),
        TaskState.FAILED to setOf(TaskState.WAITING, TaskState.ANALYZING, TaskState.CANCELLED),
        TaskState.COMPLETED to emptySet(), TaskState.CANCELLED to emptySet(),
    )
    fun canMove(from: TaskState, to: TaskState) = to in allowed.getValue(from)
}
