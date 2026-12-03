package fr.sonfire.downloader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import fr.sonfire.downloader.domain.AppTheme
import fr.sonfire.downloader.ui.AppThemes
import org.junit.Assert.*
import org.junit.Test
import kotlin.math.pow

class AppThemeTest {
    @Test fun oldOrInvalidPreferenceFallsBackToOriginalTheme() {
        assertEquals(AppTheme.SONFIRE, AppTheme.restore(null))
        assertEquals(AppTheme.SONFIRE, AppTheme.restore("unknown"))
    }
    @Test fun everyThemeHasAStableRestorableName() {
        AppTheme.entries.forEach { assertEquals(it, AppTheme.restore(it.name)) }
    }
    @Test fun amoledUsesTrueBlackBackground() {
        assertEquals(Color.Black, AppThemes.scheme(AppTheme.AMOLED).background)
    }
    @Test fun everyThemeHasReadableForegrounds() {
        AppTheme.entries.forEach { theme ->
            val scheme = AppThemes.scheme(theme)
            val pairs = listOf(scheme.onBackground to scheme.background, scheme.onSurface to scheme.surface,
                scheme.onSurfaceVariant to scheme.surface, scheme.primary to scheme.surface,
                scheme.secondary to scheme.surface, scheme.onPrimary to scheme.primary,
                scheme.onSecondary to scheme.secondary, scheme.onPrimaryContainer to scheme.primaryContainer,
                scheme.error to scheme.surface, scheme.onError to scheme.error)
            pairs.forEachIndexed { index, (text, background) ->
                assertTrue("$theme contrast pair $index", contrast(text, background) >= 4.5)
            }
        }
    }
    @Test fun minimumWallpaperVeilPreservesUnboxedTextContrast() {
        AppTheme.entries.forEach { theme ->
            val scheme = AppThemes.scheme(theme)
            for (photo in listOf(Color.Black, Color.White)) {
                val backdrop = scheme.background.copy(alpha = fr.sonfire.downloader.domain.WallpaperPolicy.veil(0) / 100f).compositeOver(photo)
                for (text in listOf(scheme.onBackground, scheme.onSurfaceVariant, scheme.primary, scheme.secondary)) {
                    assertTrue("$theme wallpaper text contrast", contrast(text, backdrop) >= 4.5)
                }
            }
        }
    }
    private fun contrast(a: Color, b: Color): Double {
        fun luminance(c: Color): Double {
            fun linear(value: Float) = if (value <= .04045f) value / 12.92 else ((value + .055) / 1.055).pow(2.4)
            return .2126 * linear(c.red) + .7152 * linear(c.green) + .0722 * linear(c.blue)
        }
        val x = luminance(a); val y = luminance(b)
        return (maxOf(x, y) + .05) / (minOf(x, y) + .05)
    }
}
