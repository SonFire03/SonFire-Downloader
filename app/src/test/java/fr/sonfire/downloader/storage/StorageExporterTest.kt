package fr.sonfire.downloader.storage

import org.junit.Assert.assertEquals
import org.junit.Test

class StorageExporterTest {
    @Test fun `keeps a name when it is available`() {
        assertEquals("media.mp4", StorageExporter.uniqueName("media.mp4", emptySet()))
    }

    @Test fun `adds the first free suffix before extension`() {
        val existing = setOf("media.mp4", "media (1).mp4", "media (2).mp4")
        assertEquals("media (3).mp4", StorageExporter.uniqueName("media.mp4", existing))
    }

    @Test fun `handles names without extension`() {
        assertEquals("media (1)", StorageExporter.uniqueName("media", setOf("media")))
    }
}
