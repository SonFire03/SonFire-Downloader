package fr.sonfire.downloader.download

data class TransferMetrics(val bytes: Long? = null, val total: Long? = null, val speed: Long? = null, val eta: Long? = null)

/** Ne conserve jamais la ligne moteur, qui peut contenir des URL sensibles. */
object EngineProgress {
    fun stage(line: String?): fr.sonfire.downloader.domain.TransferStage? = when {
        line?.trimStart()?.startsWith("[Merger]") == true -> fr.sonfire.downloader.domain.TransferStage.MERGING
        line?.trimStart()?.startsWith("SONFIRE_PROGRESS:") == true -> fr.sonfire.downloader.domain.TransferStage.DOWNLOADING
        else -> null
    }
    fun parse(line: String?, eta: Long): TransferMetrics {
        val parts = line?.trim()?.takeIf { it.startsWith("SONFIRE_PROGRESS:") }?.removePrefix("SONFIRE_PROGRESS:")?.split('|').orEmpty()
        fun number(index: Int) = parts.getOrNull(index)?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0 }?.toLong()
        return TransferMetrics(number(0), number(1)?.takeIf { it > 0 }, number(2)?.takeIf { it > 0 },
            number(3) ?: eta.takeIf { it > 0 })
    }
}

class TransferSampler(private val startNanos: Long = System.nanoTime()) {
    fun sample(bytes: Long, total: Long?, nowNanos: Long = System.nanoTime()): TransferMetrics {
        val seconds = (nowNanos - startNanos) / 1_000_000_000.0
        val speed = if (seconds >= 0.5 && bytes > 0) (bytes / seconds).toLong().takeIf { it > 0 } else null
        return TransferMetrics(bytes, total, speed, if (speed != null && total != null && total >= bytes) (total - bytes) / speed else null)
    }
}
