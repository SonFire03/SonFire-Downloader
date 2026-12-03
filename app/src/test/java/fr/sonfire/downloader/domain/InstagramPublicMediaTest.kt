package fr.sonfire.downloader.domain

import fr.sonfire.downloader.media.InstagramPublicMedia
import org.junit.Assert.*
import org.junit.Test

class InstagramPublicMediaTest {
    @Test fun matchesOnlyOfficialPostUrls() {
        assertEquals("abc_12", InstagramPublicMedia.shortcode("https://www.instagram.com/reel/abc_12/?igsh=123"))
        assertNull(InstagramPublicMedia.shortcode("https://instagram.com.evil.example/p/abc/"))
    }

    @Test fun extractsCarouselWithoutProfileImagesOrRecommendations() {
        val html = """<script type="application/json">{"items":[{"shortcode":"other","display_url":"https://a.cdninstagram.com/other.jpg"},{"shortcode":"abc","edge_sidecar_to_children":{"edges":[{"node":{"is_video":false,"display_url":"https://a.cdninstagram.com/original.jpg"}},{"node":{"is_video":true,"display_url":"https://a.cdninstagram.com/thumbnail.jpg","video_url":"https://a.cdninstagram.com/video.mp4"}}]}}]}</script>"""
        val result = InstagramPublicMedia.parse(html, "abc")
        assertEquals(2, result.size)
        assertEquals("image/jpeg", result.first().mimeType)
        assertEquals("video/mp4", result.last().mimeType)
        assertFalse(result.any { "thumbnail" in it.url || "other" in it.url })
    }

    @Test fun keepsEveryVideoInAMixedCarousel() {
        val html = """<script>{"shortcode":"abc","edge_sidecar_to_children":{"edges":[{"node":{"is_video":true,"video_url":"https://a.cdninstagram.com/one.mp4"}},{"node":{"is_video":false,"display_url":"https://a.cdninstagram.com/photo.jpg"}},{"node":{"is_video":true,"video_url":"https://a.cdninstagram.com/two.mp4"}}]}}</script>"""
        val items = InstagramPublicMedia.parse(html, "abc")
        assertEquals(listOf("video/mp4", "image/jpeg", "video/mp4"), items.map { it.mimeType })
        assertEquals(3, items.map { it.selectionKey }.toSet().size)
    }

    @Test fun loginPageAndUnrelatedDataProduceNoFakeMedia() {
        assertTrue(InstagramPublicMedia.parse("<html>Connexion requise</html>", "abc").isEmpty())
        assertTrue(InstagramPublicMedia.parse("""<script>{"shortcode":"abc","display_url":"https://evil.example/image.jpg"}</script>""", "abc").isEmpty())
    }
}
