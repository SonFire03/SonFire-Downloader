package fr.sonfire.downloader.storage

import java.io.InputStream
import java.io.OutputStream

object CancellableCopy {
    fun copy(input: InputStream, output: OutputStream, checkActive: () -> Unit) {
        val buffer = ByteArray(65536)
        while (true) {
            checkActive()
            val count = input.read(buffer)
            if (count < 0) break
            checkActive()
            output.write(buffer, 0, count)
        }
        checkActive()
    }
}
