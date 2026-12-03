package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class EngineMediaListTest {
    private val source = "https://x.com/example/status/123"

    @Test fun listsVideosWithIndependentSelectionAndFormats() {
        val items = EngineMediaList.parse("""{"extractor":"twitter","entries":[{"title":"One","formats":[{"format_id":"http-1","vcodec":"h264","acodec":"aac","ext":"mp4","height":720}]},{"title":"Two","formats":[{"format_id":"http-2","vcodec":"h264","acodec":"none","ext":"mp4","height":360}]}]}""", source, true)
        assertEquals(2, items.size)
        assertEquals(listOf(1, 2), items.map { it.playlistIndex })
        assertEquals(2, items.map { it.selectionKey }.toSet().size)
        assertEquals("http-2", items.last().formats.single().selector) // Animation sans piste audio.
        assertTrue(items.all { it.syndication && it.url == source })
        assertEquals("http-1", items.first().formats.single().selector)
    }

    @Test fun missingEntriesNeverShiftDownloadIndices() {
        val items = EngineMediaList.parse("""{"entries":[null,{"title":"Two","url":"https://video.example/2.mp4"},{"title":"Four","playlist_index":4,"url":"https://video.example/4.mp4"}]}""", source)
        assertEquals(listOf(2, 4), items.map { it.playlistIndex })
    }

    @Test fun singleVideoKeepsOriginalSelectionIdentity() {
        val item = EngineMediaList.parse("""{"title":"Video","url":"https://video.example/1.mp4","duration":1.7} """, source).single()
        assertNull(item.playlistIndex)
        assertEquals(source, item.selectionKey)
        assertEquals(1L, item.durationSeconds)
    }

    @Test(expected = IllegalArgumentException::class) fun noAvailableMediaDoesNotCreateFakePreview() {
        EngineMediaList.parse("""{"entries":[null,{"title":"Private"}]}""", source)
    }
}
