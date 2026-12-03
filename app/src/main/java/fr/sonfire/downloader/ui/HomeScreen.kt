package fr.sonfire.downloader.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.HomeState
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.*

private val Ink: Color @Composable get() = MaterialTheme.colorScheme.background
private val Surface: Color @Composable get() = MaterialTheme.colorScheme.surface
private val Purple: Color @Composable get() = MaterialTheme.colorScheme.primary
private val Cyan: Color @Composable get() = MaterialTheme.colorScheme.secondary
private val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

@Composable fun HomeScreen(vm: MainViewModel, tasks: List<DownloadTask>, openQueue: () -> Unit, openLibrary: () -> Unit) {
    val state by vm.home.collectAsStateWithLifecycle()
    val keyboard = LocalSoftwareKeyboardController.current
    val active = tasks.count { it.state in QueueOrder.activeStates }
    val waiting = tasks.count { it.state in QueueOrder.pendingStates }
    val failures = QueueOrder.failures(tasks).size
    val recent = tasks.filter { it.state == TaskState.COMPLETED }.sortedByDescending { it.createdAt }.take(3)
    val analyze = { keyboard?.hide(); vm.analyze() }
    val feedback = remember { SnackbarHostState() }
    var knownTasks by remember { mutableStateOf<Set<String>?>(null) }
    val queuedMessage = stringResource(R.string.ui_added_to_queue)
    val queueAction = stringResource(R.string.home_view_queue)
    LaunchedEffect(tasks.map { it.id }) {
        val ids = tasks.map { it.id }.toSet()
        val added = knownTasks?.let { previous -> ids.any { it !in previous } } ?: false
        knownTasks = ids
        if (added && feedback.showSnackbar(queuedMessage, actionLabel = queueAction) == SnackbarResult.ActionPerformed) openQueue()
    }
    val gallery = state.collectionTitle == null && state.items.size > 1
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().padding(bottom = if (gallery) 88.dp else 0.dp).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Image(painterResource(R.drawable.ic_launcher), contentDescription = null, modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_brand), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.home_brand_note), color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            VpnIndicator(vm, compact = true)
        }
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, Purple.copy(alpha = .3f))) {
            Column(Modifier.background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(Surface, Purple, .12f), Surface))).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.new_download), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    TextButton(onClick = vm::requestClipboardPaste, enabled = !state.analyzing) {
                        Icon(painterResource(R.drawable.ic_paste), contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.paste_short))
                    }
                }
                ClipboardEntry(vm, state.analyzing, state.input)
                OutlinedTextField(value = state.input, onValueChange = vm::setInput, modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.link_short)) },
                    placeholder = { Text("https://…") }, minLines = 2, maxLines = 4, shape = RoundedCornerShape(16.dp),
                    trailingIcon = { if (state.input.isNotEmpty()) TextButton(onClick = { vm.setInput("") }) { Text(stringResource(R.string.home_clear_link)) } },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { if (state.input.isNotBlank() && !state.analyzing) analyze() }))
                Button(onClick = analyze, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = !state.analyzing && state.input.isNotBlank(), shape = RoundedCornerShape(16.dp)) {
                    if (state.analyzing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    else Icon(painterResource(R.drawable.ic_search), contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(if (state.analyzing) R.string.analyzing_media else R.string.analyze_link), fontWeight = FontWeight.Bold)
                }
                if (state.analyzing) TextButton(onClick = { vm.setInput(state.input) }) { Text(stringResource(R.string.home_stop_analysis)) }
                AnimatedVisibility(visible = state.error != null) {
                    Surface(color = MaterialTheme.colorScheme.error.copy(alpha = .08f), shape = RoundedCornerShape(16.dp)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.ui_error_title), style = MaterialTheme.typography.titleSmall)
                            Text(state.error.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = analyze, enabled = !state.analyzing && state.input.isNotBlank()) { Text(stringResource(R.string.retry)) }
                        }
                    }
                }
                state.diagnostic?.let { diagnostic ->
                    var show by remember(diagnostic) { mutableStateOf(false) }
                    TextButton(onClick = { show = !show }) { Text(stringResource(R.string.technical_details)) }
                    if (show) Text(diagnostic, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.fillMaxWidth().background(Ink, RoundedCornerShape(12.dp)).padding(12.dp))
                }
            }
        }
        if (state.preview != null) Text(stringResource(R.string.home_result_heading), style = MaterialTheme.typography.titleMedium, color = Cyan)
        if (state.collectionTitle != null) PlaylistPanel(state, vm)
        if (state.collectionTitle == null) state.preview?.let { preview ->
            if (state.items.size > 1) {
                Text(stringResource(R.string.gallery_count, state.items.size), modifier = Modifier.padding(top = 16.dp))
                Text(stringResource(R.string.media_selection_hint), color = Muted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { vm.selectAllGallery(true) }) { Text(stringResource(R.string.select_all)) }
                    TextButton(onClick = { vm.selectAllGallery(false) }) { Text(stringResource(R.string.select_none)) }
                }
                LazyVerticalGrid(columns = GridCells.Adaptive(140.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 440.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(state.items, key = { _, item -> item.selectionKey }) { index, item ->
                        Card(onClick = { vm.toggleGalleryItem(item.selectionKey) }, colors = CardDefaults.cardColors(containerColor = Surface), border = BorderStroke(if (item.selectionKey in state.selectedUrls) 2.dp else 1.dp, if (item.selectionKey in state.selectedUrls) Purple else Muted.copy(alpha = .2f))) {
                            Column(Modifier.padding(8.dp)) {
                                MediaArtwork(item, compact = true)
                                item.durationSeconds?.let { Text(stringResource(R.string.media_duration, it / 60, it % 60), style = MaterialTheme.typography.labelSmall, color = Cyan) }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(checked = item.selectionKey in state.selectedUrls, onCheckedChange = { vm.toggleGalleryItem(item.selectionKey) })
                                    Text(stringResource(R.string.gallery_item, index + 1, mediaLabel(if (item.convertToGif) "image/gif" else item.mimeType)), style = MaterialTheme.typography.labelMedium)
                                }
                                Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                TextButton(onClick = { vm.selectItem(item) }) { Text(stringResource(R.string.preview_media)) }
                                TextButton(onClick = { vm.playPreview(item) }) { Text(stringResource(R.string.play_preview)) }
                            }
                        }
                    }
                }

            }
            Spacer(Modifier.height(16.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(24.dp), border = BorderStroke(1.dp, Cyan.copy(alpha = .25f))) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BadgeLabel(stringResource(R.string.media_found), Cyan)
                    MediaArtwork(preview)
                    OutlinedButton(onClick = { vm.playPreview(preview) }) { Text(stringResource(R.string.play_preview)) }
                    Text(preview.title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(preview.provider, color = Cyan)
                    preview.author?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Muted) }
                    preview.durationSeconds?.let { Text(stringResource(R.string.media_duration, it / 60, it % 60), color = Muted) }
                    val audioSelected = preview.selectedFormat == "bestaudio" || preview.formats.any { it.selector == preview.selectedFormat && it.label.startsWith("Audio") }
                    Text(mediaLabel(if (audioSelected) "audio/*" else if (preview.convertToGif) "image/gif" else preview.mimeType), color = Muted)
                    if (preview.mimeType == "application/x-sonfire-ytdlp" || preview.mimeType?.startsWith("video/") == true) {
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val hasVideo = preview.formats.isEmpty() || preview.formats.any { !it.label.startsWith("Audio") }
                            if (hasVideo) FilterChip(selected = !preview.convertToGif && !audioSelected, onClick = { vm.setGifOutput(false) }, label = { Text(stringResource(R.string.home_video_type)) })
                            val audio = preview.formats.lastOrNull { it.label.startsWith("Audio") || it.selector == "bestaudio" }
                            if (audio != null) FilterChip(selected = !preview.convertToGif && audioSelected, onClick = { vm.setGifOutput(false); vm.selectFormat(audio.selector) }, label = { Text(stringResource(R.string.media_audio)) })
                            if (hasVideo) FilterChip(selected = preview.convertToGif, onClick = { vm.setGifOutput(true) }, label = { Text(stringResource(R.string.media_gif)) })
                        }
                        if (preview.convertToGif) {
                            val gifWidth by vm.downloadSettings.gifWidth.collectAsStateWithLifecycle()
                            val gifFps by vm.downloadSettings.gifFps.collectAsStateWithLifecycle()
                            Text(stringResource(R.string.gif_current_quality, gifWidth, gifFps), color = Cyan)
                            Text(stringResource(R.string.gif_conversion_note), color = Muted, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    Text((preview.formats.firstOrNull { it.selector == preview.selectedFormat }?.sizeBytes ?: preview.sizeBytes)?.let(::formatBytes) ?: stringResource(R.string.unknown_size))
                    if (preview.formats.isNotEmpty()) {
                        var advanced by remember(preview.selectionKey) { mutableStateOf(false) }
                        TextButton(onClick = { advanced = !advanced }) { Text(stringResource(R.string.ui_quality_options)) }
                        Text(preview.formats.firstOrNull { it.selector == preview.selectedFormat }?.label ?: stringResource(R.string.auto_quality), style = MaterialTheme.typography.bodySmall, color = Cyan)
                        AnimatedVisibility(visible = advanced) { Column {
                        var expanded by remember { mutableStateOf(false) }
                        OutlinedButton(onClick = { expanded = true }) {
                            Text(preview.formats.firstOrNull { it.selector == preview.selectedFormat }?.label ?: stringResource(R.string.auto_quality))
                        }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.auto_quality)) }, onClick = { vm.selectFormat(null); expanded = false })
                            preview.formats.filter { !preview.convertToGif || !it.label.startsWith("Audio") }.forEach { format ->
                                DropdownMenuItem(text = { Text(format.label) }, onClick = { vm.selectFormat(format.selector); expanded = false })
                            }
                        }
                        } }
                    }
                    Button(onClick = { vm.download(preview) }, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(16.dp)) { Text(stringResource(if (state.items.size > 1) R.string.download_this_media else R.string.download)) }
                }
            }
        }
        OutlinedCard(onClick = { vm.openBatch() }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.outlinedCardColors(containerColor = Purple.copy(alpha = .06f)), border = BorderStroke(1.dp, Purple.copy(alpha = .2f))) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Icon(painterResource(R.drawable.ic_library), contentDescription = null, tint = Purple, modifier = Modifier.size(26.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.batch_title), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.home_batch_note), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (active + waiting + failures > 0) Card(onClick = openQueue, colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(18.dp)) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_download), contentDescription = null, tint = Cyan)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(R.string.home_queue_heading), fontWeight = FontWeight.SemiBold)
                    Text(stringResource(R.string.queue_counts, active, waiting), color = Cyan, style = MaterialTheme.typography.bodySmall)
                    if (failures > 0) Text(stringResource(R.string.home_failed_count, failures), color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(R.string.home_view_queue), color = Purple, style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.home_recent_heading), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            TextButton(onClick = openLibrary) { Text(stringResource(R.string.home_view_library)) }
        }
        if (recent.isNotEmpty()) recent.forEach { HomeRecent(it, vm) }
        else EmptyPanel(R.string.home_recent_empty_title, R.string.home_recent_empty_note)
        Text(stringResource(R.string.home_sources), color = Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 16.dp))
    }
    if (!gallery) SnackbarHost(feedback, modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp))
    if (gallery) Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), color = Surface, shadowElevation = 8.dp) {
        Button(onClick = vm::downloadSelected, enabled = state.selectedUrls.isNotEmpty(), modifier = Modifier.padding(16.dp).fillMaxWidth().heightIn(min = 54.dp)) {
            Text(stringResource(R.string.download_selection, state.selectedUrls.size))
        }
    }
    }
}

