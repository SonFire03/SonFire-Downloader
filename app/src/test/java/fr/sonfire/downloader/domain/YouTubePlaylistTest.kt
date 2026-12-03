package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class YouTubePlaylistTest {
    @Test fun recognizesMusicAndVideoLinksWithPlaylist() {
        assertEquals("https://www.youtube.com/playlist?list=PL_fixture", YouTubePlaylist.canonical("https://music.youtube.com/watch?v=abcdefghijk&list=PL_fixture&index=4"))
        assertNull(YouTubePlaylist.canonical("https://music.youtube.com/watch?v=abcdefghijk"))
        assertNull(YouTubePlaylist.canonical("https://youtube.com.evil.test/playlist?list=PL_fixture"))
    }
    @Test fun entriesBecomeSeparateAudioDownloads() {
        val result = YouTubePlaylist.parse("""{"title":"Ma playlist","entries":[{"id":"abcdefghijk","title":"Titre A","duration":123},{"id":"lmnopqrstuv","title":"Titre B"},null,{"id":"01234567890","title":"[Private video]","availability":"private"}]}""")
        assertEquals("Ma playlist", result.title)
        assertEquals(2, result.items.size)
        assertEquals(2, result.skipped)
        assertTrue(result.items.all { it.selectedFormat == "bestaudio" && "list=" !in it.url })
        assertEquals(123L, result.items.first().durationSeconds)
    }
    @Test(expected = IllegalArgumentException::class) fun refusesEmptyOrUnavailablePlaylist() {
        YouTubePlaylist.parse("""{"entries":[null]}""")
    }
}
