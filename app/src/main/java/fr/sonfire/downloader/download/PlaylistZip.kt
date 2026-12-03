package fr.sonfire.downloader.download

import com.google.gson.Gson
import fr.sonfire.downloader.domain.UrlTools
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ArchiveTrack(val title: String, val url: String)
data class ArchivePlan(val title: String, val tracks: List<ArchiveTrack>) {
    fun encode(): String = Gson().toJson(this)
    companion object {
        fun decode(text: String): ArchivePlan {
            val plan = Gson().fromJson(text, ArchivePlan::class.java)
            require(plan.tracks.isNotEmpty())
            plan.tracks.forEach { require(it.url.matches(Regex("https://www\\.youtube\\.com/watch\\?v=[A-Za-z0-9_-]{11}"))) }
            return plan
        }
    }
}

data class ArchiveResult(val file: File, val completed: Int, val failed: Int)

object PlaylistZip {
    suspend fun write(plan: ArchivePlan, destination: File,
        progress: (Int, Int) -> Unit,
        packaging: () -> Unit = {},
        fetch: suspend (ArchiveTrack, Int) -> File): ArchiveResult {
        val partial = File(destination.parentFile, destination.name + ".part")
        val failed = mutableListOf<String>()
        var completed = 0
        try {
            ZipOutputStream(partial.outputStream().buffered()).use { zip ->
                zip.setLevel(0) // Les médias sont déjà compressés.
                plan.tracks.forEachIndexed { index, track ->
                    currentCoroutineContext().ensureActive()
                    progress(index + 1, plan.tracks.size)
                    val source = try { fetch(track, index) } catch (cancel: CancellationException) { throw cancel }
                    catch (_: Exception) { failed += track.title; null }
                    currentCoroutineContext().ensureActive()
                    if (source != null) {
                        try {
                            packaging()
                            val extension = source.extension.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "bin"
                            val name = "${(index + 1).toString().padStart(3, '0')} - ${UrlTools.safeFileName(track.title)}.$extension"
                            zip.putNextEntry(ZipEntry(name))
                            source.inputStream().use { input ->
                                val buffer = ByteArray(65536)
                                while (true) {
                                    currentCoroutineContext().ensureActive()
                                    val count = input.read(buffer)
                                    if (count < 0) break
                                    zip.write(buffer, 0, count)
                                }
                            }
                            zip.closeEntry()
                            completed++
                        } finally { source.delete() }
                    }
                }
                check(completed > 0) { "Aucun morceau n’a pu être téléchargé" }
                if (failed.isNotEmpty()) {
                    zip.putNextEntry(ZipEntry("LISEZ-MOI.txt"))
                    zip.write(("Archive partielle : $completed/${plan.tracks.size} morceaux téléchargés.\n\nTitres non récupérés :\n" + failed.joinToString("\n") { UrlTools.safeFileName(it) }).toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
            currentCoroutineContext().ensureActive()
            check(partial.renameTo(destination)) { "Impossible de finaliser l’archive" }
            return ArchiveResult(destination, completed, failed.size)
        } finally { partial.delete() }
    }
}
