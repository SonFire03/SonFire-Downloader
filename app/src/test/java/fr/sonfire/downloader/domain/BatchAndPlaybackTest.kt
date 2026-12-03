package fr.sonfire.downloader.domain

import fr.sonfire.downloader.download.ArchivePlan
import fr.sonfire.downloader.media.LinkListing
import org.junit.Assert.*
import org.junit.Test

class BatchAndPlaybackTest {
    @Test fun extractsDistinctLinksFromSharedDescriptionsAndRejectsOtherSchemes() {
        val links = BatchLinks.parse("Mon média https://example.com/a.mp4\nhttps://example.com/b.gif\nhttps://example.com/a.mp4 ftp://example.com/no")
        assertEquals(listOf("https://example.com/a.mp4", "https://example.com/b.gif"), links.map { it.url })
    }
    @Test(expected = IllegalArgumentException::class) fun refusesOversizedListWithoutSilentlyTruncatingIt() {
        BatchLinks.parse((1..21).joinToString("\n") { "https://example.com/$it.mp4" })
    }
    @Test fun selectedGalleryCreatesDistinctTasksWithSameGroupAndStableOrder() {
        var id = 0
        val items = listOf(MediaPreview("https://example.com/1.jpg", "One", "image/jpeg", null, "fixture"), MediaPreview("https://example.com/2.mp4", "Two", "video/mp4", null, "fixture", convertToGif = true))
        val tasks = BatchLinks.tasks(LinkListing("https://example.com/post", items)) { (++id).toString() }
        assertEquals(2, tasks.size)
        assertNotNull(tasks[0].galleryGroup)
        assertEquals(tasks[0].galleryGroup, tasks[1].galleryGroup)
        assertEquals(listOf(0, 1), tasks.map { it.galleryIndex })
        assertTrue(tasks[1].convertToGif)
    }
    @Test fun playlistInBatchStillCreatesOneAudioZip() {
        val items = listOf(MediaPreview("https://www.youtube.com/watch?v=abcdefghijk", "Track", "application/x-sonfire-ytdlp", null, "youtube", selectedFormat = "bestaudio"))
        val task = BatchLinks.tasks(LinkListing("https://www.youtube.com/playlist?list=fixture", items, "Playlist")) { "id" }.single()
        assertEquals(1, ArchivePlan.decode(task.archivePlan!!).tracks.size)
        assertEquals("application/x-sonfire-playlist-zip", task.mimeType)
    }
    @Test fun readerGroupsOnlyCompletedMembersOfSamePublicationAndHonorsOrder() {
        fun item(id: String, index: Int) = DownloadTask(id, "https://example.com/$id", id, "image/gif", TaskState.COMPLETED, contentUri = "content://fixture/$id", galleryGroup = "album", galleryIndex = index)
        val first = item("first", 0)
        val second = item("second", 1)
        val other = item("other", 2).copy(galleryGroup = "unrelated")
        val failed = item("failed", 3).copy(state = TaskState.FAILED)
        val session = LibraryPlayback.open(second, listOf(second, failed, other, first))!!
        assertEquals(listOf("first", "second"), session.items.map { it.id })
        assertEquals("first", session.move(-1).current.id)
        assertEquals("second", session.move(1).current.id)
    }
    @Test fun archivesUseExternalReaderAndOldPhotosDoNotInventAnAlbum() {
        val photo = DownloadTask("photo", "https://example.com/a", "Photo", "image/jpeg", TaskState.COMPLETED, contentUri = "content://fixture/photo")
        assertEquals(1, LibraryPlayback.open(photo, listOf(photo, photo.copy(id = "other")))!!.items.size)
        assertNull(LibraryPlayback.open(photo.copy(mimeType = "application/zip"), listOf(photo)))
    }
}
