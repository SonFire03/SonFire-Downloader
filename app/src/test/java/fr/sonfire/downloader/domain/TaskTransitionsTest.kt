package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class TaskTransitionsTest {
    @Test fun `normal download path is allowed`() {
        assertTrue(TaskTransitions.canMove(TaskState.WAITING, TaskState.ANALYZING))
        assertTrue(TaskTransitions.canMove(TaskState.ANALYZING, TaskState.READY))
        assertTrue(TaskTransitions.canMove(TaskState.READY, TaskState.DOWNLOADING))
        assertTrue(TaskTransitions.canMove(TaskState.DOWNLOADING, TaskState.COMPLETED))
    }
    @Test fun `completed task cannot silently restart`() { assertFalse(TaskTransitions.canMove(TaskState.COMPLETED, TaskState.DOWNLOADING)) }
}
