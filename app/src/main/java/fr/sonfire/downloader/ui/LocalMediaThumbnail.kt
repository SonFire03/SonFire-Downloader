package fr.sonfire.downloader.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import fr.sonfire.downloader.domain.DownloadTask
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/** Seulement les URI exportés ; aucune miniature n’est redemandée à la plateforme. */
object LocalMediaThumbnail {
    private val limit = Semaphore(2)
    suspend fun load(context: Context, task: DownloadTask): Bitmap? = withContext(Dispatchers.IO) {
        limit.withPermit {
            val uri = task.contentUri?.let(Uri::parse) ?: return@withPermit null
            val image = task.mimeType?.startsWith("image/") == true
            val video = task.mimeType?.startsWith("video/") == true
            if (!image && !video) return@withPermit null
            if (Build.VERSION.SDK_INT >= 29) {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(320, 240), null) }.getOrNull()?.let { return@withPermit it }
            }
            runCatching {
                if (image) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    var sample = 1
                    while (bounds.outWidth / sample > 640 || bounds.outHeight / sample > 480) sample *= 2
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) }
                } else {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(context, uri)
                        if (Build.VERSION.SDK_INT >= 27) retriever.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 320, 240)
                        else retriever.frameAtTime?.let { frame ->
                            Bitmap.createScaledBitmap(frame, 320, (frame.height * 320f / frame.width).toInt().coerceAtLeast(1), true).also { if (it != frame) frame.recycle() }
                        }
                    } finally { retriever.release() }
                }
            }.getOrNull()
        }
    }
}
