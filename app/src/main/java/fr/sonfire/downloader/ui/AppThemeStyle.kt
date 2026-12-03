package fr.sonfire.downloader.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.sonfire.downloader.MainViewModel
import fr.sonfire.downloader.R
import fr.sonfire.downloader.domain.AppTheme

val LocalAppTheme = staticCompositionLocalOf { AppTheme.SONFIRE }

object AppThemes {
    fun scheme(theme: AppTheme): ColorScheme {
        if (theme == AppTheme.LIGHT) return lightColorScheme(
            primary = Color(0xFF4B36AA), onPrimary = Color.White, primaryContainer = Color(0xFFE9E0FF), onPrimaryContainer = Color(0xFF251057),
            secondary = Color(0xFF00564F), onSecondary = Color.White, secondaryContainer = Color(0xFFB3F0E7), onSecondaryContainer = Color(0xFF003832),
            background = Color(0xFFF7F7FC), onBackground = Color(0xFF191A24), surface = Color.White, onSurface = Color(0xFF191A24),
            surfaceVariant = Color(0xFFEAEAF3), onSurfaceVariant = Color(0xFF484A59), outline = Color(0xFF747685),
            surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFF1F0F9), surfaceContainer = Color(0xFFECEBF5),
            surfaceContainerHigh = Color(0xFFE6E5EF), surfaceContainerHighest = Color(0xFFE0DFEA))
        val values = when (theme) {
            AppTheme.AMOLED -> listOf(0xFF000000, 0xFF101014, 0xFFC5B0FF, 0xFF85EAD8)
            AppTheme.OCEAN -> listOf(0xFF080F1B, 0xFF111F31, 0xFF8CCAFF, 0xFF90E4EC)
            AppTheme.EMERALD -> listOf(0xFF08130F, 0xFF14241E, 0xFF87DFB0, 0xFFABDDE9)
            AppTheme.EMBER -> listOf(0xFF170E0B, 0xFF2A1C17, 0xFFFFBD91, 0xFFFFDC9D)
            AppTheme.ROSE -> listOf(0xFF170D18, 0xFF291C2C, 0xFFF0B0DC, 0xFFC5BCFF)
            else -> listOf(0xFF0D0E14, 0xFF191B26, 0xFFB4A0FF, 0xFF7CE4D8)
        }
        val (background, surface, accent, secondary) = values.map { Color(it) }
        return darkColorScheme(
            primary = accent, onPrimary = Color(0xFF14121C), primaryContainer = lerp(surface, accent, .18f), onPrimaryContainer = Color(0xFFF2F0FA),
            secondary = secondary, onSecondary = Color(0xFF101A19), secondaryContainer = lerp(surface, secondary, .16f), onSecondaryContainer = Color(0xFFF0F7F5),
            background = background, onBackground = Color(0xFFF0EEF6), surface = surface, onSurface = Color(0xFFF0EEF6),
            surfaceVariant = lerp(surface, Color.White, .07f), onSurfaceVariant = Color(0xFFBCBCCA), outline = Color(0xFF848491),
            error = Color(0xFFFF8791), onError = Color(0xFF35000D), errorContainer = Color(0xFF4D1426), onErrorContainer = Color(0xFFFFDADF),
            surfaceContainerLowest = background, surfaceContainerLow = surface, surfaceContainer = lerp(surface, Color.White, .02f),
            surfaceContainerHigh = lerp(surface, Color.White, .05f), surfaceContainerHighest = lerp(surface, Color.White, .08f))
    }
    fun label(theme: AppTheme) = when (theme) {
        AppTheme.SONFIRE -> R.string.theme_sonfire; AppTheme.AMOLED -> R.string.theme_amoled
        AppTheme.OCEAN -> R.string.theme_ocean; AppTheme.EMERALD -> R.string.theme_emerald
        AppTheme.EMBER -> R.string.theme_ember; AppTheme.ROSE -> R.string.theme_rose; AppTheme.LIGHT -> R.string.theme_light
    }
}

@Suppress("DEPRECATION")
@Composable fun AppThemeStyle(theme: AppTheme, content: @Composable () -> Unit) {
    val colors = AppThemes.scheme(theme)
    val view = LocalView.current
    SideEffect {
        val window = view.context.themeActivity()?.window
        if (window != null && !view.isInEditMode) {
            window.statusBarColor = colors.background.toArgb()
            window.navigationBarColor = colors.background.toArgb()
            window.decorView.setBackgroundColor(colors.background.toArgb())
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = theme == AppTheme.LIGHT
                isAppearanceLightNavigationBars = theme == AppTheme.LIGHT
            }
        }
    }
    CompositionLocalProvider(LocalAppTheme provides theme) {
        MaterialTheme(colorScheme = colors, shapes = Shapes(
            extraSmall = RoundedCornerShape(8.dp), small = RoundedCornerShape(12.dp), medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(20.dp), extraLarge = RoundedCornerShape(24.dp)), content = content)
    }
}

@Composable fun ThemePicker(vm: MainViewModel) {
    val selectedTheme by vm.downloadSettings.theme.collectAsStateWithLifecycle()
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        WallpaperSettings(vm)
        Text(stringResource(R.string.theme_note), color = MaterialTheme.colorScheme.onSurfaceVariant)
        AppTheme.entries.forEach { theme ->
            val palette = AppThemes.scheme(theme)
            val chosen = selectedTheme == theme
            OutlinedCard(onClick = { vm.downloadSettings.setTheme(theme) }, modifier = Modifier.fillMaxWidth().semantics { selected = chosen; role = Role.RadioButton },
                border = BorderStroke(if (chosen) 2.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = .45f)),
                colors = CardDefaults.outlinedCardColors(containerColor = palette.background)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(36.dp).background(palette.primary, RoundedCornerShape(10.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(AppThemes.label(theme)), color = palette.onBackground, style = MaterialTheme.typography.titleMedium)
                        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(palette.surface, palette.primary, palette.secondary).forEach { color -> Box(Modifier.size(width = 30.dp, height = 8.dp).background(color, RoundedCornerShape(4.dp))) }
                        }
                    }
                    if (chosen) Text(stringResource(R.string.theme_selected), color = palette.primary, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

private fun Context.themeActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.themeActivity()
    else -> null
}
