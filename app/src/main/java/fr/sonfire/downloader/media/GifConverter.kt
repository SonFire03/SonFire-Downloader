package fr.sonfire.downloader.media

import android.content.Context
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import fr.sonfire.downloader.domain.GifOutput
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class GifConversionFailure(val diagnostic: String) : IllegalStateException("GIF_CONVERSION_FAILED")

object GifConverter {
    private val processes = ConcurrentHashMap<String, Process>()
    suspend fun convert(context: Context, source: File, id: String, width: Int = 640, fps: Int = 15): File = withContext(Dispatchers.IO) {
        if (GifOutput.isGif(source)) return@withContext source
        // Le paquet Python du wrapper fournit aussi libc++_shared.so, requis par FFmpeg.
        YoutubeDL.getInstance().init(context)
        FFmpeg.getInstance().init(context)
        val target = File(source.parentFile, "animation.gif")
        val log = File(source.parentFile, "gif-conversion.log")
        var process: Process? = null
        var success = false
        try {
            currentCoroutineContext().ensureActive()
            if (target != source) target.delete() // Seulement la sortie générée dans le dossier privé de cette tâche.
            val binary = File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
            if (!binary.isFile) throw GifConversionFailure("Binaire FFmpeg absent")
            val builder = ProcessBuilder(listOf(binary.absolutePath) + GifOutput.arguments(source, target, width, fps))
                .redirectErrorStream(true).redirectOutput(log)
            val packages = File(context.noBackupFilesDir, "youtubedl-android/packages")
            builder.environment()["LD_LIBRARY_PATH"] = context.applicationInfo.nativeLibraryDir + ":" + listOf("ffmpeg", "python", "aria2c").joinToString(":") { File(packages, "$it/usr/lib").absolutePath }
            process = builder.start()
            processes[id] = process
            while (!process.waitFor(200, TimeUnit.MILLISECONDS)) {
                currentCoroutineContext().ensureActive()
                check(source.parentFile!!.usableSpace > 8L * 1024 * 1024) { "ENOSPC" }
            }
            currentCoroutineContext().ensureActive()
            if (process.exitValue() != 0 || !target.isFile || !GifOutput.isGif(target)) {
                val detail = runCatching { java.io.RandomAccessFile(log, "r").use { input ->
                    val length = minOf(input.length(), 2000L).toInt()
                    input.seek(input.length() - length)
                    val bytes = ByteArray(length)
                    input.readFully(bytes)
                    String(bytes, Charsets.UTF_8)
                } }.getOrDefault("")
                throw GifConversionFailure(fr.sonfire.downloader.domain.SafeEngineDiagnostic.redact("FFmpeg exit=${process.exitValue()}\n$detail"))
            }
            success = true
            target
        } finally {
            processes.remove(id)
            if (process?.isAlive == true) process.destroyForcibly()
            if (!success) target.delete()
            log.delete()
        }
    }
    fun cancel(id: String) { processes[id]?.destroyForcibly() }
}
