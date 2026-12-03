package fr.sonfire.downloader.domain

enum class TaskState { WAITING, ANALYZING, READY, DOWNLOADING, PROCESSING, COMPLETED, FAILED, CANCELLED }
enum class TransferStage { PREPARING, DOWNLOADING, MERGING, ARCHIVING, GIF, EXPORTING }
enum class NetworkMode { DIRECT, HTTP_PROXY, SOCKS_PROXY, ORBOT }

data class NetworkProfile(
    val mode: NetworkMode = NetworkMode.DIRECT,
    val host: String? = null,
    val port: Int? = null,
)

data class MediaPreview(
    val url: String,
    val title: String,
    val mimeType: String?,
    val sizeBytes: Long?,
    val provider: String,
    val formats: List<MediaFormat> = emptyList(),
    val selectedFormat: String? = null,
    val syndication: Boolean = false,
    val thumbnailUrl: String? = null,
    val author: String? = null,
    val durationSeconds: Long? = null,
    val playlistIndex: Int? = null,
    val convertToGif: Boolean = false,
) {
    val selectionKey: String get() = if (playlistIndex == null) url else "$url#sonfire-item=$playlistIndex"
}

data class MediaFormat(val selector: String, val label: String, val sizeBytes: Long?)

data class DownloadTask(
    val id: String,
    val url: String,
    val title: String,
    val mimeType: String?,
    val state: TaskState,
    val progress: Int? = null,
    val bytesDownloaded: Long = 0,
    val totalBytes: Long? = null,
    val localPath: String? = null,
    val contentUri: String? = null,
    val error: String? = null,
    val formatSelector: String? = null,
    val syndication: Boolean = false,
    val archivePlan: String? = null,
    val statusDetail: String? = null,
    val archiveFailures: Int = 0,
    val playlistIndex: Int? = null,
    val convertToGif: Boolean = false,
    val speedBytesPerSecond: Long? = null,
    val etaSeconds: Long? = null,
    val gifWidth: Int = 640,
    val gifFps: Int = 15,
    val exportFolder: String? = null,
    val exportBaseName: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val queuePosition: Long = createdAt,
    val stage: TransferStage? = null,
    val retryOf: String? = null,
    val galleryGroup: String? = null,
    val galleryIndex: Int = 0,
)

interface MediaProvider {
    val id: String
    val capabilities: Set<Capability>
    suspend fun analyze(url: String, network: NetworkProfile): Result<MediaPreview>
}

enum class Capability { ANALYZE, VIDEO, AUDIO, IMAGE, GALLERY, AUTHENTICATION, PROXY }
