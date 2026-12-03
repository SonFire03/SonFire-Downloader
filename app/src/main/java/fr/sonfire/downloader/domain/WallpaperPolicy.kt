package fr.sonfire.downloader.domain

import java.io.InputStream
import java.io.OutputStream

object WallpaperPolicy {
    const val MAX_BYTES = 24L * 1024 * 1024
    const val MAX_EDGE = 2048
    const val DEFAULT_VEIL = 85
    fun veil(value: Int) = value.coerceIn(80, 95)
    fun dimensions(width: Int, height: Int): Pair<Int, Int> {
        require(width in 1..100000 && height in 1..100000) { "WALLPAPER_INVALID" }
        val ratio = minOf(1.0, MAX_EDGE.toDouble() / maxOf(width, height))
        return (width * ratio).toInt().coerceAtLeast(1) to (height * ratio).toInt().coerceAtLeast(1)
    }
    fun copyBounded(input: InputStream, output: OutputStream, limit: Long = MAX_BYTES) {
        val buffer = ByteArray(65536)
        var bytes = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            bytes += count
            require(bytes <= limit) { "WALLPAPER_TOO_LARGE" }
            output.write(buffer, 0, count)
        }
    }
}
