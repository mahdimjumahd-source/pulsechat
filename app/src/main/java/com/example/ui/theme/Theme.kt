package com.example.ui.theme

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class PulseChatColors(
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val onlineDot: Color,
    val offlineDot: Color,
    val readTick: Color,
    val glassSurface: Color,
    val glassBorder: Color,
    val auroraStart: Color,
    val auroraEnd: Color,
    val auroraGlowA: Color,
    val auroraGlowB: Color,
    val isDark: Boolean,
)

private val LightPulseColors = PulseChatColors(
    outgoingBubble = OutgoingBubbleLight,
    onOutgoingBubble = Color(0xFF042B24),
    incomingBubble = IncomingBubbleLight,
    onIncomingBubble = LightOnSurface,
    onlineDot = Color(0xFF0CB872),
    offlineDot = OfflineGray,
    readTick = Color(0xFF0284C7),
    glassSurface = Color(0xE8FFFFFF),
    glassBorder = Color(0x2E007B68),
    auroraStart = Color(0xFF00997E),
    auroraEnd = Color(0xFF0891B2),
    auroraGlowA = AuroraGlowEmeraldLight,
    auroraGlowB = AuroraGlowCyanLight,
    isDark = false,
)

private val DarkPulseColors = PulseChatColors(
    outgoingBubble = OutgoingBubbleDark,
    onOutgoingBubble = Color(0xFFE6FBF6),
    incomingBubble = IncomingBubbleDark,
    onIncomingBubble = DarkOnSurface,
    onlineDot = OnlineGreen,
    offlineDot = OfflineGray,
    readTick = ReadBlueTick,
    glassSurface = Color(0xCC0A1B20),
    glassBorder = Color(0x3800E5B4),
    auroraStart = Color(0xFF00E5B4),
    auroraEnd = Color(0xFF22D3EE),
    auroraGlowA = AuroraGlowEmeraldDark,
    auroraGlowB = AuroraGlowCyanDark,
    isDark = true,
)

val LocalPulseColors = staticCompositionLocalOf { LightPulseColors }

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = Color(0xFF022624),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFF9DFCE7),
    secondary = TealSecondaryLight,
    onSecondary = Color(0xFF03232B),
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = Color(0xFFB3F2FF),
    tertiary = SlateTertiaryLight,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF1A3A42),
    error = DangerRedDark,
    onError = Color(0xFF450A0A),
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF012F27),
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = Color(0xFF053342),
    tertiary = SlateTertiary,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    outlineVariant = Color(0xFFC3DFDB),
    error = DangerRed,
    onError = Color.White,
)

private val PulseShapes = Shapes(
    small = RoundedCornerShape(50),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PulseChatTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isArabic: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val pulseColors = if (darkTheme) DarkPulseColors else LightPulseColors

    CompositionLocalProvider(LocalPulseColors provides pulseColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = pulseChatTypography(isArabic = isArabic),
            shapes = PulseShapes,
            content = content,
        )
    }
}
