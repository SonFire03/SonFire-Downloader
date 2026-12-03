package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class EngineOutputTest {
    @Test fun explicitAudioFormatIdStaysAudioEvenInAWebmContainer() {
        val preview = MediaPreview("https://example.com", "music", EngineOutput.VIDEO, null, "fixture",
            formats = listOf(MediaFormat("251", "Audio · webm", null)), selectedFormat = "251")
        val task = MediaSelection.task(preview, "id")
        assertEquals(EngineOutput.AUDIO, task.mimeType)
        assertEquals("251", task.formatSelector)
        assertEquals("audio/webm", EngineOutput.audioMime("webm"))
        assertTrue(EngineOutput.isEngine(task.mimeType))
    }
    @Test fun mergedVideoFormatStaysVideo() {
        val preview = MediaPreview("https://example.com", "video", EngineOutput.VIDEO, null, "fixture",
            formats = listOf(MediaFormat("137+bestaudio/137", "1080p · mp4 · fusion audio", null)), selectedFormat = "137+bestaudio/137")
        assertEquals(EngineOutput.VIDEO, MediaSelection.task(preview, "id").mimeType)
    }
}
