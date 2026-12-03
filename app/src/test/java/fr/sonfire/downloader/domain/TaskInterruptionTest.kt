package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class TaskInterruptionTest {
    private val stored = DownloadTask("a", "https://example.com/a", "A", "image/gif", TaskState.PROCESSING,
        localPath = "/private/a/animation.gif", stage = TransferStage.EXPORTING, progress = 60, speedBytesPerSecond = 10)
    @Test fun cancellationKeepsTheLatestRecoveryFileAndClearsTransientProgress() {
        val cancelled = TaskInterruption.apply(stored, TaskState.CANCELLED)
        assertEquals(stored.localPath, cancelled.localPath)
        assertEquals(stored.mimeType, cancelled.mimeType)
        assertNull(cancelled.stage); assertNull(cancelled.progress); assertNull(cancelled.speedBytesPerSecond)
    }
    @Test fun completionCannotBeOverwrittenByLateCancellationOrFailure() {
        val done = stored.copy(state = TaskState.COMPLETED, localPath = null, contentUri = "content://media/1")
        assertEquals(done, TaskInterruption.apply(done, TaskState.CANCELLED))
        assertEquals(done, TaskInterruption.apply(done, TaskState.FAILED, "late error"))
        val cancelled = stored.copy(state = TaskState.CANCELLED)
        assertEquals(cancelled, TaskInterruption.apply(cancelled, TaskState.FAILED, "late error"))
    }
    @Test fun serviceShutdownDoesNotEraseAnAlreadyRecordedFailure() {
        val failed = stored.copy(state = TaskState.FAILED, error = "Android timeout")
        assertEquals(failed, TaskInterruption.apply(failed, TaskState.CANCELLED))
    }
    @Test fun failurePreservesTheSourceForExportRecovery() {
        val failed = TaskInterruption.apply(stored, TaskState.FAILED, "export refused")
        assertEquals(stored.localPath, failed.localPath)
        assertEquals("export refused", failed.error)
        assertEquals(TaskState.FAILED, failed.state)
    }
}
