package fr.sonfire.downloader.storage

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class CancellableCopyTest {
    @Test fun cancelledCopyDoesNotWriteTheRemainingBlocks() {
        val bytes = ByteArray(3 * 65536) { (it % 251).toByte() }
        val output = ByteArrayOutputStream()
        assertThrows(CancellationException::class.java) {
            CancellableCopy.copy(ByteArrayInputStream(bytes), output) {
                if (output.size() >= 65536) throw CancellationException()
            }
        }
        assertEquals(65536, output.size())
        assertArrayEquals(bytes.copyOfRange(0, 65536), output.toByteArray())
    }
    @Test fun successfulCopyKeepsEveryByte() {
        val bytes = ByteArray(90000) { (it % 127).toByte() }
        val output = ByteArrayOutputStream()
        CancellableCopy.copy(ByteArrayInputStream(bytes), output) { }
        assertArrayEquals(bytes, output.toByteArray())
    }
    @Test fun cancellationBeforeStartWritesNothing() {
        val output = ByteArrayOutputStream()
        assertThrows(CancellationException::class.java) { CancellableCopy.copy(ByteArrayInputStream(byteArrayOf(1)), output) { throw CancellationException() } }
        assertEquals(0, output.size())
    }
}
