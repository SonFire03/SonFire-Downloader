package fr.sonfire.downloader.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.*
import java.text.DateFormat
import java.util.Date

private val Tile: Color @Composable get() = MaterialTheme.colorScheme.surface
private val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val Accent: Color @Composable get() = MaterialTheme.colorScheme.primary
private val Cyan: Color @Composable get() = MaterialTheme.colorScheme.secondary

@Composable fun LibraryScreen(tasks: List<DownloadTask>, vm: MainViewModel) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(LibrarySort.RECENT) }
    var grid by rememberSaveable { mutableStateOf(true) }
    var selected by rememberSaveable(stateSaver = listSaver<Set<String>, String>(save = { it.toList() }, restore = { it.toSet() })) { mutableStateOf(setOf<String>()) }
    var selecting by rememberSaveable { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleteFiles by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    BackHandler(enabled = selecting && !busy) { selected = emptySet(); selecting = false }
    val context = LocalContext.current
    LaunchedEffect(tasks) { selected = selected.intersect(tasks.filter { it.state in setOf(TaskState.COMPLETED, TaskState.FAILED, TaskState.CANCELLED) }.map { it.id }.toSet()) }
    var sorting by remember { mutableStateOf(false) }
    var management by remember { mutableStateOf(false) }
    var clear by rememberSaveable { mutableStateOf(false) }
    val filtered = remember(tasks, query, filter, sort) { LibraryQuery.select(tasks, query, filter, sort) }
    val completed = tasks.count { it.state == TaskState.COMPLETED }
    val issues = tasks.count { it.state == TaskState.FAILED || it.state == TaskState.CANCELLED }
    Column(Modifier.fillMaxSize()) {
    if (selecting || selected.isNotEmpty()) Surface(color = Accent.copy(alpha = .12f), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.ui_selected_count, selected.size), modifier = Modifier.weight(1f))
                TextButton(enabled = !busy, onClick = { selected = emptySet(); selecting = false }) { Text(stringResource(R.string.cancel)) }
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                TextButton(enabled = !busy && filtered.isNotEmpty(), onClick = { selected = selected + filtered.map { it.id } }) { Text(stringResource(R.string.library_select_visible)) }
                TextButton(enabled = !busy && selected.isNotEmpty() && tasks.filter { it.id in selected }.all { it.state == TaskState.COMPLETED },
                    onClick = { vm.shareMultiple(context, tasks.filter { it.id in selected }) }) { Text(stringResource(R.string.share)) }
                TextButton(enabled = !busy && selected.isNotEmpty(), onClick = { deleteFiles = false; deleting = true }) { Text(stringResource(R.string.library_delete_selected)) }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
    LazyVerticalGrid(columns = if (grid) GridCells.Adaptive(160.dp) else GridCells.Fixed(1),
        modifier = Modifier.weight(1f), contentPadding = PaddingValues(20.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.library_eyebrow), color = Accent, style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(R.string.library), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    }
                    Box {
                        TextButton(onClick = { management = true }) { Text(stringResource(R.string.library_manage)) }
                        DropdownMenu(expanded = management, onDismissRequest = { management = false }) {
                            DropdownMenuItem(text = { Text(stringResource(R.string.library_select)) }, enabled = filtered.isNotEmpty(),
                                onClick = { management = false; selecting = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.clear_history_title)) }, enabled = tasks.isNotEmpty(),
                                onClick = { management = false; clear = true })
                        }
                    }
                }
                Surface(color = Accent.copy(alpha = .1f), shape = RoundedCornerShape(20.dp)) {
                    Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(R.string.library_summary, completed), color = Cyan, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(stringResource(R.string.library_summary_note), color = Muted, style = MaterialTheme.typography.bodySmall)
                        if (issues > 0) TextButton(onClick = { filter = LibraryFilter.ISSUES }) { Text(stringResource(R.string.library_issues_count, issues)) }
                    }
                }
                Text(stringResource(R.string.ui_selection_hint), color = Muted, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text(stringResource(R.string.library_search)) }, shape = RoundedCornerShape(16.dp),
                    trailingIcon = { if (query.isNotEmpty()) TextButton(onClick = { query = "" }) { Text(stringResource(R.string.library_clear_search)) } })
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LibraryFilter.entries.forEach { value ->
                        FilterChip(selected = filter == value, onClick = { filter = value }, label = { Text(stringResource(filterLabel(value))) })
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (!selecting && selected.isEmpty()) TextButton(enabled = filtered.isNotEmpty(), onClick = { selecting = true }) { Text(stringResource(R.string.library_select)) }
                    Text(stringResource(R.string.library_results, filtered.size), modifier = Modifier.weight(1f), color = Muted, style = MaterialTheme.typography.bodySmall)
                    Box {
                        TextButton(onClick = { sorting = true }) { Text(stringResource(sortLabel(sort))) }
                        DropdownMenu(expanded = sorting, onDismissRequest = { sorting = false }) {
                            LibrarySort.entries.forEach { value -> DropdownMenuItem(text = { Text(stringResource(sortLabel(value))) }, onClick = { sort = value; sorting = false }) }
                        }
                    }
                    TextButton(onClick = { grid = !grid }) { Text(stringResource(if (grid) R.string.library_list else R.string.library_grid)) }
                }
            }
        }
        if (filtered.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.fillMaxWidth().background(Tile, RoundedCornerShape(20.dp)).padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(painterResource(R.drawable.ic_library), contentDescription = null, tint = Accent, modifier = Modifier.size(36.dp))
                Text(stringResource(if (tasks.isEmpty()) R.string.library_empty_title else R.string.library_no_results), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(if (tasks.isEmpty()) R.string.empty_library else R.string.library_search_hint), color = Muted)
                if (tasks.isNotEmpty()) TextButton(onClick = { query = ""; filter = LibraryFilter.ALL }) { Text(stringResource(R.string.library_reset)) }
            }
        }
        items(filtered, key = { it.id }) { task -> LibraryItem(task, grid, vm, task.id in selected, selecting || selected.isNotEmpty()) {
            if (!busy) { selecting = true; selected = if (task.id in selected) selected - task.id else selected + task.id }
        } }
    }
    }
    if (deleting) AlertDialog(onDismissRequest = { deleting = false },
        title = { Text(stringResource(R.string.library_delete_title, selected.size)) },
        text = { Column {
            Text(stringResource(R.string.library_delete_note))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = deleteFiles, onCheckedChange = { deleteFiles = it },
                    enabled = tasks.filter { it.id in selected }.all { it.state == TaskState.COMPLETED && it.contentUri != null })
                Text(stringResource(R.string.library_delete_files), modifier = Modifier.weight(1f))
            }
            if (deleteFiles) Text(stringResource(R.string.library_delete_irreversible), color = MaterialTheme.colorScheme.error)
        } },
        confirmButton = { TextButton(onClick = {
            val ids = selected.toSet()
            deleting = false; busy = true
            vm.removeLibraryEntries(ids, deleteFiles) { message ->
                busy = false; selected = emptySet(); selecting = false; result = message
            }
        }) { Text(stringResource(R.string.library_delete_selected)) } },
        dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } })
    result?.let { message -> AlertDialog(onDismissRequest = { result = null },
        title = { Text(stringResource(R.string.library_delete_selected)) }, text = { Text(message) },
        confirmButton = { TextButton(onClick = { result = null }) { Text(stringResource(R.string.close_preview)) } }) }
    if (clear) AlertDialog(onDismissRequest = { clear = false }, title = { Text(stringResource(R.string.clear_history_title)) },
        text = { Text(stringResource(R.string.clear_history_note)) },
        confirmButton = { TextButton(onClick = { clear = false; vm.clearHistory() }) { Text(stringResource(R.string.clear_history_confirm)) } },
        dismissButton = { TextButton(onClick = { clear = false }) { Text(stringResource(R.string.cancel)) } })
}

