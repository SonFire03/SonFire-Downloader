package fr.sonfire.downloader.storage

import fr.sonfire.downloader.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.nio.file.Files

class StorageMaintenanceTest {
    @Test fun preservesRecoverableExportsAndRecentFiles() {
        val dir = Files.createTempDirectory("sonfire-clean-test").toFile()
        try {
            val old = File(dir, "unused.part").apply { writeText("old"); setLastModified(1000) }
            val saved = File(dir, "recover.mp4").apply { writeText("saved"); setLastModified(1000) }
            val now = System.currentTimeMillis()
            val fresh = File(dir, "fresh.part").apply { writeText("new") }
            val task = DownloadTask("1", "https://example.test", "test", "video/mp4", TaskState.FAILED, localPath = saved.path)
            assertEquals(3L, StorageMaintenance.cleanDirectory(dir, listOf(task), now))
            assertFalse(old.exists()); assertTrue(saved.exists()); assertTrue(fresh.exists())
        } finally { dir.deleteRecursively() }
    }
    @Test(expected = IllegalArgumentException::class) fun refusesCleaningDuringTransfer() {
        val dir = Files.createTempDirectory("sonfire-clean-active-test").toFile()
        try {
            val task = DownloadTask("1", "https://example.test", "test", "video/mp4", TaskState.DOWNLOADING)
            StorageMaintenance.cleanDirectory(dir, listOf(task), System.currentTimeMillis())
        } finally { dir.deleteRecursively() }
    }

    @Test fun preservesAllFilesOfAnInterruptedTaskWithoutExportPath() {
        val dir = Files.createTempDirectory("sonfire-interrupted").toFile()
        try {
            val retained = File(dir, "task-id/segment.part").apply { parentFile!!.mkdirs(); writeText("partial"); setLastModified(1000) }
            val orphan = File(dir, "orphan/segment.part").apply { parentFile!!.mkdirs(); writeText("old"); setLastModified(1000) }
            val task = DownloadTask("task-id", "https://example.test", "test", "video/mp4", TaskState.FAILED)
            assertEquals(3L, StorageMaintenance.cleanDirectory(dir, listOf(task), System.currentTimeMillis()))
            assertTrue(retained.exists()); assertFalse(orphan.exists())
        } finally { dir.deleteRecursively() }
    }
    @Test fun preservesOpenPreviewDirectory() {
        val dir = Files.createTempDirectory("sonfire-open-preview").toFile()
        try {
            val open = File(dir, "open/preview.mp4").apply { parentFile!!.mkdirs(); writeText("keep"); setLastModified(1000) }
            val stale = File(dir, "stale/preview.mp4").apply { parentFile!!.mkdirs(); writeText("old"); setLastModified(1000) }
            assertEquals(3L, StorageMaintenance.cleanDirectory(dir, emptyList(), System.currentTimeMillis(), listOf(open.parentFile!!)))
            assertTrue(open.exists()); assertFalse(stale.exists())
        } finally { dir.deleteRecursively() }
    }
    @Test fun ignoresFutureTimestampsAndRespectsAgeBoundary() {
        val dir = Files.createTempDirectory("sonfire-age").toFile()
        try {
            val now = 200000000L
            val future = File(dir, "future").apply { writeText("future"); setLastModified(now + 1) }
            val recent = File(dir, "recent").apply { writeText("recent"); setLastModified(now - StorageMaintenance.MIN_AGE_MS + 1) }
            val old = File(dir, "old").apply { writeText("old"); setLastModified(now - StorageMaintenance.MIN_AGE_MS) }
            assertEquals(3L, StorageMaintenance.cleanDirectory(dir, emptyList(), now))
            assertTrue(future.exists()); assertTrue(recent.exists()); assertFalse(old.exists())
        } finally { dir.deleteRecursively() }
    }
    @Test fun doesNotTraverseSymlinksOutsideCache() {
        val dir = Files.createTempDirectory("sonfire-cache-root").toFile()
        val external = Files.createTempDirectory("sonfire-external").toFile()
        try {
            val keep = File(external, "important").apply { writeText("keep"); setLastModified(1000) }
            Files.createSymbolicLink(File(dir, "link").toPath(), external.toPath())
            assertEquals(0L, StorageMaintenance.cleanDirectory(dir, emptyList(), System.currentTimeMillis()))
            assertTrue(keep.exists()); assertEquals("keep", keep.readText())
        } finally { File(dir, "link").delete(); dir.deleteRecursively(); external.deleteRecursively() }
    }
    @Test fun uniqueExportedFilesExcludeTransfersAndNonContentPaths() {
        val completed = DownloadTask("1", "https://example.test", "test", "video/mp4", TaskState.COMPLETED, contentUri = "content://media/1")
        val duplicate = completed.copy(id = "2")
        val active = completed.copy(id = "3", state = TaskState.DOWNLOADING, contentUri = "content://media/2")
        val failed = completed.copy(id = "4", state = TaskState.FAILED, contentUri = "content://media/3")
        val privatePath = completed.copy(id = "5", contentUri = "file:///tmp/private")
        assertEquals(listOf(completed), ManagedDownloads.uniqueTasks(listOf(completed, duplicate, active, failed, privatePath)))
    }
    @Test fun deletionRefusesFoldersCollectionsAndUnknownTypes() {
        assertFalse(ManagedDownloads.isFileMime("vnd.android.document/directory"))
        assertFalse(ManagedDownloads.isFileMime("vnd.android.cursor.dir/video"))
        assertFalse(ManagedDownloads.isFileMime(null))
        assertFalse(ManagedDownloads.isFileMime(""))
        assertTrue(ManagedDownloads.isFileMime("video/mp4"))
        assertTrue(ManagedDownloads.isFileMime("application/zip"))
    }
}
