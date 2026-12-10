package com.douek.hometv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme

object TvPalette {
    val Background = Color(0xFF0A0F17)
    val BackgroundElevated = Color(0xFF111824)
    val SurfaceCard = Color(0xFF16202F)
    val SurfaceCardFocused = Color(0xFF1E2D42)
    val SurfaceCardActive = Color(0xFF1D2A3D)
    val SurfacePill = Color(0xFF1B2638)

    val TextPrimary = Color(0xFFF8FAFC)
    val TextSecondary = Color(0xFF94A3B8)
    val TextMuted = Color(0xFF64748B)

    val FocusBorder = Color(0xFFE2F1FF)
    val AccentCyan = Color(0xFF38BDF8)
    val AccentCyanSoft = Color(0x2838BDF8)

    val LightOnBg = Color(0xFF2D2414)
    val LightOnAccent = Color(0xFFFFB74D)
    val LightOnGlow = Color(0x44FFB74D)

    val CoolBg = Color(0xFF10283A)
    val CoolAccent = Color(0xFF38BDF8)

    val HeatBg = Color(0xFF33181E)
    val HeatAccent = Color(0xFFFB7185)

    val DryBg = Color(0xFF2B2214)
    val DryAccent = Color(0xFFFBBF24)

    val FanBg = Color(0xFF122C2A)
    val FanAccent = Color(0xFF2DD4BF)

    val ActiveGreenBg = Color(0xFF112A22)
    val ActiveGreen = Color(0xFF34D399)

    val DangerRed = Color(0xFFEF4444)
    val DangerBg = Color(0xFF361519)

    val Divider = Color(0xFF243247)
}

@OptIn(ExperimentalTvMaterial3Api::class)
private val HomeTvColorScheme = darkColorScheme(
    primary = TvPalette.AccentCyan,
    onPrimary = Color(0xFF06131E),
    primaryContainer = Color(0xFF0E3A54),
    onPrimaryContainer = TvPalette.TextPrimary,
    secondary = TvPalette.LightOnAccent,
    onSecondary = Color(0xFF1F1400),
    secondaryContainer = TvPalette.LightOnBg,
    onSecondaryContainer = TvPalette.TextPrimary,
    tertiary = TvPalette.ActiveGreen,
    background = TvPalette.Background,
    onBackground = TvPalette.TextPrimary,
    surface = TvPalette.SurfaceCard,
    onSurface = TvPalette.TextPrimary,
    surfaceVariant = TvPalette.BackgroundElevated,
    onSurfaceVariant = TvPalette.TextSecondary,
    error = TvPalette.DangerRed,
    onError = Color.White,
)

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun HomeTvTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HomeTvColorScheme,
        content = content,
    )
}
