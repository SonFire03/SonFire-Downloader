package fr.sonfire.downloader

import android.app.Instrumentation
import android.os.Bundle
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import fr.sonfire.downloader.domain.EngineOutput
import fr.sonfire.downloader.domain.NetworkProfile
import fr.sonfire.downloader.media.YtDlpProvider
import kotlinx.coroutines.runBlocking

/** No sessions, no downloads, no writes to history. Live metadata is distinct from fixtures. */
internal object ExtendedPlatformCheck {
    fun run(test: Instrumentation) {
        val engine = YoutubeDL.getInstance()
        engine.init(test.targetContext)
        val request = YoutubeDLRequest("https://example.org")
        request.addOption("--list-extractors")
        val catalog = engine.execute(request, "extended-catalog", null).out
        listOf("facebook", "Pinterest", "Bluesky", "twitch:clips", "soundcloud").forEach { name ->
            check(catalog.lineSequence().any { it.trim().equals(name, true) }) { "Bundled extractor missing: $name" }
        }
        test.sendStatus(2, Bundle().apply { putString("stream", "Bundled extractor catalog: 5/5; engine=" + engine.versionName(test.targetContext)) })
        // Official Bluesky announcement, also a fixture URL in upstream yt-dlp's extractor.
        val video = runBlocking { YtDlpProvider(test.targetContext).analyzeAll(
            "https://bsky.app/profile/bsky.app/post/3l3vgf77uco2g", NetworkProfile(), "extended-public-metadata") }.getOrThrow()
        check(video.isNotEmpty() && video.all { it.mimeType == EngineOutput.VIDEO && it.formats.isNotEmpty() })
        test.sendStatus(2, Bundle().apply { putString("stream", "Bluesky public announcement: metadata and real video formats OK (no download)") })
    }
}
