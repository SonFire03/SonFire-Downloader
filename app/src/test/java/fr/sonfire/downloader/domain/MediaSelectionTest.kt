package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class MediaSelectionTest {
    @Test fun onlySecondVideoReachesQueueAndEngineWithItsQuality() {
        val items = EngineMediaList.parse("""{"entries":[{"title":"One","url":"https://video.example/1.mp4"},{"title":"Two","url":"https://video.example/2.mp4"},{"title":"Three","url":"https://video.example/3.mp4"}]}""", "https://x.com/example/status/123", true)
        val configured = items.map { if (it.playlistIndex == 2) it.copy(selectedFormat = "http-720") else it }
        val queued = MediaSelection.tasks(configured, setOf(configured[1].selectionKey)) { "task-second" }.single()
        assertEquals(2, queued.playlistIndex)
        assertEquals("http-720", queued.formatSelector)
        assertTrue(queued.syndication)
        assertEquals(listOf("--yes-playlist" to null, "--playlist-items" to "2"), MediaSelection.engineOptions(queued.playlistIndex))
        val retried = queued.copy(id = "retry", state = TaskState.READY)
        assertEquals(queued.playlistIndex, retried.playlistIndex)
    }

    @Test fun mixedGalleryOnlyQueuesCheckedOriginalsAndEmptySelectionQueuesNothing() {
        val items = listOf(MediaPreview("https://cdn.example/1.gif", "GIF", "image/gif", null, "Reddit"), MediaPreview("https://cdn.example/2.mp4", "Video", "video/mp4", null, "Instagram"))
        assertEquals("image/gif", MediaSelection.tasks(items, setOf(items[0].selectionKey)) { "gif" }.single().mimeType)
        assertTrue(MediaSelection.tasks(items, emptySet()) { error("Must not allocate") }.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsInvalidEngineIndex() {
        MediaSelection.engineOptions(0)
    }
}
