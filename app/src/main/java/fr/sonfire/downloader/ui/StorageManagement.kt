package fr.sonfire.downloader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.storage.StorageMaintenance

@Composable fun StorageManagement(vm: MainViewModel, tasks: List<DownloadTask>) {
    val context = LocalContext.current
    val summary by vm.storageSummary.collectAsStateWithLifecycle()
    val files by vm.storageFiles.collectAsStateWithLifecycle()
    val loading by vm.storageLoading.collectAsStateWithLifecycle()
    val operating by vm.storageOperating.collectAsStateWithLifecycle()
    val status by vm.storageStatus.collectAsStateWithLifecycle()
    var cleaning by rememberSaveable { mutableStateOf(false) }
    var history by rememberSaveable { mutableStateOf(false) }
    var managing by rememberSaveable { mutableStateOf(false) }
    var deletingId by rememberSaveable { mutableStateOf<String?>(null) }
    var forgettingId by rememberSaveable { mutableStateOf<String?>(null) }
    val forgetting = files.firstOrNull { it.task.id == forgettingId }
    val deleting = files.firstOrNull { it.task.id == deletingId }
    val active = tasks.any { it.state in StorageMaintenance.activeStates }
    val knownBytes = files.sumOf { it.bytes ?: 0 }
    fun size(value: Long) = android.text.format.Formatter.formatShortFileSize(context, value)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary.copy(alpha = .08f))) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.storage_management), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.storage_scope), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            summary?.let {
                Metric(stringResource(R.string.storage_device_free), size(it.freeBytes))
                Text(stringResource(R.string.storage_free_note), style = MaterialTheme.typography.bodySmall)
                Metric(stringResource(R.string.storage_exported, files.size), size(knownBytes))
                val unknown = files.count { it.accessible && it.bytes == null }
                val unavailable = files.count { !it.accessible }
                if (unknown > 0) Text(stringResource(R.string.storage_unknown_count, unknown), style = MaterialTheme.typography.bodySmall)
                if (unavailable > 0) Text(stringResource(R.string.storage_unavailable_count, unavailable), style = MaterialTheme.typography.bodySmall)
                Metric(stringResource(R.string.storage_work_files), size(it.temporaryBytes))
                Metric(stringResource(R.string.storage_preview_cache), size(it.previewBytes))
                Metric(stringResource(R.string.storage_reclaimable), size(it.reclaimableBytes))
            }
            OutlinedButton(onClick = vm::refreshStorage, enabled = !loading && !operating, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.storage_refresh)) }
            Button(onClick = { managing = true }, enabled = files.isNotEmpty() && !operating, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.storage_manage_files)) }
            OutlinedButton(onClick = { cleaning = true }, enabled = !active && !operating && !loading && (summary?.reclaimableBytes ?: 0) > 0, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.storage_clean_unused)) }
            Text(stringResource(if (active) R.string.storage_active_note else R.string.storage_cleanup_policy), style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { history = true }, enabled = !operating && tasks.any { it.state !in StorageMaintenance.activeStates }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.storage_history_only)) }
            Text(stringResource(R.string.storage_history_scope), style = MaterialTheme.typography.bodySmall)
            if (operating) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.secondary)
        }
    }
    if (managing) AlertDialog(onDismissRequest = { if (!operating) managing = false },
        title = { Text(stringResource(R.string.storage_manage_files)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.storage_largest_first), style = MaterialTheme.typography.bodySmall)
                if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.secondary)
                if (operating) LinearProgressIndicator(Modifier.fillMaxWidth())
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 400.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(files, key = { it.task.id }) { entry ->
                        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(entry.displayName ?: entry.task.exportBaseName ?: entry.task.title, style = MaterialTheme.typography.titleSmall)
                            Text(if (!entry.accessible) stringResource(R.string.storage_file_unavailable) else entry.bytes?.let(::size) ?: stringResource(R.string.unknown_size), style = MaterialTheme.typography.bodySmall)
                            Row(Modifier.fillMaxWidth()) {
                                TextButton(onClick = { deletingId = entry.task.id }, enabled = !operating && entry.accessible, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.storage_delete_file)) }
                                TextButton(onClick = { forgettingId = entry.task.id }, enabled = !operating, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.storage_forget_file)) }
                            }
                        }
                    }
                }
            }
        }, confirmButton = { TextButton(onClick = { managing = false }, enabled = !operating) { Text(stringResource(R.string.close_preview)) } })
    if (forgetting != null) AlertDialog(onDismissRequest = { forgettingId = null },
        title = { Text(stringResource(R.string.storage_forget_file)) },
        text = { Text(stringResource(R.string.storage_forget_confirm, forgetting.displayName ?: forgetting.task.title)) },
        confirmButton = { TextButton(onClick = { forgettingId = null; vm.forgetManagedDownload(forgetting.task.id) }, enabled = !operating) { Text(stringResource(R.string.storage_forget_file)) } },
        dismissButton = { TextButton(onClick = { forgettingId = null }) { Text(stringResource(R.string.cancel)) } })
    if (deleting != null) AlertDialog(onDismissRequest = { deletingId = null },
        title = { Text(stringResource(R.string.storage_delete_file)) },
        text = { Text(stringResource(R.string.storage_delete_confirm, deleting.displayName ?: deleting.task.exportBaseName ?: deleting.task.title)) },
        confirmButton = { TextButton(onClick = { deletingId = null; vm.deleteManagedDownload(deleting.task.id) }, enabled = !operating) { Text(stringResource(R.string.storage_delete_file)) } },
        dismissButton = { TextButton(onClick = { deletingId = null }) { Text(stringResource(R.string.cancel)) } })
    if (cleaning) AlertDialog(onDismissRequest = { cleaning = false }, title = { Text(stringResource(R.string.storage_clean_unused)) },
        text = { Text(stringResource(R.string.storage_cleanup_policy)) },
        confirmButton = { TextButton(onClick = { cleaning = false; vm.cleanTemporary() }, enabled = !active && !operating) { Text(stringResource(R.string.clear_history_confirm)) } },
        dismissButton = { TextButton(onClick = { cleaning = false }) { Text(stringResource(R.string.cancel)) } })
    if (history) AlertDialog(onDismissRequest = { history = false }, title = { Text(stringResource(R.string.storage_history_only)) },
        text = { Text(stringResource(R.string.storage_history_scope)) },
        confirmButton = { TextButton(onClick = { history = false; vm.clearHistory() }, enabled = !operating) { Text(stringResource(R.string.clear_history_confirm)) } },
        dismissButton = { TextButton(onClick = { history = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable private fun Metric(label: String, value: String) {
    Column(Modifier.fillMaxWidth()) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