@OptIn(ExperimentalFoundationApi::class)
@Composable private fun LibraryItem(task: DownloadTask, grid: Boolean, vm: MainViewModel, selected: Boolean, selecting: Boolean, toggle: () -> Unit) {
    val context = LocalContext.current
    var menu by remember { mutableStateOf(false) }
    var details by rememberSaveable(task.id) { mutableStateOf(false) }
    var remove by rememberSaveable(task.id) { mutableStateOf(false) }
    val ready = task.state == TaskState.COMPLETED
    val date = remember(task.createdAt) { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(task.createdAt)) }
    Card(modifier = Modifier.animateContentSize().combinedClickable(
        onClick = { if (selecting) toggle() else if (ready) vm.openLibraryFile(context, task) else details = true },
        onLongClickLabel = stringResource(R.string.ui_select_file), onLongClick = { toggle() }),
        colors = CardDefaults.cardColors(containerColor = Tile), shape = RoundedCornerShape(20.dp),
        border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) Cyan else if (ready) Accent.copy(alpha = .16f) else MaterialTheme.colorScheme.error.copy(alpha = .3f))) {
        val body: @Composable ColumnScope.() -> Unit = {
            Text(task.exportBaseName ?: task.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(ExportOrganization.platform("", task.url), color = Cyan, style = MaterialTheme.typography.labelMedium)
            Text(if (ready) size(task.bytesDownloaded) else stringResource(if (task.state == TaskState.CANCELLED) R.string.state_cancelled else R.string.state_failed), color = Muted, style = MaterialTheme.typography.bodySmall)
            Text(date, color = Muted, style = MaterialTheme.typography.bodySmall)
            if (task.error != null) Text(stringResource(R.string.library_warning), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
        }
        if (grid) Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                LibraryArtwork(task, Modifier.fillMaxWidth().height(168.dp))
                if (selecting) Checkbox(checked = selected, onCheckedChange = { toggle() }, modifier = Modifier.align(Alignment.TopEnd))
            }
            body()
        } else Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (selecting) Checkbox(checked = selected, onCheckedChange = { toggle() })
            LibraryArtwork(task, Modifier.size(88.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), content = body)
        }
        if (!selecting) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (ready) TextButton(onClick = { vm.openLibraryFile(context, task) }) { Text(stringResource(R.string.open)) }
            else TextButton(onClick = { if (task.localPath != null && task.state == TaskState.FAILED) vm.recoverExport(task) else vm.retry(task) }) {
                Text(stringResource(if (task.localPath != null && task.state == TaskState.FAILED) R.string.recover_export else R.string.retry))
            }
            Spacer(Modifier.weight(1f))
            Box {
                val menuLabel = stringResource(R.string.library_item_actions)
                TextButton(onClick = { menu = true }, modifier = Modifier.semantics { contentDescription = menuLabel }) { Text("•••") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (ready) DropdownMenuItem(text = { Text(stringResource(R.string.player_external)) }, onClick = { menu = false; vm.open(context, task) })
                    if (ready) DropdownMenuItem(text = { Text(stringResource(R.string.share)) }, onClick = { menu = false; vm.share(context, task) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.library_details)) }, onClick = { menu = false; details = true })
                    DropdownMenuItem(text = { Text(stringResource(R.string.remove_entry)) }, onClick = { menu = false; remove = true })
                }
            }
        }
    }
    if (details) AlertDialog(onDismissRequest = { details = false }, title = { Text(task.title) },
        text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(typeLabel(task)))
            Text(size(task.bytesDownloaded))
            Text(date)
            task.exportFolder?.let { Text(stringResource(R.string.export_subfolder, it)) }
            task.statusDetail?.let { Text(it) }
            task.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        } }, confirmButton = { TextButton(onClick = { details = false }) { Text(stringResource(R.string.close_preview)) } })
    if (remove) AlertDialog(onDismissRequest = { remove = false }, title = { Text(stringResource(R.string.remove_entry)) },
        text = { Text(stringResource(R.string.remove_entry_note)) },
        confirmButton = { TextButton(onClick = { remove = false; vm.removeEntry(task) }) { Text(stringResource(R.string.clear_history_confirm)) } },
        dismissButton = { TextButton(onClick = { remove = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable private fun LibraryArtwork(task: DownloadTask, modifier: Modifier) {
    val context = LocalContext.current
    var bitmap by remember(task.id, task.contentUri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    var duration by remember(task.id, task.contentUri) { mutableStateOf<Long?>(null) }
    LaunchedEffect(task.id, task.contentUri) {
        if (task.state == TaskState.COMPLETED) {
            bitmap = LocalMediaThumbnail.load(context, task)
            if (task.contentUri != null && (LibraryQuery.kind(task) == LibraryFilter.VIDEO || LibraryQuery.kind(task) == LibraryFilter.AUDIO)) {
                duration = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val reader = android.media.MediaMetadataRetriever()
                        try {
                            reader.setDataSource(context, android.net.Uri.parse(task.contentUri))
                            reader.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.div(1000)
                        } finally { reader.release() }
                    }.getOrNull()
                }
            }
        }
    }
    Box(modifier.clip(RoundedCornerShape(14.dp)).background(Accent.copy(alpha = .09f)), contentAlignment = Alignment.Center) {
        bitmap?.let { Image(it.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
            ?: Icon(painterResource(R.drawable.ic_library), contentDescription = null, tint = Accent, modifier = Modifier.size(30.dp))
        duration?.let { seconds ->
            Surface(modifier = Modifier.align(Alignment.TopStart).padding(6.dp), color = Color(0xDD11121B), shape = RoundedCornerShape(6.dp)) {
                Text("%d:%02d".format(seconds / 60, seconds % 60), modifier = Modifier.padding(6.dp), style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
        }
        Surface(modifier = Modifier.align(Alignment.BottomStart).padding(6.dp), color = Color(0xDD11121B), shape = RoundedCornerShape(6.dp)) {
            Text(stringResource(typeLabel(task)), modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp), style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

private fun filterLabel(filter: LibraryFilter) = when (filter) {
    LibraryFilter.ALL -> R.string.library_filter_all; LibraryFilter.VIDEO -> R.string.media_video
    LibraryFilter.GIF -> R.string.library_filter_gif; LibraryFilter.PHOTO -> R.string.media_photo
    LibraryFilter.AUDIO -> R.string.media_audio; LibraryFilter.ARCHIVE -> R.string.library_filter_zip
    LibraryFilter.ISSUES -> R.string.library_filter_issues
}
private fun typeLabel(task: DownloadTask) = if (LibraryQuery.kind(task) == LibraryFilter.ALL) R.string.unknown_type else filterLabel(LibraryQuery.kind(task))
private fun sortLabel(sort: LibrarySort) = when (sort) {
    LibrarySort.RECENT -> R.string.library_sort_recent; LibrarySort.OLDEST -> R.string.library_sort_oldest
    LibrarySort.TITLE -> R.string.library_sort_title; LibrarySort.SIZE -> R.string.library_sort_size
}
@Composable private fun size(bytes: Long): String = if (bytes <= 0) stringResource(R.string.unknown_size) else android.text.format.Formatter.formatShortFileSize(LocalContext.current, bytes)
