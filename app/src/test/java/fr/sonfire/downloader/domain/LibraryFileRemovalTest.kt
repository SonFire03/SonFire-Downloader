package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class LibraryFileRemovalTest {
    private val task = DownloadTask("a", "https://example.org/video", "Video", "video/mp4", TaskState.COMPLETED,
        contentUri = "content://media/external/video/media/1")

    @Test fun failedDeletionKeepsHistoryAndOtherFiles() {
        val removed = mutableListOf<String>()
        assertFalse(LibraryFileRemoval.delete(task, listOf(task), emptySet(), { false }, removed::add))
        assertTrue(removed.isEmpty())
    }
    @Test fun permissionFailureKeepsHistory() {
        val removed = mutableListOf<String>()
        try {
            LibraryFileRemoval.delete(task, listOf(task), emptySet(), { throw SecurityException() }, removed::add)
            fail("Expected permission failure")
        } catch (_: SecurityException) { }
        assertTrue(removed.isEmpty())
    }
    @Test fun playingFileAndActiveReferencesAreNeverDeleted() {
        var calls = 0
        val delete: (DownloadTask) -> Boolean = { calls++; true }
        assertFalse(LibraryFileRemoval.delete(task, listOf(task), setOf(task.contentUri!!), delete, { fail() }))
        TaskState.entries.filter { it !in setOf(TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED) }.forEach { state ->
            assertFalse(LibraryFileRemoval.delete(task, listOf(task, task.copy(id = "active", state = state)), emptySet(), delete, { fail() }))
        }
        assertEquals(0, calls)
    }
    @Test fun successfulDeletionRemovesAllCompletedReferencesButKeepsOtherFiles() {
        val removed = mutableListOf<String>()
        val other = task.copy(id = "other", contentUri = "content://media/external/video/media/2")
        var deleted = 0
        assertTrue(LibraryFileRemoval.delete(task, listOf(task, task.copy(id = "copy"), other), emptySet(),
            { deleted++; true }, removed::add))
        assertEquals(1, deleted)
        assertEquals(listOf("a", "copy"), removed)
    }
    @Test fun invalidOrUnfinishedEntriesCannotDeleteFiles() {
        listOf(task.copy(contentUri = null), task.copy(contentUri = "file:///tmp/anything"), task.copy(state = TaskState.FAILED)).forEach {
            assertFalse(LibraryFileRemoval.delete(it, listOf(it), emptySet(), { fail(); true }, { fail() }))
        }
    }
}
