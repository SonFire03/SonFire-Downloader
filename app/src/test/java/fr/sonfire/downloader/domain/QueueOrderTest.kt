package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class QueueOrderTest {
    private fun task(id: String, state: TaskState, rank: Long) = DownloadTask(id, "https://example.com/$id", id, "video/mp4", state, queuePosition = rank)
    @Test fun onlyPendingTasksCanBeReordered() {
        val tasks = listOf(task("active", TaskState.DOWNLOADING, 0), task("a", TaskState.READY, 1), task("b", TaskState.WAITING, 2), task("done", TaskState.COMPLETED, 3))
        assertEquals(listOf("b", "a"), QueueOrder.move(tasks, "b", -1).map { it.id })
        assertEquals(listOf("a", "b"), QueueOrder.move(tasks, "active", 1).map { it.id })
    }
    @Test fun movingAtBoundaryDoesNotLoseOrDuplicateTasks() {
        val tasks = listOf(task("a", TaskState.READY, 1), task("b", TaskState.READY, 2))
        assertEquals(listOf("a", "b"), QueueOrder.move(tasks, "a", -1).map { it.id })
        assertEquals(listOf("a", "b"), QueueOrder.move(tasks, "b", 1).map { it.id })
    }
    @Test fun retryLineageKeepsOnlyLatestUnresolvedFailureInQueue() {
        val original = task("old", TaskState.FAILED, 0)
        val retry = task("new", TaskState.READY, 1).copy(retryOf = original.id)
        assertTrue(QueueOrder.failures(listOf(original, retry)).isEmpty())
        assertEquals(listOf("new"), QueueOrder.failures(listOf(original, retry.copy(state = TaskState.FAILED))).map { it.id })
    }
}
