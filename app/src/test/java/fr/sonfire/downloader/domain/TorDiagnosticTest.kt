package fr.sonfire.downloader.domain

import fr.sonfire.downloader.network.*
import org.junit.Assert.*
import org.junit.Test

class TorDiagnosticTest {
    @Test fun onlyExplicitBooleanCanConfirmTor() {
        assertEquals(TorCheck.CONFIRMED, TorDiagnostic.parse("""{"IsTor":true,"IP":"fixture"}"""))
        assertEquals(TorCheck.NOT_TOR, TorDiagnostic.parse("""{"IsTor":false}"""))
        assertEquals(TorCheck.UNAVAILABLE, TorDiagnostic.parse("""{"IsTor":"true"}"""))
        assertEquals(TorCheck.UNAVAILABLE, TorDiagnostic.parse("{}"))
    }
}
