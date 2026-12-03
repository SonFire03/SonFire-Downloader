package fr.sonfire.downloader.domain

import org.junit.Assert.*
import org.junit.Test

class SafeEngineDiagnosticTest {
    @Test fun removesCookieLinesAndUrlParameters() {
        val result = SafeEngineDiagnostic.redact("Cookie: sessionid=SECRET\nAuthorization: Bearer PRIVATE\nERROR: [twitter] 2117318572464803866: Unable to download https://host/path?key=HIDDEN")
        listOf("SECRET", "PRIVATE", "HIDDEN", "2117318572464803866", "https://").forEach { assertFalse(result.contains(it)) }
        assertTrue(result.contains("Unable to download"))
    }
    @Test fun retainsUsefulReason() {
        assertTrue(SafeEngineDiagnostic.redact("ERROR: [twitter] No status found with that ID").contains("No status found"))
    }
    @Test fun reportIsBounded() { assertTrue(SafeEngineDiagnostic.redact("error\n".repeat(10000)).length <= 1000) }
}
