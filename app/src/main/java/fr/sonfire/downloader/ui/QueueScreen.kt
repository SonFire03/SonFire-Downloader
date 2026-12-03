package fr.sonfire.downloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.*

private val QueueSurface: Color @Composable get() = MaterialTheme.colorScheme.surface
private val QueueMuted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val QueueAccent: Color @Composable get() = MaterialTheme.colorScheme.primary
private val QueueCyan: Color @Composable get() = MaterialTheme.colorScheme.secondary

@Composable fun QueueScreen(tasks: List<DownloadTask>, vm: MainViewModel) {
    val limit by vm.concurrency.collectAsStateWithLifecycle()
    val active = tasks.filter { it.state in QueueOrder.activeStates }.sortedBy { it.createdAt }
    val waiting = QueueOrder.pending(tasks)
    val failed = QueueOrder.failures(tasks)
    val retryable = failed.count { it.localPath == null }
    var cancelWaiting by rememberSaveable { mutableStateOf(false) }
    var retryFailed by rememberSaveable { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text(stringResource(R.string.queue_eyebrow), color = QueueAccent, style = MaterialTheme.typography.labelLarge)
            Text(stringResource(R.string.queue), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
        }
        item {
            Surface(color = QueueAccent.copy(alpha = .1f), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.queue_counts, active.size, waiting.size), color = QueueCyan, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(stringResource(R.string.queue_slots, (limit - active.size).coerceAtLeast(0), limit), color = QueueMuted)
                    if (active.isNotEmpty() || waiting.isNotEmpty()) {
                        val summary = fr.sonfire.downloader.download.QueueProgress.from(active + waiting)
                        if (summary.fraction != null) {
                            LinearProgressIndicator(progress = { summary.fraction }, modifier = Modifier.fillMaxWidth())
                            Text(stringResource(R.string.queue_volume, queueBytes(summary.bytes), queueBytes(summary.total!!)), color = QueueMuted, style = MaterialTheme.typography.bodySmall)
                        } else Text(stringResource(R.string.queue_unknown), color = QueueMuted, style = MaterialTheme.typography.bodySmall)
                    } else Text(stringResource(R.string.queue_idle_note), color = QueueMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { QueueHeading(R.string.queue_active_section, active.size) }
        if (active.isEmpty()) item { QueueEmpty(R.string.queue_no_active) }
        items(active, key = { "active-${it.id}" }) { task ->
            QueueTask(task) {
                Text(stringResource(stageLabel(task.stage)), color = QueueCyan, style = MaterialTheme.typography.titleSmall)
                task.statusDetail?.let { Text(it, color = QueueMuted, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
                val downloading = task.stage == TransferStage.DOWNLOADING || (task.stage == null && task.state == TaskState.DOWNLOADING)
                if (downloading && task.progress != null) {
                    LinearProgressIndicator(progress = { task.progress / 100f }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.queue_percent, task.progress), color = QueueCyan)
                } else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (downloading) {
                    Text(stringResource(if (task.archivePlan != null || task.mimeType == "application/x-sonfire-ytdlp") R.string.current_stream_volume else R.string.queue_transferred,
                        "${queueBytes(task.bytesDownloaded)}${task.totalBytes?.let { " / ${queueBytes(it)}" }.orEmpty()}"), color = QueueMuted, style = MaterialTheme.typography.bodySmall)
                    task.speedBytesPerSecond?.let { Text(stringResource(R.string.transfer_speed, queueBytes(it)), color = QueueCyan) }
                    task.etaSeconds?.let { Text(stringResource(R.string.transfer_eta, it / 60, it % 60), color = QueueMuted, style = MaterialTheme.typography.bodySmall) }
                }
                OutlinedButton(onClick = { vm.cancel(task.id) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
        item {
            QueueHeading(R.string.queue_waiting_section, waiting.size)
            if (waiting.isNotEmpty()) {
                Text(stringResource(R.string.queue_order_note), color = QueueMuted, style = MaterialTheme.typography.bodySmall)
                if (active.isEmpty()) OutlinedButton(onClick = vm::startWaiting, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.queue_start)) }
                TextButton(onClick = { cancelWaiting = true }) { Text(stringResource(R.string.queue_cancel_waiting)) }
            }
        }
        if (waiting.isEmpty()) item { QueueEmpty(R.string.queue_no_waiting) }
        items(waiting, key = { "waiting-${it.id}" }) { task ->
            val index = waiting.indexOfFirst { it.id == task.id }
            QueueTask(task) {
                Text(stringResource(R.string.queue_position, index + 1), color = QueueAccent, style = MaterialTheme.typography.labelLarge)
                Row(Modifier.fillMaxWidth()) {
                    TextButton(onClick = { vm.movePending(task.id, -1) }, enabled = index > 0, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.queue_move_up)) }
                    TextButton(onClick = { vm.movePending(task.id, 1) }, enabled = index < waiting.lastIndex, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.queue_move_down)) }
                    TextButton(onClick = { vm.cancel(task.id) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.cancel), color = MaterialTheme.colorScheme.error) }
                }
            }
        }
        item {
            QueueHeading(R.string.queue_failed_section, failed.size)
            if (retryable > 0) TextButton(onClick = { retryFailed = true }) { Text(stringResource(R.string.queue_retry_all, retryable)) }
            if (failed.any { it.localPath != null }) Text(stringResource(R.string.queue_recover_note), color = QueueMuted, style = MaterialTheme.typography.bodySmall)
        }
        if (failed.isEmpty()) item { QueueEmpty(R.string.queue_no_failed) }
        items(failed, key = { "failed-${it.id}" }) { task ->
            QueueTask(task) {
                task.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Button(onClick = { if (task.localPath != null) vm.recoverExport(task) else vm.retry(task) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(if (task.localPath != null) R.string.recover_export else R.string.retry))
                }
            }
        }
    }
    if (cancelWaiting) AlertDialog(onDismissRequest = { cancelWaiting = false }, title = { Text(stringResource(R.string.queue_cancel_waiting)) },
        text = { Text(stringResource(R.string.queue_cancel_waiting_note)) },
        confirmButton = { TextButton(onClick = { cancelWaiting = false; vm.cancelWaiting() }) { Text(stringResource(R.string.queue_confirm_cancel)) } },
        dismissButton = { TextButton(onClick = { cancelWaiting = false }) { Text(stringResource(R.string.close_preview)) } })
    if (retryFailed) AlertDialog(onDismissRequest = { retryFailed = false }, title = { Text(stringResource(R.string.queue_retry_all, retryable)) },
        text = { Text(stringResource(R.string.queue_retry_note)) },
        confirmButton = { TextButton(onClick = { retryFailed = false; vm.retryFailed() }) { Text(stringResource(R.string.retry)) } },
        dismissButton = { TextButton(onClick = { retryFailed = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable private fun QueueTask(task: DownloadTask, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = QueueSurface), shape = RoundedCornerShape(20.dp), border = BorderStroke(1.dp, QueueAccent.copy(alpha = .15f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(ExportOrganization.platform("", task.url), color = QueueAccent, style = MaterialTheme.typography.labelLarge)
            Text(task.title, fontWeight = FontWeight.SemiBold, maxLines = 3, overflow = TextOverflow.Ellipsis)
            content()
        }
    }
}
@Composable private fun QueueHeading(label: Int, count: Int) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(count.toString(), modifier = Modifier.background(QueueAccent.copy(alpha = .1f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp), color = QueueAccent)
    }
}
@Composable private fun QueueEmpty(label: Int) { Text(stringResource(label), color = QueueMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp)) }
@Composable private fun queueBytes(value: Long): String = android.text.format.Formatter.formatShortFileSize(androidx.compose.ui.platform.LocalContext.current, value)
private fun stageLabel(stage: TransferStage?) = when (stage) {
    TransferStage.DOWNLOADING -> R.string.state_downloading
    TransferStage.MERGING -> R.string.queue_stage_merge
    TransferStage.ARCHIVING -> R.string.queue_stage_zip
    TransferStage.GIF -> R.string.gif_converting
    TransferStage.EXPORTING -> R.string.queue_stage_export
    else -> R.string.queue_stage_prepare
}
