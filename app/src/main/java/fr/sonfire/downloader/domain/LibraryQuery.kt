package fr.sonfire.downloader.domain

import java.text.Normalizer
import java.util.Locale

enum class LibraryFilter { ALL, VIDEO, GIF, PHOTO, AUDIO, ARCHIVE, ISSUES }
enum class LibrarySort { RECENT, OLDEST, TITLE, SIZE }

object LibraryQuery {
    fun kind(task: DownloadTask): LibraryFilter = when {
        task.mimeType == "image/gif" -> LibraryFilter.GIF
        task.mimeType?.startsWith("video/") == true -> LibraryFilter.VIDEO
        task.mimeType?.startsWith("image/") == true -> LibraryFilter.PHOTO
        task.mimeType?.startsWith("audio/") == true -> LibraryFilter.AUDIO
        task.mimeType == "application/zip" -> LibraryFilter.ARCHIVE
        else -> LibraryFilter.ALL
    }
    fun select(tasks: List<DownloadTask>, query: String, filter: LibraryFilter, sort: LibrarySort): List<DownloadTask> {
        val words = normalized(query).split(Regex("\\s+")).filter { it.isNotBlank() }
        val selected = tasks.filter { task ->
            val included = if (filter == LibraryFilter.ISSUES) task.state in setOf(TaskState.FAILED, TaskState.CANCELLED)
                else task.state == TaskState.COMPLETED && (filter == LibraryFilter.ALL || kind(task) == filter)
            val text = normalized(listOfNotNull(task.title, task.exportBaseName, task.exportFolder, ExportOrganization.platform("", task.url)).joinToString(" "))
            included && words.all { it in text }
        }
        return when (sort) {
            LibrarySort.RECENT -> selected.sortedWith(compareByDescending<DownloadTask> { it.createdAt }.thenBy { it.id })
            LibrarySort.OLDEST -> selected.sortedWith(compareBy<DownloadTask> { it.createdAt }.thenBy { it.id })
            LibrarySort.TITLE -> selected.sortedWith(compareBy<DownloadTask> { normalized(it.title) }.thenBy { it.id })
            LibrarySort.SIZE -> selected.sortedWith(compareByDescending<DownloadTask> { it.bytesDownloaded }.thenBy { it.id })
        }
    }
    private fun normalized(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).trim()
}
