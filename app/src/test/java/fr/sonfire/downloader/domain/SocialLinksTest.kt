package fr.sonfire.downloader.domain

import fr.sonfire.downloader.media.SocialLinks
import org.junit.Assert.*
import org.junit.Test

class SocialLinksTest {
    @Test fun canonicalizesSharedXLinksWithoutTracking() {
        assertEquals("https://x.com/Diegocalle_15/status/2117318572464803866", SocialLinks.normalize("https://x.com/Diegocalle_15/status/2117318572464803866?a=tracking&s=19"))
        assertEquals("https://x.com/user/status/123", SocialLinks.normalize("https://twitter.com/user/status/123/video/2?s=19"))
        assertEquals("https://x.com/user/status/123", SocialLinks.normalize("https://mobile.x.com/user/status/123/video/1"))
    }
    @Test fun doesNotStripMediaSignatures() {
        val direct = "https://media.example/video.mp4?token=fixture"
        assertEquals(direct, SocialLinks.normalize(direct))
    }
    @Test fun recognizesRedditSharedLinkAndRejectsHostConfusion() {
        assertTrue(SocialLinks.isRedditShort("https://www.reddit.com/r/cyberpunk2077mods/s/rg7CvnXUNM"))
        assertTrue(SocialLinks.isRedditShort("https://redd.it/abc"))
        assertFalse(SocialLinks.isRedditShort("https://reddit.com.evil.test/r/test/s/abc"))
        assertTrue(SocialLinks.allowedRedditRedirect("https://www.reddit.com/r/test/comments/abc/title/"))
        assertFalse(SocialLinks.allowedRedditRedirect("https://evil.test/"))
        assertFalse(SocialLinks.allowedRedditRedirect("http://www.reddit.com/"))
        assertFalse(SocialLinks.allowedRedditRedirect("https://user@www.reddit.com/"))
    }
    @Test fun diagnosticContainsNoUntrustedOutput() {
        assertEquals("NO_VIDEO", MediaErrors.code("No video could be found in this tweet https://x.com/?token=secret"))
        assertEquals("HTTP_403", MediaErrors.code("HTTP 403 Cookie: secret"))
    }
}
