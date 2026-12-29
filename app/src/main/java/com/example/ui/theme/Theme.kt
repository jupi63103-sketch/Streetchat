package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val KonvoiDarkScheme = darkColorScheme(
    primary = SignalAmber,
    onPrimary = OnSignalAmber,
    primaryContainer = SignalAmberContainer,
    onPrimaryContainer = SignalAmber,
    secondary = TelemetryCyan,
    onSecondary = OnTelemetryCyan,
    secondaryContainer = TelemetryCyanContainer,
    onSecondaryContainer = TelemetryCyan,
    tertiary = OnlineEmerald,
    onTertiary = Color(0xFF052E16),
    error = SirenRed,
    onError = Color.White,
    errorContainer = SirenRedContainer,
    onErrorContainer = Color(0xFFFFB4AB),
    background = ObsidianBg,
    onBackground = InkLight,
    surface = AsphaltSurface,
    onSurface = InkLight,
    surfaceVariant = CockpitCard,
    onSurfaceVariant = InkMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = AsphaltSurface,
    surfaceContainer = CockpitCard,
    surfaceContainerHigh = CockpitCardHigh,
    outline = CockpitBorder,
    outlineVariant = Color(0xFF232B35)
)

private val KonvoiLightScheme = lightColorScheme(
    primary = SignalAmberDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFECB3),
    onPrimaryContainer = OnSignalAmber,
    secondary = Color(0xFF00838F),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFB2EBF2),
    onSecondaryContainer = OnTelemetryCyan,
    tertiary = Color(0xFF15803D),
    onTertiary = Color.White,
    error = SirenRedDark,
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
    background = ChalkBg,
    onBackground = InkDark,
    surface = ChalkSurface,
    onSurface = InkDark,
    surfaceVariant = ChalkCard,
    onSurfaceVariant = InkDarkMuted,
    outline = ChalkBorder,
    outlineVariant = Color(0xFFE2E8F0)
)

val KonvoiShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun KonvoiTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) KonvoiDarkScheme else KonvoiLightScheme,
        typography = Typography,
        shapes = KonvoiShapes,
        content = content
    )
}
