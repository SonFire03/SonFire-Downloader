package fr.sonfire.downloader.storage

import android.content.Context
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState
import java.io.File
import java.nio.file.Files

data class StorageSummary(val freeBytes: Long, val temporaryBytes: Long, val previewBytes: Long = 0, val reclaimableBytes: Long = 0)

object StorageMaintenance {
    const val MIN_AGE_MS = 24 * 60 * 60 * 1000L

    fun summary(context: Context, tasks: List<DownloadTask> = emptyList(), previewIds: Set<String> = emptySet()): StorageSummary {
        val work = File(context.filesDir, "downloads")
        val previews = File(context.cacheDir, "media-previews")
        val now = System.currentTimeMillis()
        val reclaimable = if (tasks.any { it.state in activeStates }) 0 else
            candidates(work, tasks, now).sumOf { it.length() } + candidates(previews, emptyList(), now, previewIds.map { File(previews, it) }).sumOf { it.length() }
        return StorageSummary(context.filesDir.usableSpace, safeFiles(work).sumOf { it.length() }, safeFiles(previews).sumOf { it.length() }, reclaimable)
    }

    fun clean(context: Context, tasks: List<DownloadTask>, previewIds: Set<String> = emptySet()): Long {
        val now = System.currentTimeMillis()
        val previews = File(context.cacheDir, "media-previews")
        return cleanDirectory(File(context.filesDir, "downloads"), tasks, now) +
            cleanDirectory(previews, emptyList(), now, previewIds.map { File(previews, it) })
    }

    internal fun safeFiles(directory: File): List<File> {
        if (!directory.exists() || Files.isSymbolicLink(directory.toPath())) return emptyList()
        val root = directory.canonicalFile
        return root.walkTopDown().onEnter { !Files.isSymbolicLink(it.toPath()) && (it == root || it.canonicalPath.startsWith(root.path + File.separator)) }
            .filter { !Files.isSymbolicLink(it.toPath()) && it.isFile && it.canonicalPath.startsWith(root.path + File.separator) }.toList()
    }

    internal fun candidates(directory: File, tasks: List<DownloadTask>, now: Long, extraProtected: List<File> = emptyList()): List<File> {
        val protected = (tasks.mapNotNull { it.localPath?.let(::File) } +
            tasks.filter { it.state != TaskState.COMPLETED }.map { File(directory, it.id) } + extraProtected).map { it.canonicalPath }
        return safeFiles(directory).filter { file ->
            val path = file.canonicalPath
            now >= file.lastModified() && now - file.lastModified() >= MIN_AGE_MS && protected.none { path == it || path.startsWith(it + File.separator) }
        }
    }

    internal fun cleanDirectory(directory: File, tasks: List<DownloadTask>, now: Long, extraProtected: List<File> = emptyList()): Long {
        require(tasks.none { it.state in activeStates }) { "Des tâches sont encore actives" }
        return candidates(directory, tasks, now, extraProtected).sumOf { file -> val bytes = file.length(); if (file.delete()) bytes else 0L }
    }

    val activeStates = setOf(TaskState.WAITING, TaskState.ANALYZING, TaskState.READY, TaskState.DOWNLOADING, TaskState.PROCESSING)
}
