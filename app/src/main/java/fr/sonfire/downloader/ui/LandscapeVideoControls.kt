package fr.sonfire.downloader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.VideoControls

/** Landscape only. Shares playback actions, without modifying the portrait controls. */
@Composable internal fun LandscapeVideoControls(
    position: Int, duration: Int, prepared: Boolean, playing: Boolean, muted: Boolean, crop: Boolean,
    onPlay: () -> Unit, onSeek: (Int) -> Unit, onScrub: (Int) -> Unit, onScrubFinished: () -> Unit,
    onMute: () -> Unit, onFit: () -> Unit, onPortrait: (() -> Unit)?, onOptions: () -> Unit,
) {
    val toolColors = IconButtonDefaults.iconButtonColors(contentColor = Color.White, disabledContentColor = Color.Gray)
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xB3000000), Color(0xF5000000))))
        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)), contentAlignment = Alignment.BottomCenter) {
        BoxWithConstraints(Modifier.widthIn(max = 1100.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
            val wide = maxWidth >= 600.dp
            val narrow = maxWidth < 320.dp
            val skipSize = if (narrow) 48.dp else 56.dp
            val playSize = if (narrow) 56.dp else 64.dp
            val transportGap = if (narrow) 4.dp else 12.dp
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(0.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(VideoControls.time(position), color = Color.White, style = MaterialTheme.typography.labelMedium)
                    Text(if (duration > 0) VideoControls.time(duration) else stringResource(R.string.video_duration_unknown),
                        color = Color.LightGray, style = MaterialTheme.typography.labelMedium)
                }
                val seekLabel = stringResource(R.string.video_seek)
                Slider(value = position.toFloat().coerceIn(0f, duration.coerceAtLeast(1).toFloat()),
                    valueRange = 0f..duration.coerceAtLeast(1).toFloat(), enabled = prepared && duration > 0,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = seekLabel },
                    onValueChange = { onScrub(it.toInt()) }, onValueChangeFinished = onScrubFinished)
                val leading: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(colors = toolColors, onClick = onMute, enabled = prepared, modifier = Modifier.size(48.dp)) {
                            Icon(painterResource(if (muted) R.drawable.ic_player_muted else R.drawable.ic_player_volume),
                                contentDescription = stringResource(if (muted) R.string.video_unmute else R.string.video_mute))
                        }
                        if (wide) IconButton(colors = toolColors, onClick = onFit, modifier = Modifier.size(48.dp)) {
                            Icon(painterResource(R.drawable.ic_player_fit), contentDescription = stringResource(if (crop) R.string.video_fit else R.string.video_fill))
                        }
                    }
                }
                val transport: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(transportGap)) {
                        IconButton(colors = toolColors, onClick = { onSeek(VideoControls.seek(position, -10000, duration)) }, enabled = prepared && duration > 0, modifier = Modifier.size(skipSize)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painterResource(R.drawable.ic_player_back), contentDescription = null, modifier = Modifier.size(24.dp))
                                Text(stringResource(R.string.video_rewind), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        FilledIconButton(onClick = onPlay, enabled = prepared, modifier = Modifier.size(playSize)) {
                            Icon(painterResource(if (playing) R.drawable.ic_player_pause else R.drawable.ic_player_play),
                                contentDescription = stringResource(if (playing) R.string.player_pause else R.string.player_play), modifier = Modifier.size(32.dp))
                        }
                        IconButton(colors = toolColors, onClick = { onSeek(VideoControls.seek(position, 10000, duration)) }, enabled = prepared && duration > 0, modifier = Modifier.size(skipSize)) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(painterResource(R.drawable.ic_player_forward), contentDescription = null, modifier = Modifier.size(24.dp))
                                Text(stringResource(R.string.video_forward), style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                val trailing: @Composable () -> Unit = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (wide) {
                            if (onPortrait != null) IconButton(colors = toolColors, onClick = onPortrait, modifier = Modifier.size(48.dp)) {
                                Icon(painterResource(R.drawable.ic_player_portrait), contentDescription = stringResource(R.string.video_return_portrait))
                            } else Spacer(Modifier.width(48.dp))
                        }
                        IconButton(colors = toolColors, onClick = onOptions, modifier = Modifier.size(48.dp)) {
                            Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.video_options))
                        }
                    }
                }
                if (narrow) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) { transport() }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { leading(); trailing() }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        leading(); transport(); trailing()
                    }
                }
            }
        }
    }
}
