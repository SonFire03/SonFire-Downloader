package fr.sonfire.downloader.media

import android.graphics.BitmapFactory
import fr.sonfire.downloader.network.TorTransport
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

object PreviewLoader {
    private val direct = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    suspend fun load(url: String, viaTor: Boolean): android.graphics.Bitmap? = kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
        val client = if (viaTor || TorTransport.isOnion(url)) TorTransport.http else direct
        val request = Request.Builder().url(url).header("User-Agent", "SonFire/0.12").build()
        val call = client.newCall(request)
        continuation.invokeOnCancellation { call.cancel() }
        call.enqueue(object : okhttp3.Callback {
            override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                if (continuation.isActive) continuation.resumeWith(Result.success(null))
            }
            override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                val result = runCatching { decode(response) }.getOrNull()
                if (continuation.isActive) continuation.resumeWith(Result.success(result))
            }
        })
    }

    private fun decode(response: okhttp3.Response): android.graphics.Bitmap? = response.use { response ->
            if (!response.isSuccessful) return@use null
            val body = response.body ?: return@use null
            if (body.contentLength() > 3_000_000) return@use null
            val bytes = body.byteStream().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (output.size() + count > 3_000_000) return@use null
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            } ?: return@use null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@use null
            var sample = 1
            while (bounds.outWidth / sample > 1024 || bounds.outHeight / sample > 1024) sample *= 2
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
