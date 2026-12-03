package fr.sonfire.downloader.ui

import android.content.Intent
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.BuildConfig
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.*
import fr.sonfire.downloader.network.VpnStatus
import fr.sonfire.downloader.storage.DownloadPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private enum class SettingsPage { OVERVIEW, APPEARANCE, DOWNLOADS, GIF, STORAGE, SESSIONS, SESSION, NETWORK, MAINTENANCE }
private val SettingsSurface: Color @Composable get() = MaterialTheme.colorScheme.surface
private val SettingsMuted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
private val SettingsAccent: Color @Composable get() = MaterialTheme.colorScheme.primary
private val SettingsCyan: Color @Composable get() = MaterialTheme.colorScheme.secondary
private val SessionGreen: Color @Composable get() = if (LocalAppTheme.current == fr.sonfire.downloader.domain.AppTheme.LIGHT) Color(0xFF16743B) else Color(0xFF6BDB9A)

@Composable fun SettingsScreen(vm: MainViewModel) {
    var page by rememberSaveable { mutableStateOf(SettingsPage.OVERVIEW) }
    val context = LocalContext.current
    val preferences = vm.downloadSettings
    val concurrency by vm.concurrency.collectAsStateWithLifecycle()
    val width by preferences.gifWidth.collectAsStateWithLifecycle()
    val fps by preferences.gifFps.collectAsStateWithLifecycle()
    val organization by preferences.organization.collectAsStateWithLifecycle()
    val naming by preferences.naming.collectAsStateWithLifecycle()
    val destination by vm.destination.collectAsStateWithLifecycle()
    val sessions by vm.savedSessions.collectAsStateWithLifecycle()
    val platform by vm.sessionPlatform.collectAsStateWithLifecycle()
    val sessionInfo by vm.sessionInfo.collectAsStateWithLifecycle()
    val sessionStatus by vm.sessionStatus.collectAsStateWithLifecycle()
    val vpn by vm.vpnStatus.collectAsStateWithLifecycle()
    val torChecking by vm.torChecking.collectAsStateWithLifecycle()
    val torResult by vm.torResult.collectAsStateWithLifecycle()
    val storage by vm.storageSummary.collectAsStateWithLifecycle()
    val storageStatus by vm.storageStatus.collectAsStateWithLifecycle()
    val engineUpdating by vm.engineUpdating.collectAsStateWithLifecycle()
    val engineStatus by vm.engineStatus.collectAsStateWithLifecycle()
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    var removeSession by rememberSaveable { mutableStateOf(false) }
    var importTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var folderError by rememberSaveable { mutableStateOf(false) }
    var folderName by remember(destination) { mutableStateOf<String?>(null) }
    LaunchedEffect(page) { if (page == SettingsPage.OVERVIEW || page == SettingsPage.STORAGE) vm.refreshStorage() }
    LaunchedEffect(destination) {
        folderName = withContext(Dispatchers.IO) {
            destination?.let { raw -> runCatching {
                val tree = android.net.Uri.parse(raw)
                val document = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
                context.contentResolver.query(document, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) cursor.getString(0) else null
                }
            }.getOrNull() }
        }
    }
    val cookies = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val selected = importTarget?.let { runCatching { SessionPlatform.valueOf(it) }.getOrNull() }
        importTarget = null
        if (uri != null && selected != null) { vm.selectSessionPlatform(selected); vm.importSession(uri) }
    }
    val folder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val allowed = runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }.isSuccess
            folderError = !allowed
            if (allowed) vm.setDestinationTree(uri)
        }
    }
    val back = { page = if (page == SettingsPage.SESSION) SettingsPage.SESSIONS else SettingsPage.OVERVIEW }
    BackHandler(enabled = page != SettingsPage.OVERVIEW, onBack = back)
    key(page) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            if (page == SettingsPage.OVERVIEW) {
                Text(stringResource(R.string.settings_eyebrow), color = SettingsAccent, style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.settings_overview_note), color = SettingsMuted)
                val selectedTheme by preferences.theme.collectAsStateWithLifecycle()
                SettingsCategory(R.string.theme_title, stringResource(AppThemes.label(selectedTheme)), R.drawable.ic_settings) { page = SettingsPage.APPEARANCE }
                SettingsCategory(R.string.settings_downloads_page, stringResource(R.string.settings_concurrency_summary, concurrency), R.drawable.ic_download) { page = SettingsPage.DOWNLOADS }
                SettingsCategory(R.string.gif_quality_title, stringResource(R.string.gif_current_quality, width, fps), R.drawable.ic_library) { page = SettingsPage.GIF }
                SettingsCategory(R.string.settings_storage_page, if (destination == null) stringResource(R.string.settings_android_storage) else folderName ?: stringResource(R.string.settings_selected_destination), R.drawable.ic_library) { page = SettingsPage.STORAGE }
                SettingsCategory(R.string.session_title, stringResource(R.string.settings_sessions_summary, sessions.count { it.value }, SessionPlatform.entries.size), R.drawable.ic_home, saved = sessions.values.any { it }) { page = SettingsPage.SESSIONS }
                SettingsCategory(R.string.settings_network_page, stringResource(vpnLabel(vpn)), R.drawable.ic_settings) { page = SettingsPage.NETWORK }
                SettingsCategory(R.string.settings_maintenance_page, stringResource(R.string.settings_version_short, BuildConfig.VERSION_NAME), R.drawable.ic_settings) { page = SettingsPage.MAINTENANCE }
                Text(stringResource(R.string.settings_local_note), color = SettingsMuted, style = MaterialTheme.typography.bodySmall)
            } else {
                TextButton(onClick = back) { Text(stringResource(R.string.settings_back)) }
                Text(if (page == SettingsPage.SESSION) platform.label else stringResource(pageTitle(page)), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                when (page) {
                    SettingsPage.APPEARANCE -> ThemePicker(vm)
                    SettingsPage.DOWNLOADS -> {
                        SettingsPanel(R.string.parallel_downloads) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                (1..3).forEach { number -> FilterChip(selected = concurrency == number, onClick = { vm.setConcurrency(number) },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text(number.toString()) }) }
                            }
                            Hint(R.string.concurrency_note)
                        }
                        SettingsPanel(R.string.settings_download_behavior) { Hint(R.string.settings_download_behavior_note) }
                    }
                    SettingsPage.GIF -> {
                        SettingsPanel(R.string.gif_width_label) {
                            DownloadPreferences.WIDTHS.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { value -> FilterChip(selected = width == value, onClick = { preferences.setGifWidth(value) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text(stringResource(R.string.pixels_value, value)) }) }
                            } }
                        }
                        SettingsPanel(R.string.gif_fps_label) {
                            DownloadPreferences.FPS.chunked(2).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { value -> FilterChip(selected = fps == value, onClick = { preferences.setGifFps(value) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp), label = { Text(stringResource(R.string.fps_value, value)) }) }
                            } }
                        }
                        Hint(R.string.gif_size_note)
                        Hint(R.string.settings_future_tasks)
                    }
                    SettingsPage.STORAGE -> {
                        StorageManagement(vm, tasks)
                        SettingsPanel(R.string.settings_destination) {
                            Text(if (destination == null) stringResource(R.string.settings_android_storage) else folderName ?: stringResource(R.string.settings_selected_destination), color = SettingsCyan, style = MaterialTheme.typography.titleMedium)
                            Hint(R.string.storage_note)
                            Button(onClick = { folder.launch(null) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.choose_folder)) }
                            if (destination != null) TextButton(onClick = { vm.setDestinationTree(null); folderError = false }) { Text(stringResource(R.string.reset_folder)) }
                            if (folderError) Text(stringResource(R.string.settings_folder_permission_failed), color = MaterialTheme.colorScheme.error)
                        }
                        SettingsPanel(R.string.organization_title) {
                            Choice(stringResource(folderLabel(organization)), listOf(
                                stringResource(R.string.folder_flat) to { preferences.setOrganization(FolderOrganization.NONE) },
                                stringResource(R.string.folder_platform) to { preferences.setOrganization(FolderOrganization.PLATFORM) },
                                stringResource(R.string.folder_playlist) to { preferences.setOrganization(FolderOrganization.PLATFORM_PLAYLIST) }))
                            Text(stringResource(R.string.naming_title), color = SettingsMuted)
                            Choice(stringResource(nameLabel(naming)), listOf(
                                stringResource(R.string.naming_original) to { preferences.setNaming(FileNaming.TITLE) },
                                stringResource(R.string.naming_platform) to { preferences.setNaming(FileNaming.PLATFORM_TITLE) },
                                stringResource(R.string.naming_date) to { preferences.setNaming(FileNaming.DATE_TITLE) }))
                            Hint(R.string.settings_future_tasks)
                        }
                    }
                    SettingsPage.SESSIONS -> {
                        Hint(R.string.session_persistence_note)
                        SessionPlatform.entries.forEach { value ->
                            SettingsCategoryText(value.label, stringResource(if (sessions[value] == true) R.string.session_saved_short else R.string.session_none_short), R.drawable.ic_home, saved = sessions[value] == true) {
                                vm.selectSessionPlatform(value); page = SettingsPage.SESSION
                            }
                        }
                    }
                    SettingsPage.SESSION -> {
                        SettingsPanel(R.string.settings_session_status) {
                            Text(stringResource(if (sessions[platform] == true) R.string.session_available else R.string.session_absent), color = if (sessions[platform] == true) SessionGreen else SettingsMuted)
                            sessionInfo?.let { info ->
                                Text(stringResource(R.string.session_date, java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(info.importedAt))), style = MaterialTheme.typography.bodySmall)
                                Text(info.expiresAt?.let { timestamp -> stringResource(if (timestamp < System.currentTimeMillis()) R.string.session_expired_date else R.string.session_expiry_date, java.text.DateFormat.getDateInstance(java.text.DateFormat.SHORT).format(java.util.Date(timestamp))) }
                                    ?: stringResource(R.string.session_expiry_unknown), color = SettingsMuted, style = MaterialTheme.typography.bodySmall)
                            }
                            Button(onClick = { importTarget = platform.name; cookies.launch(arrayOf("text/*", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.session_import)) }
                            if (sessions[platform] == true) TextButton(onClick = { removeSession = true }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(stringResource(R.string.session_remove)) }
                            if (sessionStatus.isNotBlank()) Text(sessionStatus)
                        }
                        Explanation(R.string.session_howto, R.string.session_explanation)
                    }
                    SettingsPage.NETWORK -> {
                        SettingsPanel(R.string.settings_vpn_status) {
                            Text(stringResource(vpnLabel(vpn)), color = if (vpn == VpnStatus.DETECTED) SettingsCyan else SettingsMuted)
                            TextButton(onClick = { runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_VPN_SETTINGS)) } }) { Text(stringResource(R.string.open_vpn_settings)) }
                            Explanation(R.string.settings_vpn_details, R.string.vpn_limits)
                        }
                        SettingsPanel(R.string.tor_title) {
                            Button(onClick = vm::testTor, enabled = !torChecking, modifier = Modifier.fillMaxWidth()) {
                                Text(stringResource(if (torChecking) R.string.tor_testing else R.string.tor_test))
                            }
                            TextButton(onClick = {
                                val intent = context.packageManager.getLaunchIntentForPackage("org.torproject.android")
                                if (intent != null) runCatching { context.startActivity(intent) }
                                else android.widget.Toast.makeText(context, R.string.orbot_missing, android.widget.Toast.LENGTH_LONG).show()
                            }) { Text(stringResource(R.string.open_orbot)) }
                            torResult?.let { result ->
                                Text(stringResource(R.string.settings_last_tor_test), color = SettingsMuted, style = MaterialTheme.typography.labelMedium)
                                Text(stringResource(when (result) {
                                    fr.sonfire.downloader.network.TorCheck.CONFIRMED -> R.string.tor_confirmed
                                    fr.sonfire.downloader.network.TorCheck.NOT_TOR -> R.string.tor_not_confirmed
                                    fr.sonfire.downloader.network.TorCheck.UNAVAILABLE -> R.string.tor_unavailable
                                }), style = MaterialTheme.typography.bodySmall)
                            }
                            Explanation(R.string.settings_orbot_details, R.string.tor_note)
                        }
                        Explanation(R.string.settings_routing_details, R.string.network_note)
                    }
                    SettingsPage.MAINTENANCE -> {
                        SettingsPanel(R.string.settings_engine) {
                            Text(stringResource(if (fr.sonfire.downloader.media.YtDlpAvailability.isBundled()) R.string.engine_bundled else R.string.engine_unavailable), color = SettingsCyan)
                            Button(onClick = vm::updateEngine, enabled = !engineUpdating, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.update_engine)) }
                            if (engineUpdating) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            if (engineStatus.isNotBlank()) Text(engineStatus)
                        }
                        SettingsPanel(R.string.settings_workspace) {
                            storage?.let { summary ->
                                Text(stringResource(R.string.storage_free, android.text.format.Formatter.formatShortFileSize(context, summary.freeBytes)), color = SettingsCyan)
                                Text(stringResource(R.string.storage_temporary, android.text.format.Formatter.formatShortFileSize(context, summary.temporaryBytes)), color = SettingsMuted)
                            } ?: LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                            OutlinedButton(onClick = { page = SettingsPage.STORAGE }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.storage_management)) }
                            if (storageStatus.isNotBlank()) Text(storageStatus)
                            Hint(R.string.settings_workspace_note)
                        }
                        SettingsPanel(R.string.settings_application) {
                            Text(stringResource(R.string.settings_version_short, BuildConfig.VERSION_NAME), color = SettingsCyan)
                            TextButton(onClick = { runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)) } }) { Text(stringResource(R.string.settings_android_notifications)) }
                            Hint(R.string.settings_local_note)
                        }
                    }
                    else -> Unit
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (removeSession) AlertDialog(onDismissRequest = { removeSession = false }, title = { Text(stringResource(R.string.session_remove)) }, text = { Text(stringResource(R.string.settings_remove_session_note, platform.label)) },
        confirmButton = { TextButton(onClick = { removeSession = false; vm.clearSession() }) { Text(stringResource(R.string.clear_history_confirm)) } },
        dismissButton = { TextButton(onClick = { removeSession = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable private fun SettingsCategory(title: Int, summary: String, icon: Int, saved: Boolean = false, open: () -> Unit) = SettingsCategoryText(stringResource(title), summary, icon, saved, open)
@Composable private fun SettingsCategoryText(title: String, summary: String, icon: Int, saved: Boolean = false, open: () -> Unit) {
    val tint = if (saved) SessionGreen else SettingsAccent
    Card(onClick = open, colors = CardDefaults.cardColors(containerColor = if (saved) SessionGreen.copy(alpha = .08f) else SettingsSurface), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, tint.copy(alpha = if (saved) .45f else .14f))) {
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(color = tint.copy(alpha = .1f), shape = RoundedCornerShape(12.dp)) {
                Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.padding(12.dp).size(22.dp))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(summary, color = if (saved) SessionGreen else SettingsMuted, style = MaterialTheme.typography.bodySmall)
            }
            Text(if (saved) "✓" else "›", color = tint, style = MaterialTheme.typography.headlineSmall)
        }
    }
}
@Composable private fun SettingsPanel(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = SettingsSurface), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            content()
        }
    }
}
@Composable private fun Hint(text: Int) { Text(stringResource(text), color = SettingsMuted, style = MaterialTheme.typography.bodySmall) }
@Composable private fun Explanation(title: Int, text: Int) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) { Text(stringResource(if (expanded) R.string.hide_details else title)) }
    if (expanded) Hint(text)
}
@Composable private fun Choice(value: String, values: List<Pair<String, () -> Unit>>) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) { Text(value) }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { (label, choose) -> DropdownMenuItem(text = { Text(label) }, onClick = { choose(); expanded = false }) }
        }
    }
}
private fun pageTitle(page: SettingsPage) = when (page) {
    SettingsPage.APPEARANCE -> R.string.theme_title
    SettingsPage.DOWNLOADS -> R.string.settings_downloads_page; SettingsPage.GIF -> R.string.gif_quality_title
    SettingsPage.STORAGE -> R.string.settings_storage_page; SettingsPage.SESSIONS -> R.string.session_title
    SettingsPage.NETWORK -> R.string.settings_network_page; SettingsPage.MAINTENANCE -> R.string.settings_maintenance_page
    else -> R.string.settings
}
private fun vpnLabel(vpn: VpnStatus) = when (vpn) {
    VpnStatus.DETECTED -> R.string.vpn_detected; VpnStatus.NOT_DETECTED -> R.string.vpn_not_detected
    VpnStatus.UNAVAILABLE -> R.string.vpn_unavailable
}
private fun folderLabel(value: FolderOrganization) = when (value) {
    FolderOrganization.NONE -> R.string.folder_flat; FolderOrganization.PLATFORM -> R.string.folder_platform; FolderOrganization.PLATFORM_PLAYLIST -> R.string.folder_playlist
}
private fun nameLabel(value: FileNaming) = when (value) {
    FileNaming.TITLE -> R.string.naming_original; FileNaming.PLATFORM_TITLE -> R.string.naming_platform; FileNaming.DATE_TITLE -> R.string.naming_date
}
