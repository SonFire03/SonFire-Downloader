package fr.sonfire.downloader

import android.app.Application
import fr.sonfire.downloader.data.TaskStore

class SonFireApplication : Application() {
    lateinit var taskStore: TaskStore
        private set
    lateinit var downloadPreferences: fr.sonfire.downloader.storage.DownloadPreferences
        private set
    override fun onCreate() {
        super.onCreate()
        java.io.File(cacheDir, "media-previews").deleteRecursively()
        fr.sonfire.downloader.storage.InstagramSessionStore.cleanInterruptedCopies(this)
        taskStore = TaskStore(this)
        downloadPreferences = fr.sonfire.downloader.storage.DownloadPreferences(this)
        taskStore.reconcileInterrupted()
    }
}
