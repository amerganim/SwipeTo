package dev.swipeto.sender.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val Accent = Color(0xFF00B7FF)

/** "Ready" green for status dots. */
val ReadyGreen = Color(0xFF3DDC97)

private val colors = darkColorScheme(
    primary = Accent,
    onPrimary = Color(0xFF00131F),
    primaryContainer = Color(0xFF0B3A57),
    onPrimaryContainer = Color(0xFFCDEBFF),
    secondary = Color(0xFF8FA3C8),
    secondaryContainer = Color(0xFF22304A),
    onSecondaryContainer = Color(0xFFDCE5F7),
    tertiary = ReadyGreen,
    background = Color(0xFF0B1220),
    onBackground = Color(0xFFE6ECF5),
    surface = Color(0xFF0B1220),
    onSurface = Color(0xFFE6ECF5),
    onSurfaceVariant = Color(0xFF9AA8C0),
    surfaceContainerLowest = Color(0xFF080E19),
    surfaceContainerLow = Color(0xFF111A2B),
    surfaceContainer = Color(0xFF141E31),
    surfaceContainerHigh = Color(0xFF1B263B),
    surfaceContainerHighest = Color(0xFF233049),
    outline = Color(0xFF3A4864),
    outlineVariant = Color(0xFF26324A),
    error = Color(0xFFFF8A80),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

/** Always dark: the app is mostly a video player and a remote. */
@Composable
fun SwipeToTheme(content: @Composable () -> Unit) = MaterialTheme(colorScheme = colors, shapes = shapes, content = content)
