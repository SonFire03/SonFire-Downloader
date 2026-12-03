package fr.sonfire.downloader

import fr.sonfire.downloader.domain.WallpaperPolicy
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class WallpaperPolicyTest {
    @Test fun largeImagesKeepAspectRatioWithinTheMemoryBound() {
        assertEquals(2048 to 1365, WallpaperPolicy.dimensions(6000, 4000))
        assertEquals(1365 to 2048, WallpaperPolicy.dimensions(4000, 6000))
    }
    @Test fun smallPhotosAreNotUpscaled() { assertEquals(300 to 200, WallpaperPolicy.dimensions(300, 200)) }
    @Test fun invalidDimensionsAreRefused() {
        assertThrows(IllegalArgumentException::class.java) { WallpaperPolicy.dimensions(0, 100) }
        assertThrows(IllegalArgumentException::class.java) { WallpaperPolicy.dimensions(100001, 1) }
    }
    @Test fun veilIsAlwaysBoundedForLegibility() {
        assertEquals(80, WallpaperPolicy.veil(-1))
        assertEquals(95, WallpaperPolicy.veil(1000))
        assertEquals(85, WallpaperPolicy.veil(WallpaperPolicy.DEFAULT_VEIL))
    }
    @Test fun copyAcceptsTheExactLimit() {
        val output = ByteArrayOutputStream()
        WallpaperPolicy.copyBounded(ByteArrayInputStream(byteArrayOf(1, 2, 3, 4)), output, 4)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), output.toByteArray())
    }
    @Test fun oversizedInputDoesNotWriteBeyondTheLimit() {
        val output = ByteArrayOutputStream()
        assertThrows(IllegalArgumentException::class.java) {
            WallpaperPolicy.copyBounded(ByteArrayInputStream(ByteArray(200000)), output, 65536)
        }
        assertTrue(output.size() <= 65536)
    }
}
