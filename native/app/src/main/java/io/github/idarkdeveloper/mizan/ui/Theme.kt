package io.github.idarkdeveloper.mizan.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** One look of the app. The names match the web app's themes. */
data class Palette(
    val id: String, val name: String, val dark: Boolean,
    val bgTop: Color, val bg: Color, val surface: Color, val surface2: Color, val border: Color,
    val text: Color, val muted: Color, val primary: Color, val ink: Color, val accent: Color, val success: Color,
)

val PALETTES = listOf(
    Palette("garden", "Garden", true, Color(0xFF241A30), Color(0xFF1B1424), Color(0xFF2A1F37), Color(0xFF362A45), Color(0xFF4A3A5A), Color(0xFFF4EEF8), Color(0xFFB9ACC8), Color(0xFFF5B88A), Color(0xFF1B1424), Color(0xFFC8A8F4), Color(0xFF8FCF9C)),
    Palette("midnight", "Graphite", true, Color(0xFF121722), Color(0xFF0E1116), Color(0xFF161B24), Color(0xFF1B212C), Color(0xFF4A5466), Color(0xFFF2F4F7), Color(0xFF98A2B3), Color(0xFFC6F432), Color(0xFF0E1116), Color(0xFFD8F86A), Color(0xFF3DDC97)),
    Palette("light", "Light", false, Color(0xFFF4F6F8), Color(0xFFEEF1F4), Color(0xFFFFFFFF), Color(0xFFF3F5F8), Color(0xFF8A94A3), Color(0xFF0E1116), Color(0xFF4B5565), Color(0xFF3F6212), Color(0xFFFFFFFF), Color(0xFF4D6B06), Color(0xFF2F6B10)),
    Palette("dark", "Dark", true, Color(0xFF0A0B0E), Color(0xFF08090B), Color(0xFF121418), Color(0xFF171A1F), Color(0xFF474E5A), Color(0xFFF2F4F7), Color(0xFF9AA2B0), Color(0xFFC6F432), Color(0xFF0E1116), Color(0xFFD8F86A), Color(0xFF3DDC97)),
)

/**
 * The colours every screen reads. They follow the chosen theme: [use] swaps the palette and every screen redraws.
 * The names come from the first look (Garden): Apricot is the main action colour, Lilac the accent, Leaf success.
 */
object Garden {
    var palette by mutableStateOf(PALETTES[0]); private set
    fun use(id: String) { palette = PALETTES.firstOrNull { it.id == id } ?: PALETTES[0] }
    val Bg get() = palette.bg
    val BgTop get() = palette.bgTop
    val Surface get() = palette.surface
    val Surface2 get() = palette.surface2
    val Border get() = palette.border
    val Text get() = palette.text
    val Muted get() = palette.muted
    val Apricot get() = palette.primary
    val Lilac get() = palette.accent
    val Leaf get() = palette.success
    val Ink get() = palette.ink
    val Water = Color(0xFF4FA8E8)
    val Moods = listOf(Color(0xFF8F86A8), Color(0xFFA9A0C8), Color(0xFFE6C98F), Color(0xFFF5B88A), Color(0xFFF29A6B))
}

private fun scheme(p: Palette) = (if (p.dark) darkColorScheme() else lightColorScheme()).copy(
    primary = p.primary, onPrimary = p.ink,
    secondary = p.accent, onSecondary = p.ink,
    tertiary = p.success, onTertiary = p.ink,
    background = p.bg, onBackground = p.text,
    surface = p.surface, onSurface = p.text,
    surfaceVariant = p.surface2, onSurfaceVariant = p.muted,
    surfaceContainer = p.surface, surfaceContainerHigh = p.surface2, surfaceContainerHighest = p.surface2,
    outline = p.border, outlineVariant = p.border,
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
    MaterialTheme(colorScheme = scheme(Garden.palette), typography = type, content = content)
}
