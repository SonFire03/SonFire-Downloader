package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class InstagramCookiesTest {
    private val header = "# Netscape HTTP Cookie File\n"
    @Test fun keepsOnlyInstagramAndHttpOnlySession() {
        val result = InstagramCookies.filter(header + "#HttpOnly_.instagram.com\tTRUE\t/\tTRUE\t200\tsessionid\tfixture\n.example.com\tTRUE\t/\tTRUE\t200\tsecret\tother\n", 100)
        assertTrue(result.contains("#HttpOnly_.instagram.com"))
        assertFalse(result.contains("example.com"))
        assertFalse(result.contains("other"))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsExpiredSession() {
        InstagramCookies.filter(header + ".instagram.com\tTRUE\t/\tTRUE\t50\tsessionid\tfixture\n", 100)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsLookalikeDomain() {
        InstagramCookies.filter(header + ".instagram.com.evil.test\tTRUE\t/\tTRUE\t200\tsessionid\tfixture\n", 100)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsWrongFormat() {
        InstagramCookies.filter("sessionid=fixture", 100)
    }
}
