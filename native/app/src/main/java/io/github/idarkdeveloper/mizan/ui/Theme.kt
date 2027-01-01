package io.github.idarkdeveloper.mizan.ui

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import io.github.idarkdeveloper.mizan.R

/** One look of the app. The names match the web app's themes. */
data class Palette(
    val id: String, val name: String, val dark: Boolean,
    val bgTop: Color, val bg: Color, val surface: Color, val surface2: Color, val border: Color,
    val text: Color, val muted: Color, val primary: Color, val ink: Color, val accent: Color, val success: Color,
    /* The semantic colours of styles.css: --warn, --danger (and the text on it), the text on --success, --info-bg / --info-ink */
    val warn: Color, val danger: Color, val dangerInk: Color, val successInk: Color, val infoBg: Color, val infoInk: Color,
    /** The web app's theme-color (app.js applyTheme): behind the status bar, and the navigation bar on older Android. */
    val bar: Color,
)

val PALETTES = listOf(
    Palette("garden", "Garden", true, Color(0xFF241A30), Color(0xFF1B1424), Color(0xFF2A1F37), Color(0xFF34273F), Color(0xFF5A4A6C), Color(0xFFF4EDF8), Color(0xFFB9AAC6), Color(0xFFF5B88A), Color(0xFF1B1424), Color(0xFFC8A8F4), Color(0xFF8FCF9C),
        warn = Color(0xFFF3D98B), danger = Color(0xFFFF9AA2), dangerInk = Color(0xFF2A0B06), successInk = Color(0xFF1B1424), infoBg = Color(0xFF33284A), infoInk = Color(0xFFECE2F8), bar = Color(0xFF1B1424)),
    Palette("midnight", "Graphite", true, Color(0xFF121722), Color(0xFF0E1116), Color(0xFF161B24), Color(0xFF1B212C), Color(0xFF4A5466), Color(0xFFF2F4F7), Color(0xFF98A2B3), Color(0xFFC6F432), Color(0xFF0E1116), Color(0xFFD8F86A), Color(0xFF3DDC97),
        warn = Color(0xFFFFB86B), danger = Color(0xFFFF8A7A), dangerInk = Color(0xFF2A0B06), successInk = Color(0xFF0E1116), infoBg = Color(0xFF232B16), infoInk = Color(0xFFEEF7D0), bar = Color(0xFF0E1116)),
    Palette("light", "Light", false, Color(0xFFF4F6F8), Color(0xFFEEF1F4), Color(0xFFFFFFFF), Color(0xFFF3F5F8), Color(0xFF8A94A3), Color(0xFF0E1116), Color(0xFF4B5565), Color(0xFF3F6212), Color(0xFFFFFFFF), Color(0xFF4D6B06), Color(0xFF2F6B10),
        warn = Color(0xFF9A4D00), danger = Color(0xFFB42318), dangerInk = Color(0xFFFFFFFF), successInk = Color(0xFFFFFFFF), infoBg = Color(0xFFEEF5DC), infoInk = Color(0xFF1F2A05), bar = Color(0xFFF4F6F8)),
    Palette("dark", "Dark", true, Color(0xFF0A0B0E), Color(0xFF08090B), Color(0xFF121418), Color(0xFF171A1F), Color(0xFF474E5A), Color(0xFFF2F4F7), Color(0xFF9AA2B0), Color(0xFFC6F432), Color(0xFF0E1116), Color(0xFFD8F86A), Color(0xFF3DDC97),
        warn = Color(0xFFFFB86B), danger = Color(0xFFFF8A7A), dangerInk = Color(0xFF2A0B06), successInk = Color(0xFF08090B), infoBg = Color(0xFF1C2312), infoInk = Color(0xFFEEF7D0), bar = Color(0xFF08090B)),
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
    /** What is chosen (a tab, a filter, a day): a soft tint. The solid main colour is only for the main button. */
    val Chosen get() = lerp(palette.surface, palette.primary, 0.2f)
    val ChosenLine get() = lerp(palette.surface, palette.primary, 0.75f)
    val Warn get() = palette.warn
    val Danger get() = palette.danger
    val DangerInk get() = palette.dangerInk
    val SuccessInk get() = palette.successInk
    val InfoBg get() = palette.infoBg
    val InfoInk get() = palette.infoInk
    /** The display face for headings and big numbers: Instrument Serif in Garden, Space Grotesk elsewhere. */
    val Display get() = displayFamily(palette.id)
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
    error = p.danger, onError = p.dangerInk,
)

/* ---------- Type: the web app's fonts (index.html), bundled under res/font; their OFL licences are in assets/licenses ---------- */

