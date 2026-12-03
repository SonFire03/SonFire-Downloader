package fr.sonfire.downloader.download

import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class EngineCancellationTest {
    @Test fun closingTheDispatcherDoesNotDropQueuedCancellation() {
        val completed = CountDownLatch(1)
        val stopped = java.util.Collections.synchronizedList(mutableListOf<String>())
        val dispatcher = EngineCancellation { id -> stopped += id; completed.countDown() }
        dispatcher.cancel("first-task")
        dispatcher.close()
        dispatcher.cancel("late-progress")
        assertTrue(completed.await(2, TimeUnit.SECONDS))
        assertEquals(listOf("first-task"), stopped.toList())
        assertFalse(stopped.contains("another-task"))
    }
}
