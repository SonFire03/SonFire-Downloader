package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class ExtendedPlatformTest {
    @Test fun namesAndShortLinksAreClassifiedWithoutMatchingLookalikeHosts() {
        val links = mapOf("https://fb.watch/example/" to ExtendedPlatform.FACEBOOK,
            "https://m.facebook.com/reel/123" to ExtendedPlatform.FACEBOOK,
            "https://www.pinterest.fr/pin/123/" to ExtendedPlatform.PINTEREST,
            "https://pin.it/example" to ExtendedPlatform.PINTEREST,
            "https://bsky.app/profile/bsky.app/post/example" to ExtendedPlatform.BLUESKY,
            "https://clips.twitch.tv/example" to ExtendedPlatform.TWITCH,
            "https://on.soundcloud.com/example" to ExtendedPlatform.SOUNDCLOUD)
        links.forEach { (url, platform) -> assertEquals(platform, ExtendedPlatform.forUrl(url)); assertEquals(platform.label, ExportOrganization.platform("", url)) }
        listOf("https://twitch.tv.evil.example/videos/1", "https://notsoundcloud.com/a/b", "https://soundcloud.com@evil.example/a/b", "ftp://bsky.app/a").forEach { assertNull(ExtendedPlatform.forUrl(it)) }
    }
    @Test fun twitchAllowsClipsAndVodButDoesNotStartAnUnboundedLiveTransfer() {
        listOf("https://clips.twitch.tv/TestClip", "https://www.twitch.tv/person/clip/TestClip", "https://m.twitch.tv/videos/123").forEach { assertTrue(ExtendedPlatform.TWITCH.onDemand(it)) }
        listOf("https://twitch.tv/person", "https://twitch.tv/person/videos", "https://clips.twitch.tv/").forEach { assertFalse(ExtendedPlatform.TWITCH.onDemand(it)) }
    }
    @Test fun soundcloudSetsExplicitlyEnableCollectionSelection() {
        assertTrue(ExtendedPlatform.SOUNDCLOUD.collection("https://soundcloud.com/artist/sets/album"))
        assertFalse(ExtendedPlatform.SOUNDCLOUD.collection("https://soundcloud.com/artist/track"))
        assertFalse(ExtendedPlatform.FACEBOOK.collection("https://facebook.com/person/sets/album"))
    }
    @Test fun existingSessionsAreNeverAttachedToNewPlatforms() {
        listOf("https://facebook.com/reel/1", "https://pinterest.com/pin/1", "https://bsky.app/profile/a/post/b", "https://twitch.tv/videos/1", "https://soundcloud.com/a/b").forEach { assertNull(SessionPlatform.forUrl(it)) }
    }
    @Test fun soundcloudTracksBecomeAudioTasksWithRealFormatChoices() {
        val item = EngineMediaList.parse("""{"extractor":"soundcloud","title":"Track","formats":[{"format_id":"http_mp3_128","vcodec":"none","acodec":"mp3","ext":"mp3","url":"https://fixture.example/track.mp3"}]}""", "https://soundcloud.com/artist/track").single()
        assertEquals(EngineOutput.AUDIO, item.mimeType)
        assertEquals("bestaudio", item.selectedFormat)
        val task = MediaSelection.task(item, "test")
        assertEquals(EngineOutput.AUDIO, task.mimeType)
        assertEquals("bestaudio", task.formatSelector)
        assertTrue(item.formats.single().label.startsWith("Audio"))
    }
    @Test fun soundcloudSetKeepsIndependentTrackIndicesIncludingUnavailableEntries() {
        val items = EngineMediaList.parse("""{"extractor":"soundcloud:set","entries":[{"title":"One","url":"https://fixture.example/1.mp3","vcodec":"none","acodec":"mp3"},null,{"title":"Three","url":"https://fixture.example/3.mp3","vcodec":"none","acodec":"mp3"}]}""", "https://soundcloud.com/artist/sets/album")
        assertEquals(listOf(1, 3), items.map { it.playlistIndex })
        assertTrue(items.all { it.mimeType == EngineOutput.AUDIO })
        assertEquals(2, items.map { it.selectionKey }.toSet().size)
        assertEquals(listOf("--yes-playlist" to null, "--playlist-items" to "3"), MediaSelection.engineOptions(items.last().playlistIndex))
    }
    @Test fun videoPlatformsRetainVideoAndNeverAdvertisePhotosAsFormats() {
        listOf("facebook", "Pinterest", "Bluesky", "twitch:clips").forEach { provider ->
            val item = EngineMediaList.parse("""{"extractor":"$provider","title":"Clip","formats":[{"format_id":"720","vcodec":"h264","acodec":"aac","ext":"mp4","height":720}]}""", "https://fixture.example/post").single()
            assertEquals(EngineOutput.VIDEO, item.mimeType)
            assertNull(item.selectedFormat)
            assertTrue(item.formats.single().label.contains("audio inclus"))
        }
    }
}
