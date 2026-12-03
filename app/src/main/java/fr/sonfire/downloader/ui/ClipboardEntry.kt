package fr.sonfire.downloader.ui

import android.content.ClipboardManager
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.ClipboardLinks
import java.net.URI

@Composable fun ClipboardEntry(vm: MainViewModel, analyzing: Boolean, input: String) {
    val context = LocalContext.current
    val pending by vm.clipboardRequested.collectAsStateWithLifecycle()
    val focused = LocalWindowInfo.current.isWindowFocused
    val owner = LocalLifecycleOwner.current
    val lifecycle by owner.lifecycle.currentStateFlow.collectAsState()
    // Intentionally not saveable: clipboard contents never go into a Bundle or disk.
    var links by remember { mutableStateOf<List<String>>(emptyList()) }
    var message by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(pending, focused, lifecycle) {
        if (!lifecycle.isAtLeast(Lifecycle.State.STARTED)) { links = emptyList(); message = null }
        if (!pending || !focused || !lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return@LaunchedEffect
        vm.consumeClipboardRequest()
        links = emptyList()
        message = null
        val manager = context.getSystemService(ClipboardManager::class.java)
        try {
            val description = manager.primaryClipDescription
            when {
                description == null -> message = R.string.home_clipboard_empty
                description.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true -> message = R.string.clipboard_sensitive
                !description.hasMimeType("text/*") -> message = R.string.clipboard_no_links
                else -> {
                    // Do not coerce URI/Intent clips: that could read a provider or launch work.
                    val clip = manager.primaryClip
                    val sensitive = clip?.description?.extras?.getBoolean("android.content.extra.IS_SENSITIVE", false) == true
                    val text = if (sensitive) null else clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text
                    if (sensitive) message = R.string.clipboard_sensitive
                    else if (text.isNullOrBlank()) message = R.string.home_clipboard_empty
                    else if (text.length > ClipboardLinks.MAX_TEXT_LENGTH) message = R.string.clipboard_too_large
                    else try { links = ClipboardLinks.parse(text.toString()) }
                    catch (error: IllegalArgumentException) {
                        message = when (error.message) {
                            "CLIPBOARD_TOO_LARGE" -> R.string.clipboard_too_large
                            "CLIPBOARD_TOO_MANY_LINKS" -> R.string.clipboard_too_many
                            else -> R.string.clipboard_no_links
                        }
                    }
                }
            }
        } catch (_: Exception) { message = R.string.clipboard_unavailable }
    }
    message?.let { Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary) }
    if (links.isNotEmpty()) Surface(color = MaterialTheme.colorScheme.primary.copy(alpha = .1f), shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.clipboard_found, links.size), style = MaterialTheme.typography.titleSmall)
            // Host only: query strings, paths, credentials and copied descriptions are not previewed.
            Text(links.mapNotNull { runCatching { URI(it).host }.getOrNull() }.distinct().joinToString(" · "), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(stringResource(R.string.clipboard_no_auto), style = MaterialTheme.typography.bodySmall)
            Row(Modifier.fillMaxWidth()) {
                TextButton(onClick = {
                    if (links.size == 1) vm.setInput(links.first())
                    else { vm.openBatch(links.joinToString("\n")); vm.prepareBatch() }
                    links = emptyList()
                }, enabled = !analyzing, modifier = Modifier.weight(1f)) {
                    Text(stringResource(if (links.size > 1) R.string.clipboard_use_many else if (input.isNotBlank()) R.string.clipboard_replace else R.string.clipboard_use))
                }
                TextButton(onClick = { links = emptyList(); message = null }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.clipboard_ignore)) }
            }
        }
    }
}
