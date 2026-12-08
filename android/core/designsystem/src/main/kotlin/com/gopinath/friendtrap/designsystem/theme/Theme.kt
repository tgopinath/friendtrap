package com.gopinath.friendtrap.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColors = lightColorScheme(
    primary = FtPalette.Primary, onPrimary = Color.White,
    primaryContainer = Color(0xFFECE7FF), onPrimaryContainer = Color(0xFF2A1A7A),
    secondary = FtPalette.Secondary, onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFE3ED), onSecondaryContainer = Color(0xFF6E1235),
    tertiary = FtPalette.Accent, onTertiary = FtPalette.TextPrimary,
    tertiaryContainer = Color(0xFFFFF1D0), onTertiaryContainer = Color(0xFF5A3D00),
    background = FtPalette.Background, onBackground = FtPalette.TextPrimary,
    surface = FtPalette.Surface, onSurface = FtPalette.TextPrimary,
    surfaceVariant = Color(0xFFF1EFF8), onSurfaceVariant = Color(0xFF6E6982),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBFAFE),
    surfaceContainer = Color(0xFFF4F2FA), surfaceContainerHigh = Color(0xFFEEEBF7), surfaceContainerHighest = Color(0xFFE8E4F4),
    outline = Color(0xFFD9D5E6), outlineVariant = Color(0xFFEAE7F2),
    error = FtPalette.Error, onError = Color.White,
)

private val DarkColors = darkColorScheme(
    primary = FtPalette.DarkPrimary, onPrimary = Color(0xFF1C1047),
    primaryContainer = Color(0xFF3A2C86), onPrimaryContainer = Color(0xFFE6E0FF),
    secondary = FtPalette.DarkSecondary, onSecondary = Color(0xFF4A0D25),
    secondaryContainer = Color(0xFF6A1F3D), onSecondaryContainer = Color(0xFFFFD9E5),
    tertiary = FtPalette.Accent, onTertiary = Color(0xFF2B1D00),
    tertiaryContainer = Color(0xFF5A4410), onTertiaryContainer = Color(0xFFFFE7B0),
    background = FtPalette.DarkBackground, onBackground = FtPalette.DarkTextPrimary,
    surface = FtPalette.DarkSurface, onSurface = FtPalette.DarkTextPrimary,
    surfaceVariant = Color(0xFF2B2740), onSurfaceVariant = FtPalette.DarkTextSecondary,
    surfaceContainerLowest = Color(0xFF110F1B), surfaceContainerLow = Color(0xFF1B1829),
    surfaceContainer = Color(0xFF211E32), surfaceContainerHigh = Color(0xFF2A2640), surfaceContainerHighest = Color(0xFF34304C),
    outline = Color(0xFF4A4562), outlineVariant = Color(0xFF332F48),
    error = Color(0xFFFF7A84), onError = Color(0xFF3D0007),
)

@Immutable
data class FtExtendedColors(
    val success: Color,
    val muted: Color,
    val heroGradient: Brush,
    val accentGradient: Brush,
    val cardShadow: Color,
    val isDark: Boolean,
)

val LocalFtColors = staticCompositionLocalOf {
    FtExtendedColors(FtPalette.Success, FtPalette.TextSecondary, Brush.linearGradient(listOf(FtPalette.Primary, FtPalette.Secondary)),
        Brush.linearGradient(listOf(FtPalette.Accent, FtPalette.Secondary)), Color(0x1A7657F6), false)
}

val FtShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object FtSpacing {
    val xs = 4.dp; val sm = 8.dp; val md = 12.dp; val lg = 16.dp; val xl = 24.dp; val xxl = 32.dp
    val screen = 20.dp
}

@Composable
fun FriendTrapTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val extended = if (darkTheme) FtExtendedColors(
        success = Color(0xFF3FD9A0), muted = FtPalette.DarkTextSecondary,
        heroGradient = Brush.linearGradient(listOf(Color(0xFF6C4FF0), Color(0xFFE2558A))),
        accentGradient = Brush.linearGradient(listOf(Color(0xFFE8B54C), Color(0xFFE2558A))),
        cardShadow = Color(0x66000000), isDark = true,
    ) else FtExtendedColors(
        success = FtPalette.Success, muted = FtPalette.TextSecondary,
        heroGradient = Brush.linearGradient(listOf(FtPalette.Primary, Color(0xFFB05CE8), FtPalette.Secondary)),
        accentGradient = Brush.linearGradient(listOf(FtPalette.Accent, Color(0xFFFF8A7A), FtPalette.Secondary)),
        cardShadow = Color(0x1F5B3FD9), isDark = false,
    )
    CompositionLocalProvider(LocalFtColors provides extended) {
        MaterialTheme(colorScheme = if (darkTheme) DarkColors else LightColors, typography = FtTypography, shapes = FtShapes, content = content)
    }
}

object Ft {
    val colors: FtExtendedColors @Composable get() = LocalFtColors.current
}
