package fr.sonfire.downloader.domain

import com.google.gson.JsonParser
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class GifOutputTest {
    private fun detect(body: String) = GifOutput.detected(JsonParser.parseString(body).asJsonObject)

    @Test fun detectsXAnimationStreamButNeverInfersFromMissingAudio() {
        assertTrue(detect("""{"formats":[{"url":"https://video.twimg.com/tweet_video/animation.mp4"}]}"""))
        assertFalse(detect("""{"formats":[{"url":"https://video.twimg.com/ext_tw_video/123/video.mp4","acodec":"none"}]}"""))
        assertFalse(detect("""{"url":"https://video.twimg.com.evil.example/tweet_video/fake.mp4"}"""))
        assertTrue(detect("""{"media_type":"animated_gif"}"""))
    }

    @Test fun detectionSurvivesSelectionAndRetryAsGifOutput() {
        val item = EngineMediaList.parse("""{"entries":[{"title":"GIF","formats":[{"format_id":"http","url":"https://video.twimg.com/tweet_video/a.mp4","vcodec":"h264","acodec":"none"}]}]}""", "https://x.com/example/status/1").single()
        val task = MediaSelection.tasks(listOf(item), setOf(item.selectionKey)) { "gif" }.single()
        assertTrue(task.convertToGif)
        assertTrue(task.copy(id = "retry").convertToGif)
    }

    @Test fun checksRealGifHeaderRatherThanExtension() {
        val file = File.createTempFile("sonfire-gif", ".mp4")
        try {
            file.writeBytes("GIF89a".toByteArray()); assertTrue(GifOutput.isGif(file))
            file.writeBytes("notgif".toByteArray()); assertFalse(GifOutput.isGif(file))
        } finally { file.delete() }
    }

    @Test(expected = IllegalArgumentException::class) fun unsupportedSettingsAreRejected() {
        GifOutput.arguments(File("/tmp/in.mp4"), File("/tmp/out.gif"), 99999, 99999)
    }

    @Test fun conversionUsesLocalStructuredArgumentsWithoutTruncationOrShell() {
        val args = GifOutput.arguments(File("/tmp/input with spaces.mp4"), File("/tmp/output.gif"))
        assertEquals("/tmp/input with spaces.mp4", args[args.indexOf("-i") + 1])
        assertEquals("file,pipe", args[args.indexOf("-protocol_whitelist") + 1])
        assertFalse(args.contains("-t"))
        assertEquals("gif", args[args.indexOf("-f") + 1])
    }
}
