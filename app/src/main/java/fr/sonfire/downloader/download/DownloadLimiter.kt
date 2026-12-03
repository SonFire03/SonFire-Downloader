package fr.sonfire.downloader.download

import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.QueueOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Les places libres suivent l’ordre persistant, même après déplacement d’une tâche. */
class DownloadLimiter(private val limit: StateFlow<Int>) {
    private val mutex = Mutex()
    private val active = MutableStateFlow<Set<String>>(emptySet())
    suspend fun <T> run(id: String, queue: StateFlow<List<DownloadTask>>, block: suspend () -> T): T {
        while (true) {
            val acquired = mutex.withLock {
                if (queue.value.none { it.id == id && it.state in QueueOrder.pendingStates }) throw CancellationException("Task no longer pending")
                val head = QueueOrder.pending(queue.value).firstOrNull { it.id !in active.value }
                if (active.value.size < limit.value.coerceIn(1, 3) && head?.id == id) {
                    active.value = active.value + id
                    true
                } else false
            }
            if (acquired) break
            combine(active, limit, queue) { running, maximum, tasks ->
                tasks.none { it.id == id && it.state in QueueOrder.pendingStates } ||
                    (running.size < maximum.coerceIn(1, 3) && QueueOrder.pending(tasks).firstOrNull { it.id !in running }?.id == id)
            }.first { it }
        }
        try { return block() } finally {
            withContext(NonCancellable) { mutex.withLock { active.value = active.value - id } }
        }
    }
}