@OptIn(ExperimentalTextApi::class)
private fun variable(file: Int, weight: FontWeight) = Font(file, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

/** --font-body. */
internal val InterFamily = FontFamily(listOf(400, 500, 600, 700, 800).map { variable(R.font.inter, FontWeight(it)) })
/** --font-display. */
internal val SpaceGroteskFamily = FontFamily(listOf(500, 600, 700).map { variable(R.font.space_grotesk, FontWeight(it)) })
/** --font-display in the Garden theme. It has one weight, so headings there are regular. */
internal val InstrumentSerifFamily = FontFamily(Font(R.font.instrument_serif, FontWeight.Normal))

internal fun displayFamily(theme: String): FontFamily = if (theme == "garden") InstrumentSerifFamily else SpaceGroteskFamily

internal fun typography(theme: String): Typography {
    val garden = theme == "garden"
    fun head(size: Int, line: Int) = TextStyle(
        fontFamily = displayFamily(theme), fontWeight = if (garden) FontWeight.Normal else FontWeight.Bold,
        fontSynthesis = FontSynthesis.None, fontSize = size.sp, lineHeight = line.sp,
    )
    fun body(s: TextStyle) = s.copy(fontFamily = InterFamily, letterSpacing = 0.sp)      // the web app tracks no body text
    return Typography().let {
        it.copy(
            displayLarge = head(57, 62), displayMedium = head(45, 50),
            displaySmall = if (garden) head(40, 42) else head(34, 38),       // the screen's title (.h1)
            headlineLarge = head(32, 36), headlineMedium = head(28, 32), headlineSmall = head(24, 28),
            titleLarge = body(it.titleLarge), titleSmall = body(it.titleSmall),
            titleMedium = body(it.titleMedium).copy(fontWeight = FontWeight.Bold, fontSize = 18.sp),
            bodyLarge = body(it.bodyLarge), bodyMedium = body(it.bodyMedium), bodySmall = body(it.bodySmall),
            labelLarge = body(it.labelLarge), labelMedium = body(it.labelMedium), labelSmall = body(it.labelSmall),
        )
    }
}

/**
 * The small text sizes, in one place (styles.css: --fs-2xs … --fs-xl). Titles and big numbers use MaterialTheme.typography.
 * A screen names a size from here instead of typing a number.
 */
internal object TextSize {
    val Micro = 11.sp      // third line of a day cell, chart axis
    val Tiny = 12.sp       // --fs-xs: day names, badges
    val Small = 13.sp      // --fs-sm: hints and side notes
    val Label = 14.sp      // --fs-label: the line under a title
    val Note = 15.sp       // a sentence inside a card
    val Body = 16.sp       // --fs-body
    val Row = 17.sp        // the title of a row, a big button
    val Lead = 18.sp       // --fs-lg: a group's heading
    val Title = 20.sp      // --fs-xl
}

/* ---------- The window around the app: system bars, launch screen ---------- */

/** What a screen asks of the frame: [bleed] draws under the status bar (a photo), [overPhoto] keeps its icons light. */
internal object Chrome {
    var bleed by mutableIntStateOf(0)
    var overPhoto by mutableStateOf(false)
}

@Suppress("DEPRECATION")
private fun dressWindow(activity: Activity, p: Palette, overPhoto: Boolean) {
    val window = activity.window
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = !p.dark && !overPhoto
        isAppearanceLightNavigationBars = !p.dark
    }
    window.setBackgroundDrawable(ColorDrawable(p.bg.toArgb()))
    if (Build.VERSION.SDK_INT < 35) window.navigationBarColor = p.bar.toArgb()      // Android 15 draws edge to edge
    // The next launch screen is shown by Android before the app runs, so tell it which theme to use.
    if (Build.VERSION.SDK_INT >= 33) activity.splashScreen.setSplashScreenTheme(
        when (p.id) { "midnight" -> R.style.Theme_Mizan_Splash_Midnight; "light" -> R.style.Theme_Mizan_Splash_Light; "dark" -> R.style.Theme_Mizan_Splash_Dark; else -> R.style.Theme_Mizan_Splash_Garden },
    )
}

@Composable
fun MizanTheme(content: @Composable () -> Unit) {
    val p = Garden.palette
    val activity = LocalContext.current as? Activity
    val overPhoto = Chrome.overPhoto
    if (activity != null) SideEffect { dressWindow(activity, p, overPhoto) }
    val type = remember(p.id) { typography(p.id) }
    MaterialTheme(colorScheme = scheme(p), typography = type, content = content)
}
