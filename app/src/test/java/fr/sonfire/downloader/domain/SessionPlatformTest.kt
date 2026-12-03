package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class SessionPlatformTest {
    @Test fun everyPlatformCanCreateItsRuntimeCookieFile() {
        val directory = java.nio.file.Files.createTempDirectory("sonfire-prefix-test").toFile()
        try {
            SessionPlatform.entries.forEach { platform ->
                val file = java.io.File.createTempFile(platform.temporaryFilePrefix, ".txt", directory)
                assertTrue(file.exists())
                assertTrue(file.name.startsWith(platform.temporaryFilePrefix))
                file.delete()
            }
        } finally { directory.deleteRecursively() }
    }
    @Test fun respectsCookieDomainPathAndExpiry() {
        val fixture = ".reddit.com\tTRUE\t/\tTRUE\t200\treddit_session\tfixture\n" +
            "www.reddit.com\tFALSE\t/private\tTRUE\t200\tprivate\tfixture\n"
        assertEquals("reddit_session=fixture", InstagramCookies.requestHeader(fixture, "https://www.reddit.com/comments/id", 100))
        assertEquals("", InstagramCookies.requestHeader(fixture, "https://reddit.com.evil.test/", 100))
        assertEquals("", InstagramCookies.requestHeader(fixture, "https://www.reddit.com/", 300))
        assertEquals("", InstagramCookies.requestHeader(fixture, "http://www.reddit.com/", 100))
    }
    @Test fun routesOnlyExpectedDomainsOverHttps() {
        assertEquals(SessionPlatform.YOUTUBE, SessionPlatform.forUrl("https://youtu.be/test"))
        assertEquals(SessionPlatform.X, SessionPlatform.forUrl("https://mobile.twitter.com/test/status/1"))
        assertEquals(SessionPlatform.REDDIT, SessionPlatform.forUrl("https://www.reddit.com/r/test"))
        assertEquals(SessionPlatform.TIKTOK, SessionPlatform.forUrl("https://www.tiktok.com/@test/video/1"))
        assertEquals(SessionPlatform.TIKTOK, SessionPlatform.forUrl("https://vm.tiktok.com/test/"))
        assertEquals(SessionPlatform.TIKTOK, SessionPlatform.forUrl("https://vt.tiktok.com/test/"))
        assertNull(SessionPlatform.forUrl("https://tiktok.com.evil.test/@test/video/1"))
        assertNull(SessionPlatform.forUrl("https://youtube.com.evil.example/watch"))
        assertNull(SessionPlatform.forUrl("http://youtube.com/watch"))
        assertNull(SessionPlatform.forUrl("https://google.com"))
    }

    @Test fun separatesSessionFilesByPlatform() {
        assertEquals(5, SessionPlatform.entries.map { it.storageId }.distinct().size)
    }

    @Test fun mixedExportKeepsOnlySelectedCookies() {
        val fixture = "# Netscape HTTP Cookie File\n" +
            ".youtube.com\tTRUE\t/\tTRUE\t200\tSAPISID\tfixture-youtube\n" +
            ".x.com\tTRUE\t/\tTRUE\t200\tauth_token\tfixture-x\n" +
            ".reddit.com\tTRUE\t/\tTRUE\t200\treddit_session\tfixture-reddit\n" +
            ".instagram.com\tTRUE\t/\tTRUE\t200\tsessionid\tfixture-instagram\n" +
            ".tiktok.com\tTRUE\t/\tTRUE\t200\tsid_tt\tfixture-tiktok\n"
        for (platform in SessionPlatform.entries) {
            val result = InstagramCookies.filter(fixture, 100, platform)
            val rows = result.lineSequence().filter { it.isNotBlank() && !it.startsWith('#') }.toList()
            assertEquals(1, rows.size)
            assertTrue(platform.allowsDomain(rows.single().substringBefore('\t').removePrefix(".")))
        }
    }

    @Test(expected = IllegalArgumentException::class) fun refusesSessionForWrongPlatform() {
        InstagramCookies.filter("# Netscape HTTP Cookie File\n.x.com\tTRUE\t/\tTRUE\t200\tauth_token\tfixture\n", 100, SessionPlatform.REDDIT)
    }
}
