package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.nio.file.Files

class GifConversionIntegrationTest {
    @Test fun ffmpegCreatesRealMultiFrameGifFromControlledVideo() {
        assumeTrue(runCatching { ProcessBuilder("ffmpeg", "-version").redirectOutput(ProcessBuilder.Redirect.to(java.io.File("/dev/null"))).start().waitFor() == 0 }.getOrDefault(false))
        val directory = Files.createTempDirectory("sonfire-real-gif").toFile()
        try {
            val source = java.io.File(directory, "source.mp4")
            val log = java.io.File(directory, "ffmpeg.log")
            val create = ProcessBuilder("ffmpeg", "-nostdin", "-hide_banner", "-loglevel", "error", "-f", "lavfi", "-i", "testsrc2=size=800x448:rate=25:duration=1", "-an", "-c:v", "mpeg4", source.absolutePath).redirectErrorStream(true).redirectOutput(log).start()
            assertEquals(log.readText(), 0, create.waitFor())
            for ((width, fps) in listOf(320 to 10, 640 to 20)) {
                val target = java.io.File(directory, "result-$width.gif")
                val convert = ProcessBuilder(listOf("ffmpeg") + GifOutput.arguments(source, target, width, fps)).redirectErrorStream(true).redirectOutput(log).start()
                val exit = convert.waitFor()
                assertEquals(log.readText(), 0, exit)
                assertTrue(GifOutput.isGif(target))
                val probe = ProcessBuilder("ffprobe", "-v", "error", "-count_frames", "-select_streams", "v:0", "-show_entries", "stream=codec_name,width,nb_read_frames", "-of", "default=noprint_wrappers=1", target.absolutePath).start()
                val details = probe.inputStream.bufferedReader().readText()
                assertEquals(0, probe.waitFor())
                assertTrue(details.contains("codec_name=gif"))
                assertTrue(details.contains("width=$width"))
                assertEquals(fps, details.substringAfter("nb_read_frames=").trim().toInt())
            }
        } finally { directory.deleteRecursively() }
    }
}
