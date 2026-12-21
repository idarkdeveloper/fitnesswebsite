package io.github.idarkdeveloper.mizan.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** The Garden look of the web app: aubergine surfaces, apricot for the main action, lilac for links and accents. */
object Garden {
    val Bg = Color(0xFF1B1424)
    val BgTop = Color(0xFF241A30)
    val Surface = Color(0xFF2A1F37)
    val Surface2 = Color(0xFF362A45)
    val Border = Color(0xFF4A3A5A)
    val Text = Color(0xFFF4EEF8)
    val Muted = Color(0xFFB9ACC8)
    val Apricot = Color(0xFFF5B88A)
    val Lilac = Color(0xFFC8A8F4)
    val Leaf = Color(0xFF8FCF9C)
    val Water = Color(0xFF7CC4F5)
    val Ink = Color(0xFF1B1424)
    val Moods = listOf(Color(0xFF8F86A8), Color(0xFFA9A0C8), Color(0xFFE6C98F), Color(0xFFF5B88A), Color(0xFFF29A6B))
}

private val scheme = darkColorScheme(
    primary = Garden.Apricot, onPrimary = Garden.Ink,
    secondary = Garden.Lilac, onSecondary = Garden.Ink,
    tertiary = Garden.Leaf, onTertiary = Garden.Ink,
    background = Garden.Bg, onBackground = Garden.Text,
    surface = Garden.Surface, onSurface = Garden.Text,
    surfaceVariant = Garden.Surface2, onSurfaceVariant = Garden.Muted,
    surfaceContainer = Garden.Surface, surfaceContainerHigh = Garden.Surface2,
    outline = Garden.Border, outlineVariant = Garden.Border,
)

private val display = FontFamily.Serif
private val type = Typography().let {
    it.copy(
        displaySmall = TextStyle(fontFamily = display, fontSize = 34.sp, lineHeight = 38.sp),
        headlineMedium = TextStyle(fontFamily = display, fontSize = 28.sp, lineHeight = 32.sp),
        headlineSmall = TextStyle(fontFamily = display, fontSize = 24.sp, lineHeight = 28.sp),
        titleMedium = it.titleMedium.copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
    )
}

@Composable
fun MizanTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = type, content = content)
}
