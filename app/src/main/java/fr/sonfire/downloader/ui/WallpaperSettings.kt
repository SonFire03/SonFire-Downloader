package fr.sonfire.downloader.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import kotlin.math.roundToInt

@Composable fun WallpaperSettings(vm: MainViewModel) {
    val image by vm.wallpaper.collectAsStateWithLifecycle()
    val veil by vm.wallpaperVeil.collectAsStateWithLifecycle()
    val busy by vm.wallpaperBusy.collectAsStateWithLifecycle()
    val status by vm.wallpaperStatus.collectAsStateWithLifecycle()
    var draft by remember(veil) { mutableFloatStateOf(veil.toFloat()) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(vm::importWallpaper) }
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.wallpaper_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.wallpaper_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            image?.let { bitmap ->
                Box(Modifier.fillMaxWidth().height(170.dp).clip(MaterialTheme.shapes.medium)) {
                    Image(bitmap.asImageBitmap(), contentDescription = stringResource(R.string.wallpaper_preview), contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background.copy(alpha = draft / 100f)))
                    Text(stringResource(R.string.wallpaper_preview), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onBackground)
                }
                val veilLabel = stringResource(R.string.wallpaper_veil, draft.roundToInt())
                Text(veilLabel, style = MaterialTheme.typography.bodyMedium)
                Slider(modifier = Modifier.semantics { contentDescription = veilLabel }, value = draft, valueRange = 80f..95f, steps = 14, enabled = !busy,
                    onValueChange = { draft = it }, onValueChangeFinished = { vm.setWallpaperVeil(draft.roundToInt()) })
            }
            Button(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (image == null) R.string.wallpaper_choose else R.string.wallpaper_replace))
            }
            if (image != null) TextButton(onClick = vm::removeWallpaper, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.wallpaper_remove)) }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}
