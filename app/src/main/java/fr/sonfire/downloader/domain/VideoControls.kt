package fr.sonfire.downloader.domain

/** Local playback arithmetic, independent of the Android decoder. */
object VideoControls {
    fun seek(position: Int, delta: Int, duration: Int): Int =
        (position.toLong() + delta).coerceIn(0, duration.coerceAtLeast(0).toLong()).toInt()

    fun viewport(width: Int, height: Int, videoWidth: Int, videoHeight: Int, crop: Boolean): Pair<Int, Int>? {
        if (minOf(width, height, videoWidth, videoHeight) <= 0) return null
        val sx = width.toDouble() / videoWidth
        val sy = height.toDouble() / videoHeight
        val scale = if (crop) maxOf(sx, sy) else minOf(sx, sy)
        return (videoWidth * scale).toInt().coerceAtLeast(1) to (videoHeight * scale).toInt().coerceAtLeast(1)
    }

    fun time(milliseconds: Int): String {
        val seconds = milliseconds.coerceAtLeast(0) / 1000
        return if (seconds >= 3600) "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
        else "%d:%02d".format(seconds / 60, seconds % 60)
    }
}
