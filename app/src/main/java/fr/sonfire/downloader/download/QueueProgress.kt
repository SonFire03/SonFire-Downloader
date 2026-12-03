package fr.sonfire.downloader.download

import fr.sonfire.downloader.domain.DownloadTask

data class QueueProgress(val bytes: Long, val total: Long?, val fraction: Float?) {
    companion object {
        fun from(tasks: List<DownloadTask>): QueueProgress {
            val bytes = tasks.sumOf { it.bytesDownloaded.coerceAtLeast(0) }
            // Un ZIP mélange plusieurs transferts ; ses octets ne représentent pas une taille globale connue.
            val known = tasks.isNotEmpty() && tasks.all { it.totalBytes != null && it.totalBytes > 0 && it.archivePlan == null && it.mimeType != "application/x-sonfire-ytdlp" }
            val total = if (known) tasks.sumOf { it.totalBytes!! } else null
            return QueueProgress(bytes, total, total?.let { (bytes.toDouble() / it).coerceIn(0.0, 1.0).toFloat() })
        }
    }
}
