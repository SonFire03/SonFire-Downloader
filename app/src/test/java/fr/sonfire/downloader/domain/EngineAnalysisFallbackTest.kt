package fr.sonfire.downloader.domain

import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class EngineAnalysisFallbackTest {
    private val source = "https://x.com/example/status/123"
    private val video = """{"title":"Video","url":"https://video.twimg.com/ext_tw_video/123/video.mp4"}"""
    private val gif = """{"title":"GIF","formats":[{"format_id":"http","url":"https://video.twimg.com/tweet_video/animation.mp4","acodec":"none","vcodec":"h264"}]}"""

    @Test fun emptyPrimaryResponseRetriesAndKeepsGifConversion() {
        val calls = mutableListOf<Boolean>()
        val result = EngineAnalysisFallback.analyze(source, true) { alternative -> calls += alternative; if (alternative) gif else "null" }
        assertEquals(listOf(false, true), calls)
        assertTrue(result.single().syndication)
        assertTrue(result.single().convertToGif)
    }

    @Test fun noUsableMediaAlsoRetriesForVideos() {
        val result = EngineAnalysisFallback.analyze(source, true) { if (it) video else """{"entries":[null]}""" }
        assertTrue(result.single().syndication)
        assertFalse(result.single().convertToGif)
    }

    @Test fun validPrimaryResponseNeverTriggersAlternative() {
        val result = EngineAnalysisFallback.analyze(source, true) { alternative -> assertFalse(alternative); video }
        assertFalse(result.single().syndication)
    }

    @Test fun bothFailuresRetainRedactedDiagnostics() {
        val failure = runCatching { EngineAnalysisFallback.analyze(source, true) { if (it) error("HTTP 403") else error("Cookie: secret") } }.exceptionOrNull()
        assertTrue(failure is EngineAnalysisFailure)
        failure as EngineAnalysisFailure
        assertFalse(failure.primary.contains("secret"))
        assertTrue(failure.alternative.contains("403"))
    }

    @Test fun otherPlatformsDoNotCallXSyndication() {
        var calls = 0
        runCatching { EngineAnalysisFallback.analyze("https://example.com/video", false) { calls++; error("failure") } }
        assertEquals(1, calls)
    }

    @Test(expected = CancellationException::class) fun cancellationNeverRetries() {
        EngineAnalysisFallback.analyze(source, true) { throw CancellationException() }
    }
}
