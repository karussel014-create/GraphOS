package com.graphos.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.graphos.app.data.AccentColor

data class GraphOSPalette(
    val accent: Color,
    val window: Color,
    val windowFocused: Color,
    val desktopTop: Color,
    val desktopBottom: Color,
    val dock: Color,
    val isDark: Boolean,
)

private fun darkScheme(accent: Color): ColorScheme = darkColorScheme(
    primary = accent,
    onPrimary = Color(0xFF07201B),
    primaryContainer = accent.copy(alpha = 0.25f),
    onPrimaryContainer = Color(0xFFD9FFF5),
    secondary = Color(0xFF9CB7AF),
    background = Color(0xFF111416),
    onBackground = Color(0xFFE7ECEA),
    surface = Color(0xFF181C1F),
    onSurface = Color(0xFFE7ECEA),
    surfaceVariant = Color(0xFF23292D),
    onSurfaceVariant = Color(0xFFC1CBC7),
    outline = Color(0xFF5B6663),
    error = Color(0xFFFFB4AB)
)

private fun lightScheme(accent: Color): ColorScheme = lightColorScheme(
    primary = accent,
    onPrimary = Color.White,
    primaryContainer = accent.copy(alpha = 0.18f),
    onPrimaryContainer = Color(0xFF102A25),
    secondary = Color(0xFF4F6660),
    background = Color(0xFFF5F7F6),
    onBackground = Color(0xFF18201E),
    surface = Color(0xFFFBFDFC),
    onSurface = Color(0xFF18201E),
    surfaceVariant = Color(0xFFE6ECEA),
    onSurfaceVariant = Color(0xFF42504D),
    outline = Color(0xFF7A8885),
    error = Color(0xFFBA1A1A)
)

fun resolveAccent(accent: AccentColor, customHex: String): Color {
    if (accent != AccentColor.CUSTOM) return accent.toColor()
    return runCatching {
        val hex = customHex.trim().removePrefix("#")
        when (hex.length) {
            6 -> Color(android.graphics.Color.parseColor("#$hex"))
            8 -> Color(android.graphics.Color.parseColor("#$hex"))
            else -> accent.toColor()
        }
    }.getOrElse { AccentColor.TEAL.toColor() }
}

fun graphOSPalette(darkTheme: Boolean, accentColor: Color, wallpaperId: String): GraphOSPalette {
    val (top, bottom) = when (wallpaperId) {
        "ocean" -> Color(0xFF0D2230) to Color(0xFF163B33)
        "sunset" -> Color(0xFF2A1B1B) to Color(0xFF3D2C1E)
        "forest" -> Color(0xFF101A14) to Color(0xFF14261D)
        "aubergine" -> Color(0xFF2C001E) to Color(0xFF772953)
        "ubuntu" -> Color(0xFF2C001E) to Color(0xFFE95420).copy(alpha = 0.35f)
        else -> if (darkTheme) Color(0xFF121517) to Color(0xFF171D20) else Color(0xFFDDE6E4) to Color(0xFFF2F5F4)
    }
    return GraphOSPalette(
        accent = accentColor,
        window = if (darkTheme) Color(0xFF181C1F) else Color(0xFFFBFDFC),
        windowFocused = accentColor.copy(alpha = 0.7f),
        desktopTop = top,
        desktopBottom = bottom,
        dock = if (darkTheme) Color(0xCC1A1F22) else Color(0xDDF6F8F7),
        isDark = darkTheme,
    )
}

@Composable
fun GraphOSTheme(
    darkTheme: Boolean,
    accent: AccentColor,
    customAccentHex: String = "#2D7D6F",
    content: @Composable () -> Unit
) {
    val accentColor = resolveAccent(accent, customAccentHex)
    MaterialTheme(
        colorScheme = if (darkTheme) darkScheme(accentColor) else lightScheme(accentColor),
        typography = androidx.compose.material3.Typography(),
        content = content
    )
}
