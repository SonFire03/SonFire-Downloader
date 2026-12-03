package fr.sonfire.downloader.media

/** Détection honnête du moteur optionnel, sans simuler son fonctionnement. */
object YtDlpAvailability {
    fun isBundled(): Boolean = runCatching { Class.forName("com.yausername.youtubedl_android.YoutubeDL") }.isSuccess
}
