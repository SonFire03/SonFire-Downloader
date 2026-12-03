package fr.sonfire.downloader.storage

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow

class DownloadPreferences(context: Context) {
    private val data = context.getSharedPreferences("downloads", Context.MODE_PRIVATE)
    val theme = MutableStateFlow(fr.sonfire.downloader.domain.AppTheme.restore(runCatching { data.getString("theme", null) }.getOrNull()))
    fun setTheme(value: fr.sonfire.downloader.domain.AppTheme) { data.edit().putString("theme", value.name).apply(); theme.value = value }
    val concurrency = MutableStateFlow(data.getInt("concurrency", 2).coerceIn(1, 3))
    val gifWidth = MutableStateFlow(data.getInt("gif_width", 640).takeIf { it in WIDTHS } ?: 640)
    val gifFps = MutableStateFlow(data.getInt("gif_fps", 15).takeIf { it in FPS } ?: 15)
    val organization = MutableStateFlow(runCatching { fr.sonfire.downloader.domain.FolderOrganization.valueOf(data.getString("organization", "PLATFORM_PLAYLIST")!!) }.getOrDefault(fr.sonfire.downloader.domain.FolderOrganization.PLATFORM_PLAYLIST))
    val naming = MutableStateFlow(runCatching { fr.sonfire.downloader.domain.FileNaming.valueOf(data.getString("naming", "TITLE")!!) }.getOrDefault(fr.sonfire.downloader.domain.FileNaming.TITLE))
    fun setGifWidth(value: Int) { require(value in WIDTHS); data.edit().putInt("gif_width", value).apply(); gifWidth.value = value }
    fun setGifFps(value: Int) { require(value in FPS); data.edit().putInt("gif_fps", value).apply(); gifFps.value = value }
    fun setOrganization(value: fr.sonfire.downloader.domain.FolderOrganization) { data.edit().putString("organization", value.name).apply(); organization.value = value }
    fun setNaming(value: fr.sonfire.downloader.domain.FileNaming) { data.edit().putString("naming", value.name).apply(); naming.value = value }
    fun setConcurrency(value: Int) {
        val bounded = value.coerceIn(1, 3)
        data.edit().putInt("concurrency", bounded).apply()
        concurrency.value = bounded
    }
    companion object { val WIDTHS = listOf(320, 480, 640, 960); val FPS = listOf(10, 15, 20, 25) }
}
