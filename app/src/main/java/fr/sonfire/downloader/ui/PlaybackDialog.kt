package fr.sonfire.downloader.ui

import android.net.Uri
import android.webkit.WebView
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import fr.sonfire.downloader.PlaybackPreview
import fr.sonfire.downloader.R

@Composable fun PlaybackDialog(preview: PlaybackPreview, close: () -> Unit) {
    if (preview.file != null && preview.error == null && !preview.item.mimeType.orEmpty().startsWith("image/") && !preview.item.mimeType.orEmpty().startsWith("audio/")) {
        VideoPlayerDialog(preview.id, preview.item.title, Uri.fromFile(preview.file), close)
        return
    }
    var playerError by remember(preview.id) { mutableStateOf(false) }
    Dialog(onDismissRequest = close) {
        Surface(shape = MaterialTheme.shapes.large) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(preview.item.title, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                when {
                    preview.error != null || playerError -> Text(preview.error ?: stringResource(R.string.preview_failed))
                    preview.file == null -> { LinearProgressIndicator(Modifier.fillMaxWidth()); Text(stringResource(R.string.preview_loading)) }
                    else -> key(preview.id) {
                        val file = preview.file
                        if (preview.item.mimeType?.startsWith("image/") == true) {
                            AndroidView(modifier = Modifier.fillMaxWidth().height(280.dp), factory = { context ->
                                WebView(context).apply {
                                    settings.javaScriptEnabled = false
                                    settings.blockNetworkLoads = true
                                    settings.allowFileAccess = true
                                    settings.allowContentAccess = false
                                    settings.builtInZoomControls = true
                                    settings.displayZoomControls = false
                                    settings.useWideViewPort = true
                                    settings.loadWithOverviewMode = true
                                    setBackgroundColor(android.graphics.Color.BLACK)
                                    loadUrl(Uri.fromFile(file).toString())
                                }
                            }, onRelease = { it.stopLoading(); it.destroy() })
                        } else {
                            AndroidView(modifier = Modifier.fillMaxWidth().height(280.dp), factory = { context ->
                                VideoView(context).apply {
                                    val player = this
                                    setMediaController(MediaController(context).apply { setAnchorView(player) })
                                    setOnPreparedListener { it.isLooping = false; start() }
                                    setOnErrorListener { _, _, _ -> playerError = true; true }
                                    setVideoURI(Uri.fromFile(file))
                                }
                            }, onRelease = { it.stopPlayback() })
                        }
                    }
                }
                Text(stringResource(R.string.preview_local_note), style = MaterialTheme.typography.bodySmall)
                TextButton(onClick = close, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.close_preview)) }
            }
        }
    }
}
