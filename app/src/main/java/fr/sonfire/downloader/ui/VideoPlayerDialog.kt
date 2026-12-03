package fr.sonfire.downloader.ui

import android.content.Context
import android.content.ContextWrapper
import android.media.MediaPlayer
import android.media.AudioManager
import android.media.AudioAttributes
import android.net.Uri
import android.view.Gravity
import android.widget.FrameLayout
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.VideoControls
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Shared local-file player: no extraction, networking, or hidden background playback. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun VideoPlayerDialog(
    identity: String,
    title: String,
    uri: Uri,
    close: () -> Unit,
    external: (() -> Unit)? = null,
    share: (() -> Unit)? = null,
    index: Int = 0,
    count: Int = 1,
    previous: (() -> Unit)? = null,
    next: (() -> Unit)? = null,
) {
    val selectedTheme = LocalAppTheme.current
    MaterialTheme(colorScheme = AppThemes.scheme(if (selectedTheme == fr.sonfire.downloader.domain.AppTheme.LIGHT) fr.sonfire.downloader.domain.AppTheme.SONFIRE else selectedTheme)) {
    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        val context = LocalContext.current
        val activity = context.playerActivity()
        val audioManager = context.getSystemService(AudioManager::class.java)
        DisposableEffect(activity) {
            val previousStream = activity?.volumeControlStream
            activity?.volumeControlStream = AudioManager.STREAM_MUSIC
            onDispose { if (previousStream != null) activity.volumeControlStream = previousStream }
        }
        var landscape by rememberSaveable { mutableStateOf(false) }
        DisposableEffect(activity) {
            val original = activity?.requestedOrientation
            onDispose { if (original != null) activity.requestedOrientation = original }
        }
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            val controller = window?.let { WindowCompat.getInsetsController(it, view) }
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
            onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
        }
        key(identity) {
            var video by remember { mutableStateOf<VideoView?>(null) }
            var engine by remember { mutableStateOf<MediaPlayer?>(null) }
            var prepared by remember { mutableStateOf(false) }
            var buffering by remember { mutableStateOf(true) }
            var failed by remember { mutableStateOf(false) }
            var playing by rememberSaveable { mutableStateOf(true) }
            var position by rememberSaveable { mutableIntStateOf(0) }
            var duration by remember { mutableIntStateOf(0) }
            var scrubbing by remember { mutableStateOf(false) }
            var controls by remember { mutableStateOf(true) }
            var interaction by remember { mutableIntStateOf(0) }
            var muted by rememberSaveable { mutableStateOf(false) }
            var loop by rememberSaveable { mutableStateOf(false) }
            var crop by rememberSaveable { mutableStateOf(false) }
            var speed by rememberSaveable { mutableFloatStateOf(1f) }
            var speedMenu by remember { mutableStateOf(false) }
            var options by remember { mutableStateOf(false) }
            var hasAudio by remember { mutableStateOf<Boolean?>(null) }
            var streamVolume by remember { mutableIntStateOf(audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)) }
            val maxVolume = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            LaunchedEffect(options, prepared) {
                while (true) {
                    streamVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                    delay(300)
                }
            }
            var notice by remember { mutableStateOf<String?>(null) }
            var frame by remember { mutableStateOf(IntSize.Zero) }
            var dimensions by remember { mutableStateOf(IntSize.Zero) }
            var retry by remember { mutableIntStateOf(0) }
            val accessibility = LocalAccessibilityManager.current
            val accessibilityService = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            var touchExploration by remember { mutableStateOf(accessibilityService.isTouchExplorationEnabled) }
            DisposableEffect(accessibilityService) {
                val listener = android.view.accessibility.AccessibilityManager.TouchExplorationStateChangeListener { touchExploration = it; if (it) controls = true }
                accessibilityService.addTouchExplorationStateChangeListener(listener)
                onDispose { accessibilityService.removeTouchExplorationStateChangeListener(listener) }
            }
            val speedError = stringResource(R.string.video_speed_unavailable)
            val rewindNotice = stringResource(R.string.video_rewind)
            val forwardNotice = stringResource(R.string.video_forward)
            val zeroVolumeNotice = stringResource(R.string.video_system_muted)
            val volumeError = stringResource(R.string.video_volume_unavailable)
            fun touch() { controls = true; interaction++ }
            fun seek(target: Int) {
                if (!prepared || duration <= 0) return
                position = target.coerceIn(0, duration)
                runCatching { video?.seekTo(position) }
                touch()
            }
            fun togglePlayback() {
                if (!prepared) return
                runCatching {
                    if (video?.isPlaying == true) { video?.pause(); playing = false }
                    else { if (position >= duration && duration > 0) { video?.seekTo(0); position = 0 }; video?.start(); playing = true }
                }.onFailure { failed = true; playing = false }
                touch()
            }
            val owner = LocalLifecycleOwner.current
            DisposableEffect(owner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                        runCatching { video?.pause() }; playing = false; controls = true
                    }
                }
                owner.lifecycle.addObserver(observer)
                onDispose { owner.lifecycle.removeObserver(observer) }
            }
            DisposableEffect(Unit) {
                onDispose { runCatching { video?.stopPlayback() }; engine = null; video = null }
            }
            LaunchedEffect(prepared, retry) {
                while (prepared) {
                    if (!scrubbing) runCatching { video?.currentPosition }.getOrNull()?.let { position = it }
                    // Read actual playback state: audio focus loss may pause VideoView externally.
                    if (!buffering) runCatching { video?.isPlaying }.getOrNull()?.let { playing = it }
                    delay(250)
                }
            }
            LaunchedEffect(playing, controls, interaction, scrubbing, speedMenu, options, failed, prepared, touchExploration) {
                if (playing && prepared && !scrubbing && !speedMenu && !options && !failed && controls) {
                    val timeout = accessibility?.calculateRecommendedTimeoutMillis(4500, containsIcons = true, containsText = true, containsControls = true) ?: 4500
                    delay(timeout)
                    if (!touchExploration) controls = false
                }
            }
            LaunchedEffect(notice) { if (notice != null) { delay(1800); notice = null } }
            BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).onSizeChanged { frame = it }) {
                val playerHeight = maxHeight
                val landscapeControls = maxWidth > maxHeight
                if (!failed) key(retry) {
                    AndroidView(modifier = Modifier.fillMaxSize(), factory = { ctx ->
                        FrameLayout(ctx).apply {
                            clipChildren = true
                            addView(VideoView(ctx).apply {
                                video = this
                                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build())
                                setAudioFocusRequest(AudioManager.AUDIOFOCUS_GAIN)
                                setOnPreparedListener { media ->
                                    engine = media; prepared = true; buffering = false
                                    duration = media.duration.coerceAtLeast(0)
                                    dimensions = IntSize(media.videoWidth, media.videoHeight)
                                    media.setOnVideoSizeChangedListener { _, width, height -> dimensions = IntSize(width, height) }
                                    val tracks = runCatching { media.trackInfo }.getOrNull()
                                    hasAudio = tracks?.any { it.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO }
                                    tracks?.indexOfFirst { it.trackType == MediaPlayer.TrackInfo.MEDIA_TRACK_TYPE_AUDIO }?.takeIf { it >= 0 }?.let { audioTrack ->
                                        runCatching { media.selectTrack(audioTrack) }
                                    }
                                    media.isLooping = loop
                                    media.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f)
                                    if (position > 0) seekTo(position)
                                    if (speed != 1f) runCatching { media.playbackParams = media.playbackParams.setSpeed(speed) }.onFailure { speed = 1f; notice = speedError }
                                    if (playing) start() else pause()
                                }
                                setOnInfoListener { _, what, _ ->
                                    if (what == MediaPlayer.MEDIA_INFO_BUFFERING_START) buffering = true
                                    if (what == MediaPlayer.MEDIA_INFO_BUFFERING_END || what == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) buffering = false
                                    false
                                }
                                setOnCompletionListener { playing = false; position = duration; controls = true }
                                setOnErrorListener { _, _, _ -> failed = true; prepared = false; buffering = false; playing = false; controls = true; true }
                                runCatching { setVideoURI(uri) }.onFailure { failed = true; playing = false; buffering = false }
                            }, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
                        }
                    }, update = { container ->
                        container.keepScreenOn = playing && prepared && !failed
                        val child = container.getChildAt(0)
                        VideoControls.viewport(frame.width, frame.height, dimensions.width, dimensions.height, crop)?.let { (width, height) ->
                            if (child.layoutParams.width != width || child.layoutParams.height != height) child.layoutParams = FrameLayout.LayoutParams(width, height, Gravity.CENTER)
                        }
                    }, onRelease = { container ->
                        container.keepScreenOn = false
                        (container.getChildAt(0) as? VideoView)?.let { released ->
                            released.stopPlayback()
                            if (video === released) { video = null; engine = null }
                        }
                    })
                }
                // A separate gesture layer leaves the overlay buttons and slider accessible.
                Box(Modifier.fillMaxSize().pointerInput(Unit) {
                    detectTapGestures(onTap = { controls = if (touchExploration) true else !controls; interaction++ }, onDoubleTap = { point ->
                        if (prepared) { val forward = point.x > size.width / 2; seek(VideoControls.seek(position, if (forward) 10000 else -10000, duration)); notice = if (forward) forwardNotice else rewindNotice }
                    })
                })
                if (buffering && !failed) CircularProgressIndicator(Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.primary)
                notice?.let { Surface(Modifier.align(Alignment.Center), color = MaterialTheme.colorScheme.surface.copy(alpha = .94f), shape = RoundedCornerShape(16.dp)) { Text(it, Modifier.padding(18.dp)) } }
                if (failed) Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(stringResource(R.string.player_unavailable), color = Color.White)
                    Button(onClick = { failed = false; prepared = false; buffering = true; playing = true; retry++; touch() }) { Text(stringResource(R.string.retry)) }
                }
                AnimatedVisibility(visible = controls || failed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
                    Row(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xE6000000), Color.Transparent))).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                            if (dimensions.width > 0 && dimensions.height > 0) Text(stringResource(R.string.video_resolution, dimensions.width, dimensions.height), color = Color.LightGray, style = MaterialTheme.typography.labelSmall)
                            if (count > 1) Text(stringResource(R.string.player_item_count, index + 1, count), color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
                        }
                        IconButton(onClick = close) { Icon(painterResource(R.drawable.ic_player_close), contentDescription = stringResource(R.string.close_preview), tint = Color.White) }
                    }
                }
                AnimatedVisibility(visible = controls || failed, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
                    val transport: @Composable () -> Unit = {
                            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { seek(VideoControls.seek(position, -10000, duration)) }, enabled = prepared && duration > 0, modifier = Modifier.size(48.dp)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(painterResource(R.drawable.ic_player_back), contentDescription = null, tint = if (prepared) Color.White else Color.Gray, modifier = Modifier.size(24.dp))
                                        Text(stringResource(R.string.video_rewind), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                FilledIconButton(onClick = ::togglePlayback, enabled = prepared, modifier = Modifier.size(56.dp)) {
                                    Icon(painterResource(if (playing) R.drawable.ic_player_pause else R.drawable.ic_player_play), contentDescription = stringResource(if (playing) R.string.player_pause else R.string.player_play), modifier = Modifier.size(32.dp))
                                }
                                Spacer(Modifier.width(12.dp))
                                IconButton(onClick = { seek(VideoControls.seek(position, 10000, duration)) }, enabled = prepared && duration > 0, modifier = Modifier.size(48.dp)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(painterResource(R.drawable.ic_player_forward), contentDescription = null, tint = if (prepared) Color.White else Color.Gray, modifier = Modifier.size(24.dp))
                                        Text(stringResource(R.string.video_forward), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                    }
                    val timeline: @Composable () -> Unit = {
                            val seekLabel = stringResource(R.string.video_seek)
                            Slider(value = position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()), valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = prepared && duration > 0,
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = seekLabel },
                                onValueChange = { scrubbing = true; position = it.toInt(); touch() },
                                onValueChangeFinished = { seek(position); scrubbing = false })
                            Text(if (duration > 0) stringResource(R.string.player_time, VideoControls.time(position), VideoControls.time(duration)) else stringResource(R.string.player_unknown_duration, VideoControls.time(position)), color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
                    }
                    if (landscapeControls && !failed) {
                        LandscapeVideoControls(position, duration, prepared, playing, muted, crop,
                            onPlay = ::togglePlayback, onSeek = ::seek,
                            onScrub = { scrubbing = true; position = it; touch() },
                            onScrubFinished = { seek(position); scrubbing = false },
                            onMute = {
                                muted = !muted
                                runCatching { engine?.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f) }
                                if (!muted && streamVolume == 0) notice = zeroVolumeNotice
                                touch()
                            },
                            onFit = { crop = !crop; touch() },
                            onPortrait = if (activity == null) null else ({
                                landscape = false
                                activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                                touch()
                            }),
                            onOptions = { options = true; touch() })
                    } else {
                    Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF0000000))))
                        .heightIn(max = playerHeight * .6f).verticalScroll(rememberScrollState())
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 12.dp, vertical = 4.dp)) {
                            if (!failed) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { transport() }
                                timeline()
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TextButton(onClick = {
                                    muted = !muted
                                    runCatching { engine?.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f) }
                                    if (!muted && streamVolume == 0) notice = zeroVolumeNotice
                                    touch()
                                }, enabled = prepared && !failed, modifier = Modifier.weight(1f)) { Text(stringResource(if (muted) R.string.video_unmute else R.string.video_mute), maxLines = 2) }
                                TextButton(onClick = { options = true; touch() }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.video_options)) }
                            }
                        }
                    }
                }
                if (options) ModalBottomSheet(onDismissRequest = { options = false; speedMenu = false; touch() }) {
                    Column(Modifier.fillMaxWidth().heightIn(max = playerHeight * .82f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.video_options), style = MaterialTheme.typography.titleLarge)
                        notice?.let { Text(it, color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodyMedium) }
                        Text(stringResource(R.string.video_media_volume), style = MaterialTheme.typography.titleSmall)
                        if (hasAudio == false) Text(stringResource(R.string.video_no_audio_track), color = MaterialTheme.colorScheme.secondary)
                        if (streamVolume == 0) Text(stringResource(R.string.video_system_muted), color = MaterialTheme.colorScheme.secondary)
                        val volumeLabel = stringResource(R.string.video_media_volume)
                        Slider(value = streamVolume.toFloat(), valueRange = 0f..maxVolume.toFloat(), steps = (maxVolume - 1).coerceAtLeast(0),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = volumeLabel }, enabled = !audioManager.isVolumeFixed,
                            onValueChange = { value ->
                                val target = value.roundToInt().coerceIn(0, maxVolume)
                                runCatching {
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
                                    streamVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                    if (streamVolume > 0) { engine?.setVolume(1f, 1f); muted = false }
                                }.onFailure { notice = volumeError }
                                touch()
                            })
                        if (audioManager.isVolumeFixed) Text(stringResource(R.string.video_fixed_volume), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { muted = !muted; runCatching { engine?.setVolume(if (muted) 0f else 1f, if (muted) 0f else 1f) }; touch() }, enabled = prepared && !failed, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (muted) R.string.video_unmute else R.string.video_mute)) }
                        Box {
                            TextButton(onClick = { speedMenu = true; touch() }, enabled = prepared && !failed, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.video_speed, speed)) }
                            DropdownMenu(expanded = speedMenu, onDismissRequest = { speedMenu = false; touch() }) {
                                listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f).forEach { rate ->
                                    DropdownMenuItem(text = { Text(stringResource(R.string.video_speed, rate)) }, onClick = {
                                        val wasPlaying = playing
                                        runCatching { engine?.let { it.playbackParams = it.playbackParams.setSpeed(rate); if (!wasPlaying) it.pause(); speed = rate } }.onFailure { notice = speedError }
                                        speedMenu = false; touch()
                                    })
                                }
                            }
                        }
                        TextButton(onClick = { loop = !loop; runCatching { engine?.isLooping = loop }; touch() }, enabled = prepared && !failed, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (loop) R.string.video_loop_on else R.string.video_loop_off)) }
                        TextButton(onClick = { crop = !crop; touch() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (crop) R.string.video_fit else R.string.video_fill)) }
                        if (activity != null) TextButton(onClick = {
                            if (landscapeControls) {
                                landscape = false
                                activity.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                            } else {
                                landscape = !landscape
                                activity.requestedOrientation = if (landscape) android.content.pm.ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else android.content.pm.ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                            options = false; touch()
                        }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(if (landscapeControls) R.string.video_return_portrait else R.string.video_rotate)) }
                        if (count > 1) {
                            TextButton(onClick = { options = false; previous?.invoke() }, enabled = index > 0, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.player_previous)) }
                            TextButton(onClick = { options = false; next?.invoke() }, enabled = index < count - 1, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.player_next)) }
                        }
                        if (external != null) TextButton(onClick = { options = false; external() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.player_external)) }
                        if (share != null) TextButton(onClick = { options = false; share() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.share)) }
                        TextButton(onClick = { options = false; speedMenu = false; touch() }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.close_preview)) }
                    }
                }
            }
        }
    }
}

}

private fun Context.playerActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is ContextWrapper -> baseContext.playerActivity()
    else -> null
}