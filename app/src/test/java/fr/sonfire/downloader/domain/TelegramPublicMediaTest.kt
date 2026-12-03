package fr.sonfire.downloader.domain

import fr.sonfire.downloader.media.TelegramPublicMedia
import org.junit.Assert.*
import org.junit.Test

class TelegramPublicMediaTest {
    @Test fun acceptsOnlyPublicPostsOnOfficialHosts() {
        assertEquals("https://t.me/example/123", TelegramPublicMedia.publicPost("https://t.me/s/example/123?single"))
        assertEquals("https://t.me/example/123", TelegramPublicMedia.publicPost("https://telegram.me/example/123"))
        assertNull(TelegramPublicMedia.publicPost("https://t.me/c/123/456"))
        assertNull(TelegramPublicMedia.publicPost("https://t.me/+invite"))
        assertNull(TelegramPublicMedia.publicPost("https://t.me.evil.test/example/123"))
        assertNull(TelegramPublicMedia.publicPost("https://user@t.me/example/123"))
    }

    @Test fun mixedAlbumKeepsMediaOrderAndMp4AnimationType() {
        val html = """<a class="tgme_widget_message_photo_wrap media" style="background-image:url('https://cdn4.cdn-telegram.org/file/image.jpg?x=1&amp;y=2')"></a>
            <video loop src="https://cdn4.cdn-telegram.org/document/animation.mp4" poster="https://cdn4.cdn-telegram.org/file/thumb.jpg"></video>"""
        val media = TelegramPublicMedia.parse(html, "https://t.me/example/123")
        assertEquals(2, media.size)
        assertEquals("image/jpeg", media.first().mimeType)
        assertTrue(media.first().url.endsWith("?x=1&y=2"))
        assertEquals("video/mp4", media.last().mimeType)
        assertEquals("@example", media.last().author)
    }

    @Test fun excludesAvatarsLinkPreviewsAndScriptTemplates() {
        val html = """<a class="tgme_widget_message_owner_photo" style="background-image:url('https://cdn4.cdn-telegram.org/file/avatar.jpg')"></a>
            <a class="tgme_widget_message_link_preview" style="background-image:url('https://cdn4.cdn-telegram.org/file/preview.jpg')"></a>
            <script>var template = '<video src="https://cdn4.cdn-telegram.org/document/template.mp4">';</script>"""
        assertTrue(TelegramPublicMedia.parse(html, "https://t.me/example/123").isEmpty())
    }

    @Test fun rejectsUnknownHostsAndLoginPageWithoutInventingMedia() {
        assertTrue(TelegramPublicMedia.parse("<html>Open in Telegram</html>", "https://t.me/example/123").isEmpty())
        assertTrue(TelegramPublicMedia.parse("""<video src="https://evil.test/video.mp4"></video>""", "https://t.me/example/123").isEmpty())
    }
}
