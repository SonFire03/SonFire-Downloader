package fr.sonfire.downloader.ui

import android.net.Uri
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.VideoView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.LibraryPlayback
import kotlinx.coroutines.delay

@Composable fun LibraryPlayerDialog(session: LibraryPlayback, vm: MainViewModel) {
    val task = session.current
    val context = LocalContext.current
    if (task.mimeType?.startsWith("video/") == true) {
        VideoPlayerDialog(task.id, task.title, Uri.parse(task.contentUri), vm::closeLibraryPlayer,
            external = { vm.open(context, task) }, share = { vm.share(context, task) },
            index = session.index, count = session.items.size,
            previous = { vm.moveLibraryFile(-1) }, next = { vm.moveLibraryFile(1) })
        return
    }
    Dialog(onDismissRequest = vm::closeLibraryPlayer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(task.title, modifier = Modifier.weight(1f), maxLines = 2, style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = vm::closeLibraryPlayer) { Text(stringResource(R.string.close_preview)) }
                }
                if (session.items.size > 1) Text(stringResource(R.string.player_item_count, session.index + 1, session.items.size), color = MaterialTheme.colorScheme.secondary)
                key(task.id) {
                    var failed by remember { mutableStateOf(false) }
                    var prepared by remember { mutableStateOf(false) }
                    var player by remember { mutableStateOf<VideoView?>(null) }
                    var audioPlayer by remember { mutableStateOf<android.media.MediaPlayer?>(null) }
                    var playing by rememberSaveable(task.id) { mutableStateOf(true) }
                    var position by rememberSaveable(task.id) { mutableIntStateOf(0) }
                    var duration by remember { mutableIntStateOf(0) }
                    var scrubbing by remember { mutableStateOf(false) }
                    val image = task.mimeType?.startsWith("image/") == true
                    val audio = task.mimeType?.startsWith("audio/") == true
                    val audioManager = context.getSystemService(android.media.AudioManager::class.java)
                    val audioAttributes = remember { android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_MUSIC).build() }
                    val audioFocus = remember(task.id) {
                        android.media.AudioFocusRequest.Builder(android.media.AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(audioAttributes)
                            .setOnAudioFocusChangeListener { change -> if (change < 0) { runCatching { audioPlayer?.pause() }; playing = false } }.build()
                    }
                    DisposableEffect(task.id, audio) {
                        if (audio) {
                            val engine = android.media.MediaPlayer()
                            audioPlayer = engine
                            engine.setAudioAttributes(audioAttributes)
                            engine.setOnPreparedListener {
                                prepared = true; duration = it.duration.coerceAtLeast(0)
                                if (position > 0) it.seekTo(position)
                                if (playing && audioManager.requestAudioFocus(audioFocus) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) it.start() else playing = false
                            }
                            engine.setOnCompletionListener { playing = false; audioManager.abandonAudioFocusRequest(audioFocus) }
                            engine.setOnErrorListener { _, _, _ -> failed = true; prepared = false; true }
                            runCatching { engine.setDataSource(context, Uri.parse(task.contentUri)); engine.prepareAsync() }.onFailure { failed = true }
                            onDispose { engine.release(); audioManager.abandonAudioFocusRequest(audioFocus); audioPlayer = null }
                        } else onDispose { }
                    }
                    val owner = LocalLifecycleOwner.current
                    DisposableEffect(owner) {
                        val observer = LifecycleEventObserver { _, event ->
                            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                                player?.pause(); runCatching { audioPlayer?.pause() }
                                if (audio) audioManager.abandonAudioFocusRequest(audioFocus)
                                playing = false
                            }
                        }
                        owner.lifecycle.addObserver(observer)
                        onDispose { owner.lifecycle.removeObserver(observer); player?.stopPlayback() }
                    }
                    LaunchedEffect(player, audioPlayer, prepared) {
                        while ((player != null || audioPlayer != null) && prepared) {
                            if (!scrubbing) runCatching { if (audio) audioPlayer!!.currentPosition else player!!.currentPosition }.getOrNull()?.let { position = it }
                            delay(300)
                        }
                    }
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        if (failed) Text(stringResource(R.string.player_unavailable))
                        else if (image) AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                            WebView(ctx).apply {
                                contentDescription = ctx.getString(R.string.player_image_loading)
                                settings.javaScriptEnabled = false
                                settings.blockNetworkLoads = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                setBackgroundColor(android.graphics.Color.BLACK)
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        if (!failed) view?.contentDescription = ctx.getString(R.string.player_image_loaded)
                                    }
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: android.webkit.WebResourceRequest?) = request?.url?.scheme != "content"
                                    override fun onReceivedError(view: WebView?, request: android.webkit.WebResourceRequest?, error: android.webkit.WebResourceError?) {
                                        if (request?.isForMainFrame == true) failed = true
                                    }
                                    override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean { failed = true; return true }
                                }
                                loadUrl(task.contentUri!!)
                            }
                        }, onRelease = { it.stopLoading(); it.destroy() })
                        else if (audio) {
                            Text(stringResource(R.string.player_audio), style = MaterialTheme.typography.headlineSmall)
                            if (!prepared) CircularProgressIndicator()
                        } else {
                            AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                                VideoView(ctx).apply {
                                    player = this
                                    setAudioFocusRequest(android.media.AudioManager.AUDIOFOCUS_GAIN)
                                    setOnPreparedListener { media ->
                                        prepared = true
                                        duration = media.duration.coerceAtLeast(0)
                                        if (position > 0) seekTo(position)
                                        if (playing) start()
                                    }
                                    setOnCompletionListener { playing = false }
                                    setOnErrorListener { _, _, _ -> failed = true; prepared = false; true }
                                    runCatching { setVideoURI(Uri.parse(task.contentUri)) }.onFailure { failed = true }
                                }
                            }, onRelease = { it.stopPlayback(); player = null })
                            if (!prepared) CircularProgressIndicator()
                        }
                    }
                    if (!image && !failed) {
                        Slider(value = position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()), valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = prepared && duration > 0,
                            onValueChange = { scrubbing = true; position = it.toInt() }, onValueChangeFinished = { if (audio) audioPlayer?.seekTo(position) else player?.seekTo(position); scrubbing = false })
                        Text(if (duration > 0) stringResource(R.string.player_time, time(position), time(duration)) else stringResource(R.string.player_unknown_duration, time(position)), style = MaterialTheme.typography.bodySmall)
                        Button(onClick = {
                            if (audio) audioPlayer?.let { engine ->
                                if (playing) { engine.pause(); playing = false; audioManager.abandonAudioFocusRequest(audioFocus) }
                                else if (audioManager.requestAudioFocus(audioFocus) == android.media.AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { engine.start(); playing = true }
                            } else player?.let { if (playing) { it.pause(); playing = false } else { it.start(); playing = true } }
                        }, enabled = prepared, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(if (playing) R.string.player_pause else R.string.player_play))
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.open(context, task) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.player_external)) }
                        TextButton(onClick = { vm.share(context, task) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.share)) }
                    }
                }
                if (session.items.size > 1) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = { vm.moveLibraryFile(-1) }, enabled = session.index > 0, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.player_previous)) }
                    OutlinedButton(onClick = { vm.moveLibraryFile(1) }, enabled = session.index < session.items.lastIndex, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.player_next)) }
                }
            }
        }
    }
}
private fun time(milliseconds: Int): String = "%d:%02d".format(milliseconds / 60000, milliseconds / 1000 % 60)
