package fr.sonfire.downloader

import android.app.Application
import android.content.Context
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.MediaPreview
import fr.sonfire.downloader.domain.NetworkProfile
import fr.sonfire.downloader.domain.TaskState
import fr.sonfire.downloader.domain.UrlTools
import fr.sonfire.downloader.download.DownloadService
import fr.sonfire.downloader.media.DirectMediaProvider
import fr.sonfire.downloader.storage.DestinationPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.launch
import kotlinx.coroutines.ensureActive
import java.util.UUID

data class HomeState(
    val input: String = "",
    val analyzing: Boolean = false,
    val preview: MediaPreview? = null,
    val items: List<MediaPreview> = emptyList(),
    val error: String? = null,
    val diagnostic: String? = null,
    val selectedUrls: Set<String> = emptySet(),
    val collectionTitle: String? = null,
    val collectionSkipped: Int = 0,
)

data class PlaybackPreview(val id: String, val item: MediaPreview, val file: java.io.File? = null, val error: String? = null)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val store = (application as SonFireApplication).taskStore
    private val provider = DirectMediaProvider()
    private val mutableHome = MutableStateFlow(HomeState())
    val home: StateFlow<HomeState> = mutableHome
    val vpnStatus = fr.sonfire.downloader.network.VpnMonitor(application).status.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), fr.sonfire.downloader.network.VpnStatus.UNAVAILABLE)
    val tasks: StateFlow<List<DownloadTask>> = store.tasks
    private val destinationPreferences = DestinationPreferences(application)
    private val mutableDestination = MutableStateFlow(destinationPreferences.selectedTree()?.toString())
    val destination: StateFlow<String?> = mutableDestination
    val engineStatus = MutableStateFlow("")
    val engineUpdating = MutableStateFlow(false)
    val sessionPresent = MutableStateFlow(fr.sonfire.downloader.storage.InstagramSessionStore(application).exists())
    val sessionStatus = MutableStateFlow("")
    val sessionPlatform = MutableStateFlow(fr.sonfire.downloader.domain.SessionPlatform.INSTAGRAM)
    val savedSessions = MutableStateFlow(readSavedSessions())
    val downloadSettings = (application as SonFireApplication).downloadPreferences
    val concurrency = downloadSettings.concurrency
    val sharedRequests = MutableStateFlow(0)
    val clipboardRequested = MutableStateFlow(false)
    fun requestClipboardPaste() {
        closeLibraryPlayer()
        closePreview()
        clipboardRequested.value = true
        sharedRequests.value++
    }
    fun consumeClipboardRequest() { clipboardRequested.value = false }
    val storageSummary = MutableStateFlow<fr.sonfire.downloader.storage.StorageSummary?>(null)
    val storageStatus = MutableStateFlow("")
    val storageFiles = MutableStateFlow<List<fr.sonfire.downloader.storage.ManagedDownload>>(emptyList())
    val storageLoading = MutableStateFlow(false)
    val storageOperating = MutableStateFlow(false)
    private var storageRefreshJob: kotlinx.coroutines.Job? = null
    @Volatile private var storageRefreshToken: String? = null
    val torChecking = MutableStateFlow(false)
    val torResult = MutableStateFlow<fr.sonfire.downloader.network.TorCheck?>(null)
    val sessionInfo = MutableStateFlow<fr.sonfire.downloader.storage.SessionInfo?>(null)
    val libraryPlayback = MutableStateFlow<fr.sonfire.downloader.domain.LibraryPlayback?>(null)
    val batch = MutableStateFlow<fr.sonfire.downloader.domain.BatchState?>(null)
    private val linkAnalyzer = fr.sonfire.downloader.media.LinkAnalyzer(application)
    private var batchJob: kotlinx.coroutines.Job? = null
    private var activeAnalysisId: String? = null
    private var batchAnalysisId: String? = null
    val playback = MutableStateFlow<PlaybackPreview?>(null)
    private val previewCache = fr.sonfire.downloader.media.MediaPreviewCache(application)
    private val recoveryJobs = java.util.concurrent.ConcurrentHashMap<String, kotlinx.coroutines.Job>()
    private var previewJob: kotlinx.coroutines.Job? = null
    private var analysisJob: kotlinx.coroutines.Job? = null

    private val wallpaperStore = fr.sonfire.downloader.storage.WallpaperStore(application)
    val wallpaper = MutableStateFlow<android.graphics.Bitmap?>(null)
    val wallpaperVeil = MutableStateFlow(wallpaperStore.veil())
    val wallpaperBusy = MutableStateFlow(false)
    val wallpaperStatus = MutableStateFlow("")
    private val wallpaperMutex = kotlinx.coroutines.sync.Mutex()
    init { viewModelScope.launch { wallpaperMutex.lock(); try { wallpaper.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { wallpaperStore.load() } } finally { wallpaperMutex.unlock() } } }

    fun importWallpaper(uri: Uri) {
        if (wallpaperBusy.value) return
        wallpaperBusy.value = true
        wallpaperStatus.value = ""
        viewModelScope.launch {
            wallpaperMutex.lock()
            try {
                wallpaper.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { wallpaperStore.importImage(uri) }
                wallpaperStatus.value = getApplication<Application>().getString(R.string.wallpaper_saved)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (failure: Exception) { wallpaperStatus.value = getApplication<Application>().getString(if (failure.message == "WALLPAPER_TOO_LARGE") R.string.wallpaper_too_large else R.string.wallpaper_failed) }
            finally { wallpaperMutex.unlock(); wallpaperBusy.value = false }
        }
    }
    fun removeWallpaper() {
        if (wallpaperBusy.value) return
        wallpaperBusy.value = true
        viewModelScope.launch {
            wallpaperMutex.lock()
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { wallpaperStore.remove() }
                wallpaper.value = null
                wallpaperStatus.value = getApplication<Application>().getString(R.string.wallpaper_removed)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { wallpaperStatus.value = getApplication<Application>().getString(R.string.wallpaper_remove_failed) }
            finally { wallpaperMutex.unlock(); wallpaperBusy.value = false }
        }
    }
    fun setWallpaperVeil(value: Int) {
        val bounded = fr.sonfire.downloader.domain.WallpaperPolicy.veil(value)
        wallpaperStore.setVeil(bounded)
        wallpaperVeil.value = bounded
    }

    init { refreshStorage(); refreshSessionInfo() }

    fun setConcurrency(value: Int) { (getApplication<Application>() as SonFireApplication).downloadPreferences.setConcurrency(value) }

    @Synchronized fun refreshStorage() {
        val token = UUID.randomUUID().toString()
        storageRefreshToken = token
        storageRefreshJob?.cancel()
        storageRefreshJob = viewModelScope.launch {
            storageLoading.value = true
            try {
                val snapshot = tasks.value.toList()
                val previewIds = setOfNotNull(playback.value?.id)
                val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    fr.sonfire.downloader.storage.StorageMaintenance.summary(getApplication(), snapshot, previewIds) to
                        fr.sonfire.downloader.storage.ManagedDownloads.inventory(getApplication(), snapshot)
                }
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (storageRefreshToken == token) {
                    storageSummary.value = result.first
                    storageFiles.value = result.second
                    if (storageStatus.value == getApplication<Application>().getString(R.string.storage_scan_failed)) storageStatus.value = ""
                }
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { storageStatus.value = getApplication<Application>().getString(R.string.storage_scan_failed) }
            finally { if (storageRefreshToken == token) storageLoading.value = false }
        }
    }

    fun cleanTemporary() {
        if (storageOperating.value) return
        storageOperating.value = true
        storageStatus.value = ""
        viewModelScope.launch {
            try {
                val snapshot = tasks.value.toList()
                val previewIds = setOfNotNull(playback.value?.id)
                storageStatus.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching { fr.sonfire.downloader.storage.StorageMaintenance.clean(getApplication(), snapshot, previewIds) }
                        .fold({ getApplication<Application>().getString(R.string.storage_cleaned_size, android.text.format.Formatter.formatShortFileSize(getApplication(), it)) }, { getApplication<Application>().getString(if (it is IllegalArgumentException) R.string.storage_busy else R.string.storage_cleanup_failed) })
                }
            } finally { storageOperating.value = false; refreshStorage() }
        }
    }

    fun forgetManagedDownload(id: String) {
        if (storageOperating.value) return
        storageOperating.value = true
        storageStatus.value = ""
        viewModelScope.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val uri = store.get(id)?.takeIf { it.state == TaskState.COMPLETED }?.contentUri
                    if (uri != null) tasks.value.filter { it.state == TaskState.COMPLETED && it.contentUri == uri }.forEach { store.removeHistoryEntry(it.id) }
                }
                storageStatus.value = getApplication<Application>().getString(R.string.storage_forgotten)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) { storageStatus.value = getApplication<Application>().getString(R.string.storage_history_failed) }
            finally { storageOperating.value = false; refreshStorage() }
        }
    }

    fun deleteManagedDownload(id: String) {
        if (storageOperating.value) return
        storageOperating.value = true
        storageStatus.value = ""
        viewModelScope.launch {
            try {
                storageStatus.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val task = store.get(id)
                    when {
                        task == null || task.state != TaskState.COMPLETED || task.contentUri == null -> getApplication<Application>().getString(R.string.storage_delete_failed)
                        tasks.value.any { it.contentUri == task.contentUri && it.state in fr.sonfire.downloader.storage.StorageMaintenance.activeStates } -> getApplication<Application>().getString(R.string.storage_busy)
                        libraryPlayback.value?.items?.any { it.contentUri == task.contentUri } == true -> getApplication<Application>().getString(R.string.storage_file_playing)
                        else -> try {
                            if (fr.sonfire.downloader.storage.ManagedDownloads.delete(getApplication(), task)) {
                                try {
                                    tasks.value.filter { it.state == TaskState.COMPLETED && it.contentUri == task.contentUri }.forEach { store.removeHistoryEntry(it.id) }
                                    getApplication<Application>().getString(R.string.storage_file_deleted)
                                } catch (_: Exception) { getApplication<Application>().getString(R.string.storage_deleted_history_failed) }
                            } else getApplication<Application>().getString(R.string.storage_delete_failed)
                        } catch (_: SecurityException) { getApplication<Application>().getString(R.string.storage_delete_permission) }
                        catch (_: Exception) { getApplication<Application>().getString(R.string.storage_delete_failed) }
                    }
                }
            } finally { storageOperating.value = false; refreshStorage() }
        }
    }

    fun testTor() {
        if (torChecking.value) return
        torChecking.value = true
        viewModelScope.launch {
            torResult.value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { fr.sonfire.downloader.network.TorDiagnostic.check() }
            torChecking.value = false
        }
    }

    private fun refreshSessionInfo() {
        val platform = sessionPlatform.value
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val info = runCatching { fr.sonfire.downloader.storage.InstagramSessionStore(getApplication(), platform).info() }.getOrNull()
            if (sessionPlatform.value == platform) sessionInfo.value = info
        }
    }

    private fun readSavedSessions() = fr.sonfire.downloader.domain.SessionPlatform.entries.associateWith {
        fr.sonfire.downloader.storage.InstagramSessionStore(getApplication(), it).exists()
    }

    fun selectSessionPlatform(platform: fr.sonfire.downloader.domain.SessionPlatform) {
        sessionPlatform.value = platform
        sessionPresent.value = fr.sonfire.downloader.storage.InstagramSessionStore(getApplication(), platform).exists()
        sessionStatus.value = ""
        sessionInfo.value = null
        refreshSessionInfo()
    }

    fun importSession(uri: Uri) {
        val selected = sessionPlatform.value
        viewModelScope.launch {
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    fr.sonfire.downloader.storage.InstagramSessionStore(getApplication(), selected).import(uri)
                }
                savedSessions.value = readSavedSessions()
                refreshSessionInfo()
                if (sessionPlatform.value == selected) {
                    sessionPresent.value = true
                    sessionStatus.value = getApplication<Application>().getString(R.string.session_imported)
                }
            } catch (_: Exception) {
                sessionStatus.value = getApplication<Application>().getString(R.string.session_failed)
            }
        }
    }

    fun clearSession() {
        fr.sonfire.downloader.storage.InstagramSessionStore(getApplication(), sessionPlatform.value).clear()
        sessionPresent.value = false
        sessionInfo.value = null
        savedSessions.value = readSavedSessions()
        sessionStatus.value = getApplication<Application>().getString(R.string.session_deleted)
    }

    fun updateEngine() {
        if (engineUpdating.value) return
        engineUpdating.value = true
        viewModelScope.launch {
            engineStatus.value = getApplication<Application>().getString(R.string.engine_updating)
            try {
                val version = fr.sonfire.downloader.media.YtDlpProvider(getApplication()).update()
                engineStatus.value = getApplication<Application>().getString(R.string.engine_updated, version)
            } catch (_: Exception) {
                engineStatus.value = getApplication<Application>().getString(R.string.engine_update_failed)
            } finally { engineUpdating.value = false }
        }
    }

    private fun stopSingleAnalysis() {
        analysisJob?.cancel()
        activeAnalysisId?.let { id -> viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { fr.sonfire.downloader.media.YtDlpProvider(getApplication()).cancel(id) } }
        activeAnalysisId = null
        if (mutableHome.value.analyzing) mutableHome.value = mutableHome.value.copy(analyzing = false)
    }
    fun setInput(value: String) { stopSingleAnalysis(); mutableHome.value = HomeState(input = value) }
    fun acceptSharedText(value: String?) {
        val urls = value?.let(UrlTools::extractAll).orEmpty()
        if (urls.size > 1) { setInput(value.orEmpty()); sharedRequests.value++; openBatch(value.orEmpty()); prepareBatch() }
        else if (urls.isNotEmpty()) { setInput(urls.first()); sharedRequests.value++; analyze() }
        else mutableHome.value = HomeState(error = getApplication<Application>().getString(R.string.invalid_url))
    }
    fun analyze() {
        stopSingleAnalysis()
        val text = home.value.input
        val urls = UrlTools.extractAll(text)
        if (urls.size > 1) { openBatch(text); prepareBatch(); return }
        val url = urls.firstOrNull()
        if (url == null) { mutableHome.value = home.value.copy(error = getApplication<Application>().getString(R.string.invalid_url)); return }
        mutableHome.value = HomeState(input = text, analyzing = true)
        val id = UUID.randomUUID().toString()
        activeAnalysisId = id
        analysisJob = viewModelScope.launch {
            try {
                val listing = linkAnalyzer.analyze(url, id)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                mutableHome.value = HomeState(input = listing.source, preview = listing.items.first(), items = listing.items,
                    selectedUrls = listing.items.map { it.selectionKey }.toSet(), collectionTitle = listing.playlistTitle, collectionSkipped = listing.skipped)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (failure: Exception) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val (message, diagnostic) = analysisFailure(failure, url)
                mutableHome.value = home.value.copy(analyzing = false, error = message, diagnostic = diagnostic)
            } finally { if (activeAnalysisId == id) activeAnalysisId = null }
        }
    }
    private fun analysisFailure(failure: Exception, url: String): Pair<String, String> {
        val app = getApplication<Application>()
        val problem = failure as? fr.sonfire.downloader.media.LinkAnalysisFailure
        val message = when (problem?.problem) {
            fr.sonfire.downloader.media.AnalysisProblem.REDDIT_LINK -> app.getString(R.string.reddit_link_error)
            fr.sonfire.downloader.media.AnalysisProblem.PLAYLIST -> app.getString(R.string.playlist_failed)
            fr.sonfire.downloader.media.AnalysisProblem.TWITCH_LINK -> app.getString(R.string.twitch_on_demand_only)
            fr.sonfire.downloader.media.AnalysisProblem.TELEGRAM_PRIVATE -> app.getString(R.string.telegram_public_only)
            else -> if (fr.sonfire.downloader.network.TorTransport.isOnion(url)) app.getString(R.string.tor_failed) else fr.sonfire.downloader.domain.MediaErrors.message(failure.message)
        }
        val cause = problem?.cause ?: failure
        val details = if (cause is fr.sonfire.downloader.domain.EngineAnalysisFailure) "X · méthode principale\n${cause.primary}\n\nX · syndication\n${cause.alternative}"
            else fr.sonfire.downloader.domain.SafeEngineDiagnostic.redact(cause.message)
        return message to details
    }

    fun openLibraryFile(context: Context, task: DownloadTask) {
        val session = fr.sonfire.downloader.domain.LibraryPlayback.open(task, tasks.value)
        if (session == null) open(context, task) else libraryPlayback.value = session
    }
    fun moveLibraryFile(delta: Int) { libraryPlayback.value = libraryPlayback.value?.move(delta) }
    fun closeLibraryPlayer() { libraryPlayback.value = null }

    fun openBatch(text: String = home.value.input) {
        if (batch.value?.queueing == true) return
        stopBatchAnalysis(); stopSingleAnalysis()
        batch.value = fr.sonfire.downloader.domain.BatchState(input = text)
    }
    fun setBatchInput(text: String) { if (batch.value?.analyzing != true && batch.value?.queueing != true) batch.value = fr.sonfire.downloader.domain.BatchState(input = text) }
    fun prepareBatch() {
        val state = batch.value ?: return
        if (state.analyzing || state.queueing) return
        try { batch.value = state.copy(links = fr.sonfire.downloader.domain.BatchLinks.parse(state.input), error = null, notice = null, submitted = false) }
        catch (failure: Exception) { batch.value = state.copy(error = getApplication<Application>().getString(if (failure.message == "TOO_MANY_LINKS") R.string.batch_limit else R.string.invalid_url), links = emptyList()) }
    }
    fun toggleBatch(url: String) {
        val state = batch.value ?: return
        if (state.analyzing || state.queueing || state.submitted) return
        batch.value = state.copy(links = state.links.map { if (it.url == url) it.copy(selected = !it.selected) else it })
    }
    fun analyzeBatch() {
        val state = batch.value ?: return
        if (state.analyzing || state.queueing || state.submitted) return
        val selected = state.links.filter { it.selected }
        if (selected.isEmpty()) return
        batch.value = state.copy(analyzing = true, current = 0, total = selected.size, notice = null)
        val token = state.id
        batchJob = viewModelScope.launch {
            try {
                selected.forEachIndexed { index, link ->
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    batch.value = batch.value?.takeIf { it.id == token }?.copy(current = index + 1) ?: batch.value
                    val id = UUID.randomUUID().toString()
                    batchAnalysisId = id
                    val updated = try { link.copy(listing = linkAnalyzer.analyze(link.url, id), error = null) }
                    catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                    catch (failure: Exception) { link.copy(listing = null, error = analysisFailure(failure, link.url).first) }
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    batch.value = batch.value?.let { now -> if (now.id == token) now.copy(links = now.links.map { if (it.url == link.url) updated else it }) else now }
                }
            } finally {
                if (batch.value?.id == token) { batchAnalysisId = null; batch.value = batch.value?.copy(analyzing = false) }
            }
        }
    }
    fun stopBatchAnalysis() {
        batchJob?.cancel()
        batchAnalysisId?.let { id -> viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { fr.sonfire.downloader.media.YtDlpProvider(getApplication()).cancel(id) } }
    }
    fun closeBatch() { if (batch.value?.queueing == true) return; stopBatchAnalysis(); batch.value = null }
    fun enqueueBatch() {
        val state = batch.value ?: return
        val selected = state.links.filter { it.selected }
        if (state.analyzing || state.queueing || state.submitted || selected.isEmpty() || selected.any { it.listing == null || it.error != null }) return
        batch.value = state.copy(queueing = true)
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            var added = 0
            var failed = false
            try {
                selected.forEach { link ->
                    fr.sonfire.downloader.domain.BatchLinks.tasks(link.listing!!) { UUID.randomUUID().toString() }.forEach { task ->
                        try { enqueueTask(task); added++ }
                        catch (_: Exception) { if (runCatching { store.get(task.id) }.getOrNull() != null) added++; failed = true }
                    }
                }
            } catch (_: Exception) { failed = true }
            batch.value = batch.value?.copy(queueing = false, submitted = true,
                notice = getApplication<Application>().getString(R.string.batch_added, added),
                error = if (failed) getApplication<Application>().getString(R.string.batch_start_note) else null)
        }
    }

    fun playPreview(item: MediaPreview) {
        closePreview()
        val id = UUID.randomUUID().toString()
        playback.value = PlaybackPreview(id, item)
        previewJob = viewModelScope.launch {
            try {
                val file = previewCache.load(item, id)
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                if (playback.value?.id == id) playback.value = PlaybackPreview(id, item, file)
            } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
            catch (_: Exception) {
                if (playback.value?.id == id) playback.value = PlaybackPreview(id, item, error = getApplication<Application>().getString(R.string.preview_failed))
            } finally { if (kotlinx.coroutines.currentCoroutineContext()[kotlinx.coroutines.Job]?.isActive == false) previewCache.clean(id) }
        }
    }
    fun closePreview() {
        previewJob?.cancel()
        val id = playback.value?.id
        playback.value = null
        if (id != null) viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { runCatching { previewCache.cancel(id) }; previewCache.clean(id) }
    }

    override fun onCleared() {
        playback.value?.id?.let { runCatching { previewCache.cancel(it) }; previewCache.clean(it) }
        super.onCleared()
    }

    fun selectItem(item: MediaPreview) { mutableHome.value = mutableHome.value.copy(preview = item) }
    fun toggleGalleryItem(url: String) {
        val state = mutableHome.value
        mutableHome.value = state.copy(selectedUrls = if (url in state.selectedUrls) state.selectedUrls - url else state.selectedUrls + url)
    }
    fun selectAllGallery(select: Boolean) { mutableHome.value = mutableHome.value.copy(selectedUrls = if (select) home.value.items.map { it.selectionKey }.toSet() else emptySet()) }
    fun downloadSelected() {
        val state = home.value
        val gallery = if (state.items.size > 1 && state.collectionTitle == null) UUID.randomUUID().toString() else null
        val selected = fr.sonfire.downloader.domain.MediaSelection.tasks(state.items, state.selectedUrls) { UUID.randomUUID().toString() }.map { task ->
            task.copy(galleryGroup = gallery, galleryIndex = state.items.indexOfFirst { it.selectionKey == (task.playlistIndex?.let { index -> "${task.url}#sonfire-item=$index" } ?: task.url) })
        }
        if (selected.isNotEmpty()) {
            mutableHome.value = HomeState()
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { selected.forEach(::enqueueTask) }
        }
    }

    fun downloadPlaylistZip() {
        val state = home.value
        val title = state.collectionTitle ?: return
        val selected = state.items.filter { it.selectionKey in state.selectedUrls }
        if (selected.isEmpty()) return
        val plan = fr.sonfire.downloader.download.ArchivePlan(title, selected.map { fr.sonfire.downloader.download.ArchiveTrack(it.title, it.url) })
        val source = UrlTools.extract(state.input)?.let(fr.sonfire.downloader.domain.YouTubePlaylist::canonical) ?: return
        val task = DownloadTask(UUID.randomUUID().toString(), source, title, "application/x-sonfire-playlist-zip", TaskState.READY, archivePlan = plan.encode())
        enqueueTask(task)
        mutableHome.value = HomeState()
    }
    fun removeLibraryEntries(ids: Set<String>, deleteFiles: Boolean, finished: (String) -> Unit) {
        if (storageOperating.value) { finished(getApplication<Application>().getString(R.string.storage_busy)); return }
        storageOperating.value = true
        viewModelScope.launch {
            var removed = 0
            var failed = 0
            try {
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    val handled = mutableSetOf<String>()
                    for (id in ids) {
                        val task = store.get(id) ?: continue
                        if (task.state !in setOf(TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED)) { failed++; continue }
                        try {
                            if (deleteFiles) {
                                val uri = task.contentUri
                                if (task.state != TaskState.COMPLETED || uri == null) { failed++; continue }
                                if (uri in handled) continue
                                val deleted = fr.sonfire.downloader.domain.LibraryFileRemoval.delete(task, tasks.value,
                                    libraryPlayback.value?.items?.mapNotNull { it.contentUri }?.toSet().orEmpty(),
                                    { fr.sonfire.downloader.storage.ManagedDownloads.delete(getApplication(), it) },
                                    { store.removeHistoryEntry(it) })
                                if (!deleted) { failed++; continue }
                                handled += uri
                            } else store.removeHistoryEntry(id)
                            removed++
                        } catch (cancel: kotlinx.coroutines.CancellationException) { throw cancel }
                        catch (_: Exception) { failed++ }
                    }
                }
                finished(getApplication<Application>().getString(if (deleteFiles) R.string.library_delete_result else R.string.library_remove_result, removed, failed))
            } finally { storageOperating.value = false; refreshStorage() }
        }
    }

    fun removeEntry(task: DownloadTask) { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { store.removeHistoryEntry(task.id); refreshStorage() } }

    fun recoverExport(task: DownloadTask) {
        if (recoveryJobs.containsKey(task.id)) return
        val job = viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            val current = store.claimExportRecovery(task.id) ?: return@launch
            val source = current.localPath?.let { java.io.File(it) } ?: return@launch
            try {
                check(source.isFile)
                val archive = current.archivePlan?.let(fr.sonfire.downloader.download.ArchivePlan::decode)
                val archiveWarning = if (archive != null && current.archiveFailures > 0) {
                    val total = archive.tracks.size
                    getApplication<Application>().getString(R.string.zip_partial, total - current.archiveFailures, total, current.archiveFailures)
                } else null
                val detail = archive?.let { getApplication<Application>().getString(R.string.zip_completed_count, it.tracks.size - current.archiveFailures, it.tracks.size) }
                val exporter = fr.sonfire.downloader.storage.TaskExporter(getApplication(), store)
                val completed = exporter.complete(current.copy(error = archiveWarning, statusDetail = detail ?: current.statusDetail), source, current.mimeType, source.name)
                store.upsert(completed)
                fr.sonfire.downloader.download.DownloadNotifications(getApplication()).completed(completed)
                source.delete()
            } catch (cancel: kotlinx.coroutines.CancellationException) {
                store.interrupt(current.id, TaskState.CANCELLED)
                throw cancel
            } catch (failure: Exception) {
                store.interrupt(current.id, TaskState.FAILED, getApplication<Application>().getString(if (failure.message == "GIF_CONVERSION_FAILED") R.string.gif_conversion_failed else R.string.export_failed))
            }
            refreshStorage()
        }
        recoveryJobs[task.id] = job
        job.invokeOnCompletion { recoveryJobs.remove(task.id, job) }
        job.start()
    }
    fun clearHistory() {
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { store.clearHistory(); refreshStorage() }
    }
    fun selectFormat(selector: String?) {
        val state = mutableHome.value
        val selected = state.preview?.copy(selectedFormat = selector) ?: return
        mutableHome.value = state.copy(preview = selected, items = state.items.map { if (it.selectionKey == selected.selectionKey) selected else it })
    }

    fun setGifOutput(enabled: Boolean) {
        val state = mutableHome.value
        val item = state.preview?.copy(convertToGif = enabled, selectedFormat = null) ?: return
        mutableHome.value = state.copy(preview = item, items = state.items.map { if (it.selectionKey == item.selectionKey) item else it })
    }

    fun download(preview: MediaPreview) {
        enqueue(preview)
        mutableHome.value = HomeState()
    }

    private fun enqueue(preview: MediaPreview) {
        enqueueTask(fr.sonfire.downloader.domain.MediaSelection.task(preview, UUID.randomUUID().toString()))
    }

    private fun enqueueTask(input: DownloadTask) {
        val platform = fr.sonfire.downloader.domain.ExportOrganization.platform("", input.url)
        val task = input.copy(gifWidth = downloadSettings.gifWidth.value, gifFps = downloadSettings.gifFps.value,
            exportFolder = fr.sonfire.downloader.domain.ExportOrganization.folder(downloadSettings.organization.value, platform, input.title.takeIf { input.archivePlan != null }),
            exportBaseName = fr.sonfire.downloader.domain.ExportOrganization.baseName(downloadSettings.naming.value, platform, input.title))
        store.enqueue(task)
        val intent = Intent(getApplication(), DownloadService::class.java).setAction(DownloadService.ACTION_START).putExtra(DownloadService.EXTRA_ID, task.id)
        ContextCompat.startForegroundService(getApplication(), intent)
    }

    fun movePending(id: String, direction: Int) { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { store.movePending(id, direction) } }
    fun startWaiting() {
        val first = fr.sonfire.downloader.domain.QueueOrder.pending(tasks.value).firstOrNull() ?: return
        ContextCompat.startForegroundService(getApplication(), Intent(getApplication(), DownloadService::class.java)
            .setAction(DownloadService.ACTION_START).putExtra(DownloadService.EXTRA_ID, first.id))
    }
    fun cancelWaiting() { viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { store.cancelPending() } }
    fun retryFailed() {
        fr.sonfire.downloader.domain.QueueOrder.failures(tasks.value).filter { it.localPath == null }.sortedBy { it.createdAt }.forEach(::retry)
    }

    fun cancel(id: String) {
        recoveryJobs[id]?.let { job ->
            job.cancel()
            viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) { fr.sonfire.downloader.media.GifConverter.cancel(id) }
            return
        }
        getApplication<Application>().startService(Intent(getApplication(), DownloadService::class.java).setAction(DownloadService.ACTION_CANCEL).putExtra(DownloadService.EXTRA_ID, id))
    }

    fun retry(task: DownloadTask) {
        val intent = Intent(getApplication(), DownloadService::class.java).setAction(DownloadService.ACTION_START)
        val replacement = task.copy(id = UUID.randomUUID().toString(), retryOf = task.id, createdAt = System.currentTimeMillis(), state = TaskState.READY, progress = null, bytesDownloaded = 0, error = null, localPath = null, contentUri = null, speedBytesPerSecond = null, etaSeconds = null, stage = null, statusDetail = null)
        store.enqueue(replacement)
        ContextCompat.startForegroundService(getApplication(), intent.putExtra(DownloadService.EXTRA_ID, replacement.id))
    }

    fun setDestinationTree(uri: Uri?) {
        destinationPreferences.saveTree(uri)
        mutableDestination.value = uri?.toString()
    }

    fun open(context: Context, task: DownloadTask) {
        val uri = task.contentUri?.let(Uri::parse) ?: task.localPath?.let { path ->
            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", java.io.File(path))
        } ?: return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, task.mimeType ?: "application/octet-stream").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, R.string.no_file_viewer, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun shareMultiple(context: Context, tasks: List<DownloadTask>) {
        val uris = ArrayList(tasks.filter { it.state == TaskState.COMPLETED }.mapNotNull { task ->
            task.contentUri?.let(Uri::parse) ?: task.localPath?.let { path ->
                androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", java.io.File(path))
            }
        })
        if (uris.isEmpty()) return
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = ClipData.newUri(context.contentResolver, context.getString(R.string.share), uris.first()).also { clip ->
                uris.drop(1).forEach { clip.addItem(ClipData.Item(it)) }
            }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
        } catch (_: android.content.ActivityNotFoundException) {
            android.widget.Toast.makeText(context, R.string.no_file_viewer, android.widget.Toast.LENGTH_LONG).show()
        }
    }

    fun share(context: Context, task: DownloadTask) {
        val uri = task.contentUri?.let(Uri::parse) ?: task.localPath?.let { path ->
            androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.files", java.io.File(path))
        } ?: return
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = task.mimeType ?: "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, task.title, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
    }
}
