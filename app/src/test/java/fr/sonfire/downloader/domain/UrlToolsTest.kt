package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class UrlToolsTest {
    @Test fun `extracts url from shared sentence and removes punctuation`() {
        assertEquals("https://example.org/video.mp4", UrlTools.extract("Regarde ceci : https://example.org/video.mp4 !"))
    }
    @Test fun `rejects dangerous and incomplete schemes`() {
        assertNull(UrlTools.extract("file:///etc/passwd")); assertNull(UrlTools.extract("https:///missing-host"))
    }
    @Test fun `sanitizes file name`() { assertEquals("a_b_c_.mp4", UrlTools.safeFileName("a/b:c?.mp4")) }
}
