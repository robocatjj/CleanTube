package com.cleantube.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

enum class AppThemeMode(val key: String, val label: String) {
    CREAM("cream", "Кремовая"),
    LIGHT("light", "Светлая"),
    DARK("dark", "Тёмная");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: CREAM
    }
}

@Immutable
data class CleanTubeColors(
    val bg: Color,
    val bar: Color,
    val card: Color,
    val border: Color,
    val pillActive: Color,
    val inkPrimary: Color,
    val inkSecondary: Color,
    val accent: Color,
    val onAccent: Color,
    val playerDark: Color,
    val isDark: Boolean,
    val barColorInt: Int,
    val playerBarColorInt: Int
)

val CreamPalette = CleanTubeColors(
    bg = Color(0xFFFFE1D5),
    bar = Color(0xFFF3CEBD),
    card = Color(0xFFF6D4C4),
    border = Color(0xFFE0B49F),
    pillActive = Color(0xFFE9BDA8),
    inkPrimary = Color(0xFF2C1F1A),
    inkSecondary = Color(0xFF6E5045),
    accent = Color(0xFFC84B31),
    onAccent = Color(0xFFFBE6DC),
    playerDark = Color(0xFF1B1412),
    isDark = false,
    barColorInt = 0xFFF3CEBD.toInt(),
    playerBarColorInt = 0xFF1B1412.toInt()
)

val YouTubeLightPalette = CleanTubeColors(
    bg = Color(0xFFFFFFFF),
    bar = Color(0xFFFFFFFF),
    card = Color(0xFFF2F2F2),
    border = Color(0xFFE5E5E5),
    pillActive = Color(0xFFE5E5E5),
    inkPrimary = Color(0xFF0F0F0F),
    inkSecondary = Color(0xFF606060),
    accent = Color(0xFFFF0000),
    onAccent = Color(0xFFFFFFFF),
    playerDark = Color(0xFF000000),
    isDark = false,
    barColorInt = 0xFFFFFFFF.toInt(),
    playerBarColorInt = 0xFF000000.toInt()
)

val YouTubeDarkPalette = CleanTubeColors(
    bg = Color(0xFF0F0F0F),
    bar = Color(0xFF0F0F0F),
    card = Color(0xFF272727),
    border = Color(0xFF3A3A3A),
    pillActive = Color(0xFF3F3F3F),
    inkPrimary = Color(0xFFF1F1F1),
    inkSecondary = Color(0xFFAAAAAA),
    accent = Color(0xFFFF0000),
    onAccent = Color(0xFFFFFFFF),
    playerDark = Color(0xFF000000),
    isDark = true,
    barColorInt = 0xFF0F0F0F.toInt(),
    playerBarColorInt = 0xFF000000.toInt()
)

fun paletteFor(mode: AppThemeMode): CleanTubeColors = when (mode) {
    AppThemeMode.CREAM -> CreamPalette
    AppThemeMode.LIGHT -> YouTubeLightPalette
    AppThemeMode.DARK -> YouTubeDarkPalette
}

val LocalCleanTubeColors = staticCompositionLocalOf { CreamPalette }

val CreamBg: Color @Composable get() = LocalCleanTubeColors.current.bg
val CreamBar: Color @Composable get() = LocalCleanTubeColors.current.bar
val CreamCard: Color @Composable get() = LocalCleanTubeColors.current.card
val CreamBorder: Color @Composable get() = LocalCleanTubeColors.current.border
val CreamPillActive: Color @Composable get() = LocalCleanTubeColors.current.pillActive
val InkPrimary: Color @Composable get() = LocalCleanTubeColors.current.inkPrimary
val InkSecondary: Color @Composable get() = LocalCleanTubeColors.current.inkSecondary
val AccentTerracotta: Color @Composable get() = LocalCleanTubeColors.current.accent
val CreamOnAccent: Color @Composable get() = LocalCleanTubeColors.current.onAccent
val PlayerDark: Color @Composable get() = LocalCleanTubeColors.current.playerDark

@Composable
fun CleanTubeTheme(
    themeMode: AppThemeMode = AppThemeMode.CREAM,
    content: @Composable () -> Unit
) {
    val pal = paletteFor(themeMode)
    val colorScheme = if (pal.isDark) {
        darkColorScheme(
            primary = pal.accent,
            onPrimary = pal.onAccent,
            secondary = pal.pillActive,
            onSecondary = pal.inkPrimary,
            background = pal.bg,
            onBackground = pal.inkPrimary,
            surface = pal.bar,
            onSurface = pal.inkPrimary,
            surfaceVariant = pal.card,
            onSurfaceVariant = pal.inkSecondary,
            outline = pal.border
        )
    } else {
        lightColorScheme(
            primary = pal.accent,
            onPrimary = pal.onAccent,
            secondary = pal.pillActive,
            onSecondary = pal.inkPrimary,
            background = pal.bg,
            onBackground = pal.inkPrimary,
            surface = pal.bar,
            onSurface = pal.inkPrimary,
            surfaceVariant = pal.card,
            onSurfaceVariant = pal.inkSecondary,
            outline = pal.border
        )
    }

    CompositionLocalProvider(LocalCleanTubeColors provides pal) {
        MaterialTheme(
            colorScheme = colorScheme,
            content = content
        )
    }
}
