package io.github.idarkdeveloper.mizan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp

/*
 * The launch screen (#boot in the web app's index.html): the mark draws itself over its dim outline, then the weights and
 * the head appear. Android's own launch screen shows that same outline in the same place (drawable/splash_mark_*), so the
 * two read as one. The app is already loaded underneath: this is quicker than the web's, a tap skips it, and it is not
 * shown at all when the phone has "remove animations" on. With the app lock it plays right after you unlock.
 */

/** Milliseconds until the mark is complete; then it fades. */
internal const val BOOT_MS = 1150
private const val FADE_MS = 240

private const val HEART = "M124 204C90 158 62 126 62 92C62 66 80 50 102 50C122 50 140 64 140 82C140 64 158 50 178 50C200 50 218 66 218 92C218 126 190 158 156 204"
private const val LIFT = "M8 132H110L124 106L140 140L156 106L170 132H272"
private const val STOPS = "M22 106V158M38 116V148M258 106V158M242 116V148"

/** --border-soft: the outline's colour. The same values are in drawable/splash_mark_*.xml. */
internal fun railColor(theme: String): Color = when (theme) {
    "midnight" -> Color(0xFF262D3A); "light" -> Color(0xFFE1E5EA); "dark" -> Color(0xFF22262D); else -> Color(0xFF3A2C48)
}

private fun path(data: String) = PathParser().parsePathString(data).toPath()
/** How far a part is at [ms] when it runs from [from] to [to]. */
private fun part(ms: Float, from: Int, to: Int) = FastOutSlowInEasing.transform(((ms - from) / (to - from)).coerceIn(0f, 1f))

@Composable
fun BootScreen(play: Boolean = true, onDone: () -> Unit) {
    val time = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val done by rememberUpdatedState(onDone)
    LaunchedEffect(play) {
        time.snapTo(0f); fade.snapTo(1f)
        if (!play) return@LaunchedEffect
        time.animateTo(BOOT_MS.toFloat(), tween(BOOT_MS, easing = LinearEasing))
        fade.animateTo(0f, tween(FADE_MS))
        done()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Garden.Bg)
            .clickable(remember { MutableInteractionSource() }, indication = null) { done() }
            .clearAndSetSemantics { contentDescription = "Mizan is loading" },
        contentAlignment = Alignment.Center,
    ) {
        Mark({ time.value })
        Column(Modifier.offset(y = 160.dp).graphicsLayer { alpha = part(time.value, 0, 250) }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Mizan", style = MaterialTheme.typography.displaySmall, color = Garden.Text)
            Text("Getting your day ready", color = Garden.Muted, modifier = Modifier.padding(top = 8.dp))
            Box(Modifier.padding(top = 28.dp).width(160.dp).height(4.dp).clip(CircleShape).background(railColor(Garden.palette.id))) {
                Box(Modifier.fillMaxWidth().fillMaxHeight().graphicsLayer { translationX = size.width * (part(time.value, 0, BOOT_MS) - 1f) }.clip(CircleShape).background(Garden.Apricot))
            }
        }
    }
}

@Composable
internal fun Mark(ms: () -> Float) {
    val heart = remember { path(HEART) }; val lift = remember { path(LIFT) }; val stops = remember { path(STOPS) }
    val measure = remember { PathMeasure() }
    val rail = railColor(Garden.palette.id); val color = Garden.Apricot
    // 280 x 242 units, 176 dp wide: the size of the outline in splash_mark_*.xml, which Android also centres in the window
    Canvas(Modifier.size(176.dp, 152.dp)) {
        val s = size.width / 280f; val now = ms()
        withTransform({ translate(0f, size.height / 2 - 107f * s); scale(s, s, Offset.Zero) }) {
            val stroke = Stroke(12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            fun drawn(p: Path, share: Float) {
                if (share <= 0f) return
                measure.setPath(p, false)
                drawPath(Path().also { measure.getSegment(0f, measure.length * share, it, true) }, color, style = stroke)
            }
            drawPath(heart, rail, style = stroke); drawn(heart, part(now, 0, 600))
            drawPath(lift, rail, style = stroke); drawn(lift, part(now, 250, 850))
            drawPath(stops, color, alpha = part(now, 800, 950), style = stroke)
            drawCircle(color, 14f, Offset(140f, 16f), alpha = part(now, 900, 1050))
        }
    }
}
