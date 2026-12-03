package fr.sonfire.downloader.download

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.file.Files

class CollisionTest {
    @Test fun `does not overwrite existing file`() {
        val dir = Files.createTempDirectory("sonfire-test").toFile()
        java.io.File(dir, "media.mp4").createNewFile()
        assertEquals("media (1).mp4", DownloadService.collisionFree(dir, "media", "mp4").name)
        dir.deleteRecursively()
    }
}
