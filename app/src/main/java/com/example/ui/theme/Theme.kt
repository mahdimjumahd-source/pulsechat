package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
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
)

private val LightPulseColors = PulseChatColors(
    outgoingBubble = OutgoingBubbleLight,
    onOutgoingBubble = Color(0xFF0B2E26),
    incomingBubble = IncomingBubbleLight,
    onIncomingBubble = LightOnSurface,
    onlineDot = OnlineGreen,
    offlineDot = OfflineGray,
    readTick = ReadBlueTick,
)

private val DarkPulseColors = PulseChatColors(
    outgoingBubble = OutgoingBubbleDark,
    onOutgoingBubble = Color(0xFFE5F7F1),
    incomingBubble = IncomingBubbleDark,
    onIncomingBubble = DarkOnSurface,
    onlineDot = OnlineGreen,
    offlineDot = OfflineGray,
    readTick = Color(0xFF6BC4FF),
)

val LocalPulseColors = staticCompositionLocalOf { LightPulseColors }

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = Color(0xFF00382E),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFFA9F2DE),
    secondary = TealSecondaryLight,
    onSecondary = Color(0xFF08352D),
    secondaryContainer = TealContainerDark,
    onSecondaryContainer = Color(0xFFC0EDE3),
    tertiary = SlateTertiaryLight,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = DarkOutline,
    error = DangerRedDark,
    onError = Color(0xFF420606),
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF023128),
    secondary = TealSecondary,
    onSecondary = Color.White,
    secondaryContainer = TealContainerLight,
    onSecondaryContainer = Color(0xFF0B352D),
    tertiary = SlateTertiary,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = LightOutline,
    error = DangerRed,
    onError = Color.White,
)

private val PulseShapes = Shapes(
    small = RoundedCornerShape(50),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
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
