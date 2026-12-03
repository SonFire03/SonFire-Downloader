package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class LibraryQueryTest {
    private fun item(id: String, title: String, mime: String, time: Long, state: TaskState = TaskState.COMPLETED) =
        DownloadTask(id, "https://x.com/example/status/$id", title, mime, state, createdAt = time)

    @Test fun completedFilesAreSeparateFromIssuesAndActiveTransfers() {
        val items = listOf(item("1", "Video", "video/mp4", 1), item("2", "Failed", "video/mp4", 2, TaskState.FAILED), item("3", "Pending", "video/mp4", 3, TaskState.DOWNLOADING))
        assertEquals(listOf("1"), LibraryQuery.select(items, "", LibraryFilter.ALL, LibrarySort.RECENT).map { it.id })
        assertEquals(listOf("2"), LibraryQuery.select(items, "", LibraryFilter.ISSUES, LibrarySort.RECENT).map { it.id })
    }

    @Test fun gifDoesNotAppearAmongPhotosOrVideosAndZipHasOwnFilter() {
        val gif = item("1", "Animation", "image/gif", 1)
        val zip = item("2", "Playlist", "application/zip", 2)
        assertEquals(listOf(gif), LibraryQuery.select(listOf(gif, zip), "", LibraryFilter.GIF, LibrarySort.RECENT))
        assertTrue(LibraryQuery.select(listOf(gif, zip), "", LibraryFilter.PHOTO, LibrarySort.RECENT).isEmpty())
        assertEquals(listOf(zip), LibraryQuery.select(listOf(gif, zip), "", LibraryFilter.ARCHIVE, LibrarySort.RECENT))
    }

    @Test fun searchIgnoresAccentsAndCaseAndCombinesWords() {
        val item = item("1", "Été à Paris", "video/mp4", 1).copy(exportFolder = "X/Voyages")
        assertEquals(1, LibraryQuery.select(listOf(item), "ETE voyages", LibraryFilter.ALL, LibrarySort.RECENT).size)
        assertTrue(LibraryQuery.select(listOf(item), "été absent", LibraryFilter.ALL, LibrarySort.RECENT).isEmpty())
    }

    @Test fun sortingUsesRecordedTimeTitleAndKnownFileBytes() {
        val alpha = item("1", "Alpha", "video/mp4", 1).copy(bytesDownloaded = 300)
        val beta = item("2", "Beta", "video/mp4", 2).copy(bytesDownloaded = 100)
        assertEquals(listOf(beta, alpha), LibraryQuery.select(listOf(alpha, beta), "", LibraryFilter.ALL, LibrarySort.RECENT))
        assertEquals(listOf(alpha, beta), LibraryQuery.select(listOf(beta, alpha), "", LibraryFilter.ALL, LibrarySort.TITLE))
        assertEquals(listOf(alpha, beta), LibraryQuery.select(listOf(beta, alpha), "", LibraryFilter.ALL, LibrarySort.SIZE))
    }
}
