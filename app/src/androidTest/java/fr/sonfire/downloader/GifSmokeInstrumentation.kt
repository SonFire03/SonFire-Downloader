package fr.sonfire.downloader

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.content.ContextWrapper
import android.os.Bundle
import fr.sonfire.downloader.domain.GifOutput
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState
import fr.sonfire.downloader.media.GifConverter
import fr.sonfire.downloader.storage.StorageExporter
import fr.sonfire.downloader.download.DownloadNotifications
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.UUID

/** Fixtures locales uniquement ; aucune modification de l’historique ni des sessions. */
class GifSmokeInstrumentation : Instrumentation() {
    private var librarySelectionOnly = false
    private var extendedPlatformsOnly = false
    override fun onCreate(arguments: Bundle?) {
        librarySelectionOnly = arguments?.getString("librarySelectionOnly") == "true"
        extendedPlatformsOnly = arguments?.getString("extendedPlatformsOnly") == "true"
        super.onCreate(arguments); start()
    }
    @Suppress("DEPRECATION")
    override fun onStart() {
        if (librarySelectionOnly || extendedPlatformsOnly) {
            val result = Bundle().apply {
                putString("class", if (extendedPlatformsOnly) "fr.sonfire.downloader.ExtendedPlatformCheck" else "fr.sonfire.downloader.LibrarySelectionCheck")
                putString("test", if (extendedPlatformsOnly) "engineCatalogAndPublicMetadata" else "selectionAndCancelWithoutDeleting")
                putInt("numtests", 1); putInt("current", 1)
                putString("id", "InstrumentationTestRunner")
            }
            sendStatus(1, Bundle(result))
            var failures = 0
            try {
                if (extendedPlatformsOnly) ExtendedPlatformCheck.run(this) else LibrarySelectionCheck.run(this)
                result.putString("stream", if (extendedPlatformsOnly) "extendedPlatforms: PASS" else "librarySelection: PASS (fixtures UI only, no history/file deletion)")
                sendStatus(0, result)
            } catch (error: Throwable) {
                failures++
                result.putString("stack", "Check failed: " + error.javaClass.simpleName + ": " + fr.sonfire.downloader.domain.SafeEngineDiagnostic.redact(error.message))
                sendStatus(-2, result)
            }
            finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "Tests: 1, failures: $failures") })
            return
        }
        val directory = File(targetContext.cacheDir, "gif-smoke-test").apply { mkdirs() }
        val tests = listOf<Pair<String, () -> Unit>>(
            "nativeGifSettings" to {
                val source = File(directory, "fixture.mp4")
                context.assets.open("animation.mp4").use { input -> source.outputStream().use { input.copyTo(it) } }
                for ((width, fps) in listOf(320 to 10, 640 to 20)) {
                    val gif = runBlocking { GifConverter.convert(targetContext, source, "gif-smoke-test", width, fps) }
                    check(GifOutput.isGif(gif))
                    val movie = android.graphics.Movie.decodeFile(gif.absolutePath)
                    check(movie != null && movie.duration() > 0 && movie.width() == width)
                }
            },
            "queueOrderPersistenceAndCancellation" to {
                val file = File(directory, "queue-fixture.db")
                fun task(id: String, state: TaskState = TaskState.READY) = DownloadTask(id, "https://example.com/$id", id, "video/mp4", state)
                var store = fr.sonfire.downloader.data.TaskStore(targetContext, file.absolutePath)
                try {
                    listOf("a", "b", "c").forEach { store.enqueue(task(it)) }
                    store.movePending("c", -1)
                    check(fr.sonfire.downloader.domain.QueueOrder.pending(store.tasks.value).map { it.id } == listOf("a", "c", "b"))
                    store.close()
                    store = fr.sonfire.downloader.data.TaskStore(targetContext, file.absolutePath)
                    check(fr.sonfire.downloader.domain.QueueOrder.pending(store.tasks.value).map { it.id } == listOf("a", "c", "b"))
                    store.upsert(task("active", TaskState.DOWNLOADING))
                    store.cancelPending()
                    check(fr.sonfire.downloader.domain.QueueOrder.pending(store.tasks.value).isEmpty())
                    check(store.get("active")!!.state == TaskState.DOWNLOADING)
                    check(store.get("a")!!.state == TaskState.CANCELLED)
                    val recoverable = task("recover", TaskState.FAILED).copy(localPath = File(directory, "retained.mp4").path)
                    store.upsert(recoverable)
                    check(store.claimExportRecovery("recover")!!.state == TaskState.PROCESSING)
                    store.interrupt("recover", TaskState.FAILED, "controlled export failure")
                    check(store.get("recover")!!.localPath == recoverable.localPath)
                    store.upsert(task("done", TaskState.COMPLETED).copy(contentUri = "content://fixture/completed"))
                    store.interrupt("done", TaskState.CANCELLED)
                    check(store.get("done")!!.state == TaskState.COMPLETED)
                    store.reconcileInterrupted()
                    check(store.get("active")!!.state == TaskState.FAILED)
                } finally { store.close(); targetContext.deleteDatabase(file.absolutePath) }
            },
            "notificationActions" to {
                val notices = DownloadNotifications(targetContext)
                val task = DownloadTask("fixture-1", "https://example.com/fixture", "Fixture", "image/gif", TaskState.DOWNLOADING)
                val active = notices.active(task, listOf(task))
                check(active.actions.size == 1)
                val second = notices.active(task.copy(id = "fixture-2"), listOf(task))
                check(active.actions[0].actionIntent != second.actions[0].actionIntent)
                val finished = notices.finished(task.copy(state = TaskState.COMPLETED, contentUri = "content://fr.sonfire.downloader.files/fixture.gif"))
                check(finished.actions.size == 2 && finished.contentIntent != null)
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    check(active.actions[0].actionIntent.isService && active.actions[0].actionIntent.isImmutable)
                    check(finished.actions.all { it.actionIntent.isActivity && it.actionIntent.isImmutable })
                }
            },
            "navigationLibraryQueueAndSettings" to {
                fun progress(step: String) { sendStatus(2, Bundle().apply { putString("stream", "UI: $step") }) }
                progress("launch")
                val activity = startActivitySync(android.content.Intent(targetContext, MainActivity::class.java).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
                runOnMainSync { activity.window.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
                val keyguard = targetContext.getSystemService(android.app.KeyguardManager::class.java)
                check(!keyguard.isDeviceLocked) { "PHONE_LOCKED: unlock phone for UI tests" }
                val readerDirectory = File(targetContext.filesDir, "downloads/player-fixture-${UUID.randomUUID()}").apply { mkdirs() }
                try {
                    waitForIdleSync()
                    fun find(node: android.view.accessibility.AccessibilityNodeInfo?, text: String): android.view.accessibility.AccessibilityNodeInfo? {
                        if (node == null) return null
                        if (node.text?.toString() == text || node.contentDescription?.toString() == text) return node
                        for (index in 0 until node.childCount) find(node.getChild(index), text)?.let { return it }
                        return null
                    }
                    fun awaitText(text: String): android.view.accessibility.AccessibilityNodeInfo {
                        repeat(30) {
                            find(uiAutomation.rootInActiveWindow, text)?.let { return it }
                            Thread.sleep(100)
                        }
                        val root = uiAutomation.rootInActiveWindow
                        val flags = listOf("pause" to R.string.player_pause, "play" to R.string.player_play, "error" to R.string.player_unavailable, "audio" to R.string.player_audio, "engine" to R.string.settings_engine).joinToString { (name, id) -> "$name=${find(root, targetContext.getString(id)) != null}" }
                        error("UI element missing: $text; package=${root?.packageName}; locked=${keyguard.isKeyguardLocked}; $flags")
                    }
                    fun click(node: android.view.accessibility.AccessibilityNodeInfo) {
                        var current: android.view.accessibility.AccessibilityNodeInfo? = node
                        while (current != null && !current.isClickable) current = current.parent
                        current?.performAction(android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.id)
                        waitForIdleSync()
                        check(current?.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK) == true)
                        waitForIdleSync()
                    }
                    progress("library")
                    click(awaitText(targetContext.getString(R.string.library)))
                    awaitText(targetContext.getString(R.string.library_search))
                    click(awaitText(targetContext.getString(R.string.library_list)))
                    awaitText(targetContext.getString(R.string.library_grid))
                    click(awaitText(targetContext.getString(R.string.library_grid)))
                    awaitText(targetContext.getString(R.string.library_list))
                    fun editable(node: android.view.accessibility.AccessibilityNodeInfo?): android.view.accessibility.AccessibilityNodeInfo? {
                        if (node == null) return null
                        if (node.isEditable) return node
                        for (index in 0 until node.childCount) editable(node.getChild(index))?.let { return it }
                        return null
                    }
                    val field = requireNotNull(editable(uiAutomation.rootInActiveWindow))
                    check(field.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                        putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "sonfire-fixture-no-match")
                    }))
                    waitForIdleSync()
                    awaitText("sonfire-fixture-no-match")
                    click(awaitText(targetContext.getString(R.string.queue)))
                    awaitText(targetContext.getString(R.string.queue_eyebrow))
                    awaitText(targetContext.getString(R.string.queue_active_section))
                    progress("settings overview")
                    click(awaitText(targetContext.getString(R.string.settings)))
                    awaitText(targetContext.getString(R.string.settings_eyebrow))
                    progress("appearance settings read-only")
                    click(awaitText(targetContext.getString(R.string.theme_title)))
                    awaitText(targetContext.getString(R.string.wallpaper_title))
                    click(awaitText(targetContext.getString(R.string.settings_back)))
                    progress("GIF settings")
                    click(awaitText(targetContext.getString(R.string.gif_quality_title)))
                    awaitText(targetContext.getString(R.string.gif_width_label))
                    awaitText(targetContext.getString(R.string.pixels_value, 640))
                    sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
                    waitForIdleSync()
                    awaitText(targetContext.getString(R.string.settings_eyebrow))
                    click(awaitText(targetContext.getString(R.string.settings_downloads_page)))
                    awaitText(targetContext.getString(R.string.parallel_downloads))
                    click(awaitText(targetContext.getString(R.string.settings_back)))
                    progress("storage management read-only")
                    click(awaitText(targetContext.getString(R.string.settings_storage_page)))
                    awaitText(targetContext.getString(R.string.storage_management))
                    awaitText(targetContext.getString(R.string.storage_scope))
                    click(awaitText(targetContext.getString(R.string.settings_back)))
                    progress("session settings")
                    click(awaitText(targetContext.getString(R.string.session_title)))
                    click(awaitText("YouTube"))
                    awaitText(targetContext.getString(R.string.session_import))
                    click(awaitText(targetContext.getString(R.string.settings_back)))
                    awaitText(targetContext.getString(R.string.session_persistence_note))
                    click(awaitText(targetContext.getString(R.string.settings_back)))
                    progress("network settings")
                    click(awaitText(targetContext.getString(R.string.settings_network_page)))
                    awaitText(targetContext.getString(R.string.settings_vpn_status))
                    click(awaitText(targetContext.getString(R.string.settings_back)))
                    click(awaitText(targetContext.getString(R.string.settings_storage_page)))
                    awaitText(targetContext.getString(R.string.settings_destination))
                    click(awaitText(targetContext.getString(R.string.settings_back)))
                    progress("maintenance settings")
                    click(awaitText(targetContext.getString(R.string.settings_maintenance_page)))
                    awaitText(targetContext.getString(R.string.settings_engine))
                    val model = androidx.lifecycle.ViewModelProvider(activity)[MainViewModel::class.java]
                    fun fixture(name: String): android.net.Uri {
                        val file = File(readerDirectory, name)
                        context.assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
                        return androidx.core.content.FileProvider.getUriForFile(targetContext, "${targetContext.packageName}.files", file)
                    }
                    fun awaitEnabled(text: String): android.view.accessibility.AccessibilityNodeInfo {
                        repeat(50) {
                            var node = find(uiAutomation.rootInActiveWindow, text)
                            while (node != null && !node.isClickable) node = node.parent
                            if (node?.isEnabled == true) return node
                            Thread.sleep(100)
                        }
                        error("Player control not ready: $text")
                    }
                    for ((name, mime) in listOf("playback-tone.mp4" to "video/mp4", "playback.m4a" to "audio/mp4")) {
                        progress("library player $mime")
                        val task = DownloadTask(name, "https://example.com/fixture", "Reader fixture $mime", mime, TaskState.COMPLETED, contentUri = fixture(name).toString())
                        runOnMainSync { model.openLibraryFile(activity, task) }
                        awaitText(task.title)
                        click(awaitEnabled(targetContext.getString(R.string.player_pause)))
                        awaitText(targetContext.getString(R.string.player_play))
                        if (mime == "video/mp4") {
                            val windowBounds = android.graphics.Rect()
                            uiAutomation.rootInActiveWindow.getBoundsInScreen(windowBounds)
                            for (label in listOf(R.string.player_play, R.string.video_rewind, R.string.video_forward, R.string.video_options)) {
                                val control = awaitEnabled(targetContext.getString(label))
                                val bounds = android.graphics.Rect()
                                control.getBoundsInScreen(bounds)
                                check(control.isVisibleToUser && !bounds.isEmpty && windowBounds.contains(bounds)) { "Video control outside window: $label" }
                            }
                            click(awaitText(targetContext.getString(R.string.video_mute)))
                            awaitText(targetContext.getString(R.string.video_unmute))
                            click(awaitText(targetContext.getString(R.string.video_unmute)))
                            click(awaitText(targetContext.getString(R.string.video_options)))
                            awaitText(targetContext.getString(R.string.video_media_volume))
                            click(awaitText(targetContext.getString(R.string.video_fill)))
                            awaitText(targetContext.getString(R.string.video_fit))
                            click(awaitText(targetContext.getString(R.string.video_fit)))
                            click(awaitText(targetContext.getString(R.string.video_loop_off)))
                            awaitText(targetContext.getString(R.string.video_loop_on))
                            click(awaitText(targetContext.getString(R.string.video_loop_on)))
                            click(awaitText(targetContext.getString(R.string.video_speed, 1f)))
                            click(awaitText(targetContext.getString(R.string.video_speed, 1.5f)))
                            click(awaitText(targetContext.getString(R.string.close_preview)))
                            awaitText(targetContext.getString(R.string.player_play))
                            click(awaitText(targetContext.getString(R.string.video_rewind)))
                        }
                        click(awaitEnabled(targetContext.getString(R.string.player_play)))
                        click(awaitText(targetContext.getString(R.string.close_preview)))
                        awaitText(targetContext.getString(R.string.settings_engine))
                    }
                    progress("gallery navigation")
                    val first = DownloadTask("image-first", "https://example.com/1", "Photo fixture", "image/png", TaskState.COMPLETED, contentUri = fixture("playback.png").toString(), galleryGroup = "fixture")
                    val second = first.copy(id = "image-second", title = "GIF fixture", mimeType = "image/gif", contentUri = fixture("playback.gif").toString(), galleryIndex = 1)
                    runOnMainSync { model.libraryPlayback.value = fr.sonfire.downloader.domain.LibraryPlayback(listOf(first, second), 0) }
                    awaitText(targetContext.getString(R.string.player_item_count, 1, 2))
                    awaitText(targetContext.getString(R.string.player_image_loaded))
                    click(awaitText(targetContext.getString(R.string.player_next)))
                    awaitText(targetContext.getString(R.string.player_item_count, 2, 2))
                    awaitText(targetContext.getString(R.string.player_image_loaded))
                    click(awaitText(targetContext.getString(R.string.player_previous)))
                    awaitText(targetContext.getString(R.string.player_item_count, 1, 2))
                    click(awaitText(targetContext.getString(R.string.close_preview)))
                    progress("multiple links preparation")
                    click(awaitText(targetContext.getString(R.string.home)))
                    progress("home clear and library shortcut")
                    runOnMainSync { model.setInput("https://example.com/home.mp4") }
                    click(awaitText(targetContext.getString(R.string.home_clear_link)))
                    waitForIdleSync()
                    check(model.home.value.input.isEmpty())
                    click(awaitText(targetContext.getString(R.string.home_view_library)))
                    awaitText(targetContext.getString(R.string.library_search))
                    click(awaitText(targetContext.getString(R.string.home)))
                    click(awaitText(targetContext.getString(R.string.batch_title)))
                    awaitText(targetContext.getString(R.string.batch_input))
                    fun awaitEditable(): android.view.accessibility.AccessibilityNodeInfo {
                        repeat(50) {
                            editable(uiAutomation.rootInActiveWindow)?.let { return it }
                            Thread.sleep(100)
                        }
                        error("Batch input not available")
                    }
                    val batchField = awaitEditable()
                    check(batchField.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply {
                        putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "https://example.com/a.mp4\nhttps://example.com/b.gif\nhttps://example.com/a.mp4")
                    }))
                    click(awaitText(targetContext.getString(R.string.batch_prepare)))
                    awaitText("example.com/a.mp4")
                    check(model.batch.value!!.links.size == 2)
                    check(model.batch.value!!.links.all { it.listing == null })
                    val firstLink = model.batch.value!!.links.first().url
                    runOnMainSync { model.toggleBatch(firstLink) }
                    check(model.batch.value!!.links.count { it.selected } == 1)
                    click(awaitText(targetContext.getString(R.string.close_preview)))
                } finally { runOnMainSync { activity.finish() }; readerDirectory.deleteRecursively() }
            },
            "wallpaperPrivateCopyAndFailureRecovery" to {
                val id = UUID.randomUUID().toString()
                val sourceFolder = File(targetContext.filesDir, "downloads/wallpaper-fixture-$id").apply { mkdirs() }
                val privateRoot = File(directory, "wallpaper-private-$id").apply { mkdirs() }
                val cacheRoot = File(directory, "wallpaper-cache-$id").apply { mkdirs() }
                val prefs = "wallpaper-fixture-$id"
                val isolated = object : ContextWrapper(targetContext) {
                    override fun getFilesDir() = privateRoot
                    override fun getCacheDir() = cacheRoot
                    override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences(if (name == "appearance") prefs else name, mode)
                }
                try {
                    val source = File(sourceFolder, "fixture.jpg")
                    val bitmap = android.graphics.Bitmap.createBitmap(120, 80, android.graphics.Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(android.graphics.Color.RED)
                    source.outputStream().use { check(bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 90, it)) }
                    bitmap.recycle()
                    android.media.ExifInterface(source.path).apply {
                        setAttribute(android.media.ExifInterface.TAG_ORIENTATION, "6")
                        setAttribute(android.media.ExifInterface.TAG_MAKE, "SonFire fixture")
                        saveAttributes()
                    }
                    val uri = androidx.core.content.FileProvider.getUriForFile(targetContext, "${targetContext.packageName}.files", source)
                    val store = fr.sonfire.downloader.storage.WallpaperStore(isolated)
                    val imported = store.importImage(uri)
                    check(imported.width == 80 && imported.height == 120)
                    imported.recycle()
                    check(source.exists())
                    check(android.media.ExifInterface(File(privateRoot, "appearance/wallpaper.jpg").path).getAttribute(android.media.ExifInterface.TAG_MAKE) == null)
                    store.setVeil(90)
                    check(fr.sonfire.downloader.storage.WallpaperStore(isolated).veil() == 90)
                    store.remove()
                    check(store.load() == null && source.exists())
                    store.importImage(uri).recycle()
                    source.delete()
                    val invalid = File(sourceFolder, "invalid.bin").apply { writeText("not an image") }
                    val invalidUri = androidx.core.content.FileProvider.getUriForFile(targetContext, "${targetContext.packageName}.files", invalid)
                    check(runCatching { store.importImage(invalidUri) }.isFailure)
                    val retained = checkNotNull(store.load())
                    check(retained.width == 80 && retained.height == 120)
                    retained.recycle()
                    check(cacheRoot.listFiles().orEmpty().isEmpty())
                    store.remove()
                } finally {
                    sourceFolder.deleteRecursively(); privateRoot.deleteRecursively(); cacheRoot.deleteRecursively()
                    targetContext.deleteSharedPreferences(prefs)
                }
            },
            "themePreferencePersistence" to {
                val preferenceName = "theme-fixture-${UUID.randomUUID()}"
                val isolated = object : ContextWrapper(targetContext) {
                    override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences(if (name == "downloads") preferenceName else name, mode)
                }
                try {
                    val preferences = fr.sonfire.downloader.storage.DownloadPreferences(isolated)
                    for (theme in fr.sonfire.downloader.domain.AppTheme.entries) {
                        preferences.setTheme(theme)
                        check(preferences.theme.value == theme)
                        check(fr.sonfire.downloader.storage.DownloadPreferences(isolated).theme.value == theme)
                    }
                    isolated.getSharedPreferences("downloads", 0).edit().putString("theme", "obsolete-theme").commit()
                    check(fr.sonfire.downloader.storage.DownloadPreferences(isolated).theme.value == fr.sonfire.downloader.domain.AppTheme.SONFIRE)
                } finally { targetContext.deleteSharedPreferences(preferenceName) }
            },
            "mediaStoreFoldersAndCollisions" to {
                check(android.os.Build.VERSION.SDK_INT >= 29)
                val fixtureId = UUID.randomUUID().toString()
                val isolated = object : ContextWrapper(targetContext) {
                    override fun getSharedPreferences(name: String, mode: Int) = super.getSharedPreferences(if (name == "storage") "smoke-storage-$fixtureId" else name, mode)
                }
                val source = File(directory, "storage-fixture.bin").apply { writeText("SonFire controlled fixture") }
                val exported = mutableListOf<android.net.Uri>()
                try {
                    repeat(2) { exported += StorageExporter(isolated).export(source, "application/octet-stream", "fixture.bin", "Tests-$fixtureId/X") }
                    check(exported[0] != exported[1])
                    val names = mutableSetOf<String>()
                    for (uri in exported) {
                        val bytes = targetContext.contentResolver.openInputStream(uri)!!.use { it.readBytes() }
                        check(bytes.contentEquals(source.readBytes()))
                        targetContext.contentResolver.query(uri, arrayOf(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, android.provider.MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)!!.use { cursor ->
                            check(cursor.moveToFirst())
                            names += cursor.getString(0)
                            check(cursor.getString(1).endsWith("/Tests-$fixtureId/X/"))
                        }
                    }
                    check(names.size == 2)
                    val managed = exported.mapIndexed { index, uri -> DownloadTask("fixture-$index", "https://example.com/fixture", "fixture.bin", "application/octet-stream", TaskState.COMPLETED, contentUri = uri.toString()) }
                    val inventory = fr.sonfire.downloader.storage.ManagedDownloads.inventory(isolated, managed + managed.first().copy(id = "duplicate"))
                    check(inventory.size == 2 && inventory.all { it.accessible && it.bytes == source.length() })
                    check(fr.sonfire.downloader.storage.ManagedDownloads.delete(isolated, managed.first()))
                    val afterDeletion = fr.sonfire.downloader.storage.ManagedDownloads.inventory(isolated, managed)
                    check(afterDeletion.first { it.task.id == managed.first().id }.accessible == false)
                    check(afterDeletion.first { it.task.id == managed.last().id }.accessible)
                } finally {
                    exported.forEach { targetContext.contentResolver.delete(it, null, null) }
                    targetContext.deleteSharedPreferences("smoke-storage-$fixtureId")
                }
            }
        )
        var failures = 0
        try {
            tests.forEachIndexed { index, (name, test) ->
                val result = Bundle().apply {
                    putString("class", this@GifSmokeInstrumentation.javaClass.name)
                    putString("test", name); putInt("numtests", tests.size); putInt("current", index + 1)
                    putString("id", "InstrumentationTestRunner")
                }
                sendStatus(1, Bundle(result))
                try { test(); result.putString("stream", "$name: PASS"); sendStatus(0, result) }
                catch (error: Throwable) {
                    failures++
                    result.putString("stack", "$name: " + error.javaClass.simpleName + " · " + fr.sonfire.downloader.domain.SafeEngineDiagnostic.redact(if (error is fr.sonfire.downloader.media.GifConversionFailure) error.diagnostic else error.message))
                    sendStatus(-2, result)
                }
            }
        } finally { directory.deleteRecursively() }
        finish(Activity.RESULT_OK, Bundle().apply { putString("stream", "Tests: ${tests.size}, failures: $failures") })
    }
}
