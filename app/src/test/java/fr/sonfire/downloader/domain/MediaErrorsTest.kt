package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class MediaErrorsTest {
    @Test fun neverDisplaysSensitiveEngineOutput() {
        val output = MediaErrors.message("Failed https://host/media?token=SECRET Cookie: session=PRIVATE")
        assertFalse(output.contains("SECRET"))
        assertFalse(output.contains("PRIVATE"))
        assertFalse(output.contains("https://"))
    }
    @Test fun audienceFailureRemainsAnUncertainDiagnosis() {
        assertTrue(MediaErrors.message("This can't be seen by certain audiences").contains("possible"))
    }
}
