package fr.sonfire.downloader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.BatchState
import java.net.URI

@Composable fun BatchLinksDialog(state: BatchState, vm: MainViewModel) {
    val busy = state.analyzing || state.queueing
    val selected = state.links.filter { it.selected }
    val ready = selected.isNotEmpty() && selected.all { it.listing != null && it.error == null }
    Dialog(onDismissRequest = vm::closeBatch, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().safeDrawingPadding(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.batch_title), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = vm::closeBatch, enabled = !state.queueing) { Text(stringResource(R.string.close_preview)) }
                    }
                }
                item { Text(stringResource(R.string.batch_hint), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                item {
                    OutlinedTextField(value = state.input, onValueChange = vm::setBatchInput, enabled = !busy, minLines = 3, maxLines = 7,
                        modifier = Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.batch_input)) })
                }
                item { OutlinedButton(onClick = vm::prepareBatch, enabled = !busy && state.input.isNotBlank(), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.batch_prepare)) } }
                state.error?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
                state.notice?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.secondary) } }
                if (state.analyzing) item {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.batch_progress, state.current, state.total))
                    TextButton(onClick = vm::stopBatchAnalysis) { Text(stringResource(R.string.batch_stop)) }
                }
                items(state.links, key = { it.url }) { link ->
                    OutlinedCard(Modifier.fillMaxWidth()) {
                        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                            Checkbox(checked = link.selected, onCheckedChange = { vm.toggleBatch(link.url) }, enabled = !busy && !state.submitted)
                            Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                val uri = runCatching { URI(link.url) }.getOrNull()
                                Text(link.listing?.playlistTitle ?: link.listing?.items?.firstOrNull()?.title ?: uri?.host.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(uri?.let { "${it.host}${it.path.orEmpty()}" }.orEmpty(), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
                                link.listing?.let { listing -> Text(stringResource(if (listing.playlistTitle == null) R.string.batch_media_count else R.string.batch_playlist_count, listing.items.size), color = MaterialTheme.colorScheme.secondary) }
                                link.listing?.takeIf { it.skipped > 0 }?.let { Text(stringResource(R.string.playlist_skipped, it.skipped), style = MaterialTheme.typography.bodySmall) }
                                link.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                    }
                }
                if (state.links.isNotEmpty() && !state.submitted) item {
                    Button(onClick = vm::analyzeBatch, enabled = !busy && selected.isNotEmpty(), modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.batch_analyze, selected.size)) }
                    Text(stringResource(R.string.batch_selection_note), style = MaterialTheme.typography.bodySmall)
                    Button(onClick = vm::enqueueBatch, enabled = !busy && ready, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.batch_queue, selected.size)) }
                }
                if (state.queueing) item { LinearProgressIndicator(modifier = Modifier.fillMaxWidth()) }
            }
        }
    }
}
