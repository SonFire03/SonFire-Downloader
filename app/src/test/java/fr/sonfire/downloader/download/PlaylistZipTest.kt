package fr.sonfire.downloader.download

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.zip.ZipFile

class PlaylistZipTest {
    private val tracks = listOf(ArchiveTrack("../Même titre", "https://www.youtube.com/watch?v=abcdefghijk"),
        ArchiveTrack("Même titre", "https://www.youtube.com/watch?v=lmnopqrstuv"))

    @Test fun packagesSeparateAudioFilesInSafeNumberedEntries() = runBlocking {
        val dir = Files.createTempDirectory("sonfire-zip-test").toFile()
        try {
            val result = PlaylistZip.write(ArchivePlan("Test", tracks), File(dir, "playlist.zip"), { _, _ -> }) { _, index ->
                File(dir, "track$index.m4a").apply { writeText("audio-$index") }
            }
            assertEquals(2, result.completed); assertEquals(0, result.failed)
            ZipFile(result.file).use { zip ->
                val entries = zip.entries().toList()
                assertEquals(2, entries.size)
                assertTrue(entries.none { "/" in it.name || "\\" in it.name })
                assertTrue(entries[0].name.startsWith("001 - "))
                assertEquals("audio-1", zip.getInputStream(entries[1]).bufferedReader().readText())
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun partialArchiveIncludesFailureNoticeWithoutSourceUrls() = runBlocking {
        val dir = Files.createTempDirectory("sonfire-zip-partial-test").toFile()
        try {
            val result = PlaylistZip.write(ArchivePlan("Test", tracks), File(dir, "playlist.zip"), { _, _ -> }) { _, index ->
                if (index == 1) error("network secret diagnostic")
                File(dir, "one.webm").apply { writeText("audio") }
            }
            assertEquals(1, result.completed); assertEquals(1, result.failed)
            ZipFile(result.file).use { zip ->
                val notice = zip.getInputStream(zip.getEntry("LISEZ-MOI.txt")).bufferedReader().readText()
                assertTrue(notice.contains("partielle"))
                assertFalse(notice.contains("https://")); assertFalse(notice.contains("secret"))
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun cancellationNeverLeavesAnApparentlyFinishedZip() = runBlocking {
        val dir = Files.createTempDirectory("sonfire-zip-cancel-test").toFile()
        try {
            val destination = File(dir, "playlist.zip")
            val job = launch(start = CoroutineStart.UNDISPATCHED) {
                PlaylistZip.write(ArchivePlan("Test", tracks), destination, { _, _ -> }) { _, _ -> awaitCancellation() }
            }
            job.cancelAndJoin()
            assertFalse(destination.exists()); assertFalse(File(dir, "playlist.zip.part").exists())
        } finally { dir.deleteRecursively() }
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsExternalUrlsInSavedArchivePlan() {
        ArchivePlan.decode(ArchivePlan("Test", listOf(ArchiveTrack("test", "https://evil.test/"))).encode())
    }

    @Test fun allFailedTracksNeverProduceAFinishedArchive() = runBlocking {
        val dir = Files.createTempDirectory("sonfire-zip-all-failed-test").toFile()
        try {
            val target = File(dir, "playlist.zip")
            val result = runCatching {
                PlaylistZip.write(ArchivePlan("Test", tracks), target, { _, _ -> }) { _, _ -> error("unavailable") }
            }
            assertTrue(result.isFailure)
            assertFalse(target.exists())
            assertFalse(File(dir, "playlist.zip.part").exists())
        } finally { dir.deleteRecursively() }
    }
}
