package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class ExportOrganizationTest {
    @Test fun platformsAreRecognizedForExtractedCdnLinks() {
        assertEquals("X", ExportOrganization.platform("", "https://video.twimg.com/tweet_video/a.mp4"))
        assertEquals("Reddit", ExportOrganization.platform("", "https://i.redd.it/a.gif"))
        assertEquals("Instagram", ExportOrganization.platform("", "https://a.cdninstagram.com/a.mp4"))
        assertEquals("YouTube", ExportOrganization.platform("", "https://music.youtube.com/playlist?list=fixture"))
    }

    @Test fun playlistFolderIsSanitizedAndOptional() {
        assertEquals("YouTube/Ma playlist _ 2026", ExportOrganization.folder(FolderOrganization.PLATFORM_PLAYLIST, "YouTube", "Ma playlist / 2026"))
        assertEquals("X", ExportOrganization.folder(FolderOrganization.PLATFORM, "X", "ignored"))
        assertNull(ExportOrganization.folder(FolderOrganization.NONE, "X", "ignored"))
        assertFalse(ExportOrganization.segments("../X").any { it == ".." || it.contains('/') })
    }

    @Test fun namingUsesTitlePlatformOrFixedDate() {
        assertEquals("X - Mon média", ExportOrganization.baseName(FileNaming.PLATFORM_TITLE, "X", "Mon média"))
        assertEquals("2026-11-05 - Mon média", ExportOrganization.baseName(FileNaming.DATE_TITLE, "X", "Mon média", LocalDate.of(2026, 11, 5)))
        assertEquals("Mon média", ExportOrganization.baseName(FileNaming.TITLE, "X", "Mon média"))
    }

    @Test fun queuedConversionAndFolderSurviveRetryCopy() {
        val task = DownloadTask("1", "https://example.com/a", "Title", "video/mp4", TaskState.READY,
            gifWidth = 480, gifFps = 10, exportFolder = "X", exportBaseName = "X - Title")
        val retry = task.copy(id = "retry")
        assertEquals(480, retry.gifWidth); assertEquals(10, retry.gifFps)
        assertEquals("X", retry.exportFolder); assertEquals("X - Title", retry.exportBaseName)
    }
}
