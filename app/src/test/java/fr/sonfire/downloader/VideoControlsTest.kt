package fr.sonfire.downloader

import fr.sonfire.downloader.domain.VideoControls
import org.junit.Assert.*
import org.junit.Test

class VideoControlsTest {
    @Test fun seekingClampsToBothEnds() {
        assertEquals(0, VideoControls.seek(3000, -10000, 60000))
        assertEquals(60000, VideoControls.seek(58000, 10000, 60000))
        assertEquals(15000, VideoControls.seek(5000, 10000, 60000))
    }
    @Test fun seekingDoesNotOverflowOrAcceptNegativeDuration() {
        assertEquals(Int.MAX_VALUE, VideoControls.seek(Int.MAX_VALUE - 1, 10000, Int.MAX_VALUE))
        assertEquals(0, VideoControls.seek(5000, 10000, -1))
    }
    @Test fun fitPreservesLandscapeVideoInsidePortraitScreen() {
        assertEquals(1080 to 607, VideoControls.viewport(1080, 1920, 1920, 1080, false))
    }
    @Test fun fillCoversScreenWithoutChangingAspectRatio() {
        assertEquals(3413 to 1920, VideoControls.viewport(1080, 1920, 1920, 1080, true))
        assertEquals(1920 to 3413, VideoControls.viewport(1920, 1080, 1080, 1920, true))
    }
    @Test fun unknownDimensionsDoNotProduceInvalidLayout() {
        assertNull(VideoControls.viewport(1080, 1920, 0, 0, false))
        assertNull(VideoControls.viewport(0, 1920, 1920, 1080, true))
    }
    @Test fun timestampsHandleLongVideosAndNegativePositions() {
        assertEquals("0:00", VideoControls.time(-1))
        assertEquals("1:05", VideoControls.time(65000))
        assertEquals("1:01:05", VideoControls.time(3665000))
    }
}
