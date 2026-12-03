package fr.sonfire.downloader.download

import fr.sonfire.downloader.domain.*
import org.junit.Assert.*
import org.junit.Test

class TransferMetricsTest {
    @Test fun stagesComeFromEngineEventsNotArbitraryText() {
        assertEquals(TransferStage.MERGING, EngineProgress.stage("[Merger] Merging formats into fixture.mp4"))
        assertEquals(TransferStage.DOWNLOADING, EngineProgress.stage("SONFIRE_PROGRESS:1|2|3|4"))
        assertNull(EngineProgress.stage("A title mentioning merging"))
    }
    @Test fun structuredEngineMetricsHandleUnknownSizeAndDoNotKeepRawLine() {
        val known = EngineProgress.parse("SONFIRE_PROGRESS:1024|4096|512.5|6", -1)
        assertEquals(TransferMetrics(1024, 4096, 512, 6), known)
        val unknown = EngineProgress.parse("SONFIRE_PROGRESS:1024|NA|NA|NA", -1)
        assertNull(unknown.total); assertNull(unknown.speed); assertNull(unknown.eta)
        assertEquals(TransferMetrics(), EngineProgress.parse("Title https://example.com/?token=secret SONFIRE_PROGRESS:1|2|3|4", -1))
    }

    @Test fun directTransferUsesMeasuredBytesAndTime() {
        assertEquals(TransferMetrics(1000, 3000, 500, 4), TransferSampler(0).sample(1000, 3000, 2_000_000_000))
        assertNull(TransferSampler(0).sample(1000, null, 2_000_000_000).eta)
    }

    @Test fun globalPercentageRequiresEverySizeAndNoMultiStreamEngineOrZip() {
        val first = DownloadTask("1", "https://example.com/1", "one", "video/mp4", TaskState.DOWNLOADING, bytesDownloaded = 50, totalBytes = 100)
        val second = first.copy(id = "2", bytesDownloaded = 100, totalBytes = 300)
        assertEquals(.375f, QueueProgress.from(listOf(first, second)).fraction!!, .001f)
        assertNull(QueueProgress.from(listOf(first, second.copy(totalBytes = null))).fraction)
        assertNull(QueueProgress.from(listOf(first.copy(archivePlan = "plan"))).fraction)
        assertNull(QueueProgress.from(listOf(first.copy(mimeType = "application/x-sonfire-ytdlp"))).fraction)
    }
}
