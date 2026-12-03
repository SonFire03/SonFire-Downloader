package fr.sonfire.downloader.download

import java.io.Closeable
import java.util.concurrent.Executors

/** Cancellation must outlive the service coroutine scope while its queue drains. */
class EngineCancellation(private val stop: (String) -> Unit) : Closeable {
    private val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "SonFire-engine-stop").apply { isDaemon = true } }
    fun cancel(id: String) {
        try { executor.execute { runCatching { stop(id) } } }
        catch (_: java.util.concurrent.RejectedExecutionException) {
            // Destruction already queued the active IDs; ignore late progress callbacks.
        }
    }
    override fun close() { executor.shutdown() }
}
