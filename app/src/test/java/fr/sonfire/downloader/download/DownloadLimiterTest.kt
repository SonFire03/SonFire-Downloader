package fr.sonfire.downloader.download

import fr.sonfire.downloader.domain.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.*
import org.junit.Test

class DownloadLimiterTest {
    private fun task(id: String, position: Long) = DownloadTask(id, "https://example.com/$id", id, "video/mp4", TaskState.READY, queuePosition = position)
    private fun activate(queue: MutableStateFlow<List<DownloadTask>>, id: String) {
        queue.value = queue.value.map { if (it.id == id) it.copy(state = TaskState.DOWNLOADING) else it }
    }
    @Test fun cancellationReleasesSlotForQueuedTask() = runBlocking {
        val queue = MutableStateFlow(listOf(task("1", 1), task("2", 2)))
        val limiter = DownloadLimiter(MutableStateFlow(1))
        val entered = CompletableDeferred<Unit>()
        val first = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("1", queue) { activate(queue, "1"); awaitCancellation() } }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("2", queue) { activate(queue, "2"); entered.complete(Unit) } }
        assertFalse(entered.isCompleted)
        first.cancelAndJoin()
        withTimeout(2000) { entered.await(); second.join() }
    }
    @Test fun increasingLimitWakesWaitingTask() = runBlocking {
        val queue = MutableStateFlow(listOf(task("1", 1), task("2", 2)))
        val limit = MutableStateFlow(1)
        val limiter = DownloadLimiter(limit)
        val entered = CompletableDeferred<Unit>()
        val first = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("1", queue) { activate(queue, "1"); awaitCancellation() } }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("2", queue) { activate(queue, "2"); entered.complete(Unit) } }
        assertFalse(entered.isCompleted)
        limit.value = 2
        withTimeout(2000) { entered.await(); second.join() }
        first.cancelAndJoin()
    }
    @Test fun movingPendingTaskChangesWhichOneActuallyStartsNext() = runBlocking {
        val queue = MutableStateFlow(listOf(task("1", 1), task("2", 2), task("3", 3)))
        val limiter = DownloadLimiter(MutableStateFlow(1))
        val started = mutableListOf<String>()
        val first = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("1", queue) { activate(queue, "1"); awaitCancellation() } }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("2", queue) { activate(queue, "2"); started += "2" } }
        val third = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("3", queue) { activate(queue, "3"); started += "3" } }
        queue.value = queue.value.map { if (it.id == "3") it.copy(queuePosition = 0) else it }
        first.cancelAndJoin()
        withTimeout(2000) { second.join(); third.join() }
        assertEquals(listOf("3", "2"), started)
    }
    @Test fun loweringLimitDoesNotCancelRunningTasksOrStartAnotherTooEarly() = runBlocking {
        val queue = MutableStateFlow(listOf(task("1", 1), task("2", 2), task("3", 3)))
        val limit = MutableStateFlow(2)
        val limiter = DownloadLimiter(limit)
        val entered = CompletableDeferred<Unit>()
        val first = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("1", queue) { activate(queue, "1"); awaitCancellation() } }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("2", queue) { activate(queue, "2"); awaitCancellation() } }
        val third = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("3", queue) { activate(queue, "3"); entered.complete(Unit) } }
        limit.value = 1
        first.cancelAndJoin()
        yield()
        assertTrue(second.isActive)
        assertFalse(entered.isCompleted)
        second.cancelAndJoin()
        withTimeout(2000) { entered.await(); third.join() }
    }

    @Test fun cancellingWaitingTasksNeverStartsTheirTransfer() = runBlocking {
        val queue = MutableStateFlow(listOf(task("1", 1), task("2", 2)))
        val limiter = DownloadLimiter(MutableStateFlow(1))
        val first = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("1", queue) { activate(queue, "1"); awaitCancellation() } }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("2", queue) { fail("Cancelled task must not start") } }
        queue.value = queue.value.map { if (it.id == "2") it.copy(state = TaskState.CANCELLED) else it }
        withTimeout(2000) { second.join() }
        assertTrue(second.isCancelled)
        assertTrue(first.isActive)
        first.cancelAndJoin()
    }
    @Test fun cancellingOneOfTwoTransfersLeavesTheOtherRunningToCompletion() = runBlocking {
        val queue = MutableStateFlow(listOf(task("a", 1), task("b", 2)))
        val limiter = DownloadLimiter(MutableStateFlow(2))
        val releaseSecond = CompletableDeferred<Unit>()
        var secondFinished = false
        val first = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("a", queue) { activate(queue, "a"); awaitCancellation() } }
        val second = launch(start = CoroutineStart.UNDISPATCHED) { limiter.run("b", queue) { activate(queue, "b"); releaseSecond.await(); secondFinished = true } }
        first.cancelAndJoin()
        assertTrue(second.isActive)
        assertFalse(secondFinished)
        releaseSecond.complete(Unit)
        withTimeout(2000) { second.join() }
        assertTrue(secondFinished)
    }
}
