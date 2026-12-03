package fr.sonfire.downloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.clip
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.domain.DownloadTask
import fr.sonfire.downloader.domain.TaskState
import fr.sonfire.downloader.media.YtDlpAvailability

class MainActivity : ComponentActivity() {
    companion object { const val ACTION_PASTE_LINK = "fr.sonfire.downloader.PASTE_LINK" }
    private val vm by viewModels<MainViewModel>()
    private val permission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null || intent?.action == ACTION_PASTE_LINK) consumeShare(intent)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        setContent {
            val theme by vm.downloadSettings.theme.collectAsStateWithLifecycle()
            fr.sonfire.downloader.ui.AppThemeStyle(theme) { SonFireApp(vm) }
        }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); consumeShare(intent) }
    private fun consumeShare(intent: Intent?) {
        if (intent?.action == ACTION_PASTE_LINK) {
            vm.requestClipboardPaste()
            intent.action = null
        } else if (intent?.action == Intent.ACTION_SEND) {
            vm.acceptSharedText(intent.getStringExtra(Intent.EXTRA_TEXT))
            intent.action = null
        }
    }
}

private val Ink: Color @Composable get() = MaterialTheme.colorScheme.background
private val Purple: Color @Composable get() = MaterialTheme.colorScheme.primary
private val Muted: Color @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant

private enum class Tab(val label: Int) { HOME(R.string.home), QUEUE(R.string.queue), LIBRARY(R.string.library), SETTINGS(R.string.settings) }

@Composable private fun SonFireApp(vm: MainViewModel) {
    var tab by rememberSaveable { mutableStateOf(Tab.HOME) }
    val tasks by vm.tasks.collectAsStateWithLifecycle()
    val wallpaper by vm.wallpaper.collectAsStateWithLifecycle()
    val wallpaperVeil by vm.wallpaperVeil.collectAsStateWithLifecycle()
    val sharedRequests by vm.sharedRequests.collectAsStateWithLifecycle()
    val libraryPlayback by vm.libraryPlayback.collectAsStateWithLifecycle()
    libraryPlayback?.let { fr.sonfire.downloader.ui.LibraryPlayerDialog(it, vm) }
    val batch by vm.batch.collectAsStateWithLifecycle()
    batch?.let { fr.sonfire.downloader.ui.BatchLinksDialog(it, vm) }
    val playback by vm.playback.collectAsStateWithLifecycle()
    playback?.let { fr.sonfire.downloader.ui.PlaybackDialog(it, vm::closePreview) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event -> if (event == androidx.lifecycle.Lifecycle.Event.ON_STOP) vm.closePreview() }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer); vm.closePreview() }
    }
    LaunchedEffect(sharedRequests) { if (sharedRequests > 0) tab = Tab.HOME }
    Scaffold(
        containerColor = Ink,
        bottomBar = {
            NavigationBar(containerColor = Ink, tonalElevation = 0.dp) {
                Tab.entries.forEach { item -> NavigationBarItem(selected = tab == item, onClick = { tab = item }, icon = {
                    fr.sonfire.downloader.ui.SonFireNavIcon(item.name, tab == item, LocalContentColor.current)
                }, label = { Text(stringResource(item.label), maxLines = 1) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Purple, selectedTextColor = Purple, indicatorColor = Purple.copy(alpha = .14f), unselectedIconColor = Muted, unselectedTextColor = Muted)) }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding).fillMaxSize().background(Brush.verticalGradient(listOf(if (Ink == Color.Black) Ink else androidx.compose.ui.graphics.lerp(Ink, Purple, .06f), Ink, Ink)))) {
            wallpaper?.let { bitmap ->
                Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Ink.copy(alpha = wallpaperVeil / 100f)))
            }
            when (tab) {
                Tab.HOME -> fr.sonfire.downloader.ui.HomeScreen(vm, tasks, openQueue = { tab = Tab.QUEUE }, openLibrary = { tab = Tab.LIBRARY })
                Tab.QUEUE -> fr.sonfire.downloader.ui.QueueScreen(tasks, vm)
                Tab.LIBRARY -> fr.sonfire.downloader.ui.LibraryScreen(tasks, vm)
                Tab.SETTINGS -> fr.sonfire.downloader.ui.SettingsScreen(vm)
            }
        }
    }
}

