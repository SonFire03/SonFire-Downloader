package fr.sonfire.downloader

import fr.sonfire.downloader.domain.ClipboardLinks
import org.junit.Assert.*
import org.junit.Test

class ClipboardLinksTest {
    @Test fun extractsLinkFromCopiedDescription() {
        assertEquals(listOf("https://example.com/video?id=42"), ClipboardLinks.parse("À regarder : https://example.com/video?id=42 !"))
    }
    @Test fun keepsDistinctLinksInTheirOriginalOrder() {
        assertEquals(listOf("https://example.com/a", "https://example.com/b"), ClipboardLinks.parse("https://example.com/a\nhttps://example.com/b\nhttps://example.com/a"))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsNonWebSchemesAndPlainText() {
        ClipboardLinks.parse("file:///private/movie.mp4 javascript:alert(1) ceci est un texte")
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsOversizedTextBeforeExtraction() {
        ClipboardLinks.parse("https://example.com/" + "a".repeat(ClipboardLinks.MAX_TEXT_LENGTH))
    }
    @Test fun acceptsTwentyLinks() {
        assertEquals(20, ClipboardLinks.parse((1..20).joinToString("\n") { "https://example.com/$it" }).size)
    }
    @Test(expected = IllegalArgumentException::class) fun refusesTwentyOneWithoutSilentlyDroppingLinks() {
        ClipboardLinks.parse((1..21).joinToString("\n") { "https://example.com/$it" })
    }
}