@Composable private fun HomeRecent(task: DownloadTask, vm: MainViewModel) {
    val context = LocalContext.current
    var bitmap by remember(task.id, task.contentUri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(task.id, task.contentUri) { bitmap = LocalMediaThumbnail.load(context, task) }
    Card(onClick = { vm.openLibraryFile(context, task) }, colors = CardDefaults.cardColors(containerColor = Surface), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(10.dp)).background(Purple.copy(alpha = .1f)), contentAlignment = Alignment.Center) {
                bitmap?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                    ?: Icon(painterResource(R.drawable.ic_library), contentDescription = null, tint = Purple)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(task.exportBaseName ?: task.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                val label = when (LibraryQuery.kind(task)) {
                    LibraryFilter.VIDEO -> R.string.home_video_type; LibraryFilter.GIF -> R.string.library_filter_gif
                    LibraryFilter.PHOTO -> R.string.media_photo; LibraryFilter.AUDIO -> R.string.media_audio
                    LibraryFilter.ARCHIVE -> R.string.library_filter_zip; else -> R.string.unknown_type
                }
                Text(stringResource(label) + " · " + ExportOrganization.platform("", task.url), color = Cyan, style = MaterialTheme.typography.bodySmall)
                if (task.bytesDownloaded > 0) Text(android.text.format.Formatter.formatShortFileSize(context, task.bytesDownloaded), color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable private fun PlaylistPanel(state: HomeState, vm: MainViewModel) {
    var chooseTracks by remember(state.collectionTitle, state.items) { mutableStateOf(false) }
    val count = state.items.count { it.selectionKey in state.selectedUrls }
    Card(Modifier.fillMaxWidth().padding(top = 20.dp), shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Surface), border = BorderStroke(1.dp, Purple.copy(alpha = .3f))) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            BadgeLabel(stringResource(R.string.playlist_heading))
            Text(state.collectionTitle.orEmpty(), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.playlist_available_count, state.items.size), color = Cyan)
            Text(stringResource(R.string.playlist_zip_explanation, count), color = Muted)
            Button(onClick = vm::downloadPlaylistZip, enabled = count > 0,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(16.dp)) {
                Icon(painterResource(R.drawable.ic_download), contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(if (count == state.items.size) R.string.zip_download_all else R.string.zip_download_selected, count), fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { chooseTracks = !chooseTracks }, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(if (chooseTracks) R.string.hide_track_list else R.string.choose_tracks))
            }
            if (chooseTracks) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    TextButton(onClick = { vm.selectAllGallery(true) }) { Text(stringResource(R.string.select_all)) }
                    TextButton(onClick = { vm.selectAllGallery(false) }) { Text(stringResource(R.string.select_none)) }
                }
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    itemsIndexed(state.items) { index, track ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = track.selectionKey in state.selectedUrls, onCheckedChange = { vm.toggleGalleryItem(track.selectionKey) })
                            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                                Text("${index + 1}. ${track.title}", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                track.author?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
            }
            if (state.collectionSkipped > 0) Text(stringResource(R.string.playlist_skipped, state.collectionSkipped), color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(stringResource(R.string.zip_destination_note), color = Muted, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable private fun MediaArtwork(preview: fr.sonfire.downloader.domain.MediaPreview, compact: Boolean = false) {
    val link = preview.thumbnailUrl ?: preview.url.takeIf { preview.mimeType?.startsWith("image/") == true } ?: return
    var bitmap by remember(link, preview.url) { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(link, preview.url) {
        bitmap = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { fr.sonfire.downloader.media.PreviewLoader.load(link, fr.sonfire.downloader.network.TorTransport.isOnion(preview.url)) }.getOrNull()
        }
    }
    bitmap?.let {
        Image(it.asImageBitmap(), contentDescription = stringResource(R.string.preview_description), contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth().heightIn(min = if (compact) 120.dp else 180.dp, max = if (compact) 160.dp else 280.dp).clip(RoundedCornerShape(16.dp)).background(Ink))
    }
}

@Composable private fun VpnIndicator(vm: MainViewModel, compact: Boolean = false) {
    val status by vm.vpnStatus.collectAsStateWithLifecycle()
    val label = when (status) {
        fr.sonfire.downloader.network.VpnStatus.DETECTED -> if (compact) R.string.vpn_short_on else R.string.vpn_detected
        fr.sonfire.downloader.network.VpnStatus.NOT_DETECTED -> if (compact) R.string.vpn_short_off else R.string.vpn_not_detected
        fr.sonfire.downloader.network.VpnStatus.UNAVAILABLE -> if (compact) R.string.vpn_short_unknown else R.string.vpn_unavailable
    }
    BadgeLabel(stringResource(label), if (status == fr.sonfire.downloader.network.VpnStatus.DETECTED) Cyan else Muted)
}

@Composable private fun BadgeLabel(label: String, tint: Color = Purple) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = tint,
        modifier = Modifier.background(tint.copy(alpha = .1f), RoundedCornerShape(10.dp)).padding(horizontal = 12.dp, vertical = 8.dp))
}

@Composable private fun EmptyPanel(title: Int, description: Int) {
    Column(Modifier.fillMaxWidth().background(Surface.copy(alpha = .65f), RoundedCornerShape(20.dp)).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Icon(painterResource(R.drawable.ic_library), contentDescription = null, tint = Purple, modifier = Modifier.size(32.dp))
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(description), color = Muted, style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable private fun mediaLabel(mime: String?): String = stringResource(when {
    mime == "image/gif" -> R.string.media_gif
    mime?.startsWith("image/") == true -> R.string.media_photo
    mime?.startsWith("audio/") == true -> R.string.media_audio
    mime?.startsWith("video/") == true || mime == "application/x-sonfire-ytdlp" -> R.string.media_video
    else -> R.string.unknown_type
})

private fun formatBytes(value: Long): String = when {
    value >= 1_000_000_000 -> "%.1f Go".format(value / 1_000_000_000.0)
    value >= 1_000_000 -> "%.1f Mo".format(value / 1_000_000.0)
    value >= 1_000 -> "%.1f Ko".format(value / 1_000.0)
    else -> "$value o"
}
