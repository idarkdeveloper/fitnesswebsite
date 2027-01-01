package io.github.idarkdeveloper.mizan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.MoonPhase
import io.github.idarkdeveloper.mizan.data.SkyState
import io.github.idarkdeveloper.mizan.data.moonAt
import io.github.idarkdeveloper.mizan.data.skyAt
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay

/* The Today garden (the web app's garden.js): one plant per daily item; it grows with progress and blooms when done.
   The sky follows the real sunrise and sunset (data/Sky.kt). Drawn in the web drawing's units, one unit = 1 dp, 300 high. */

private val CRATERS = listOf(Triple(-6f, -5f, 3.6f), Triple(5f, 3f, 4.4f), Triple(-4f, 8f, 2.6f), Triple(7f, -8f, 2.2f))
private val TONES = listOf(0xFFF5B88A, 0xFF8EC5EE, 0xFFC8A8F4, 0xFFF29BB4, 0xFFF3D98B, 0xFF8FCF9C).map { Color(it) }

internal enum class Sky(val top: Color, val middle: Color, val horizon: Color) {
    NIGHT(Color(0xFF1D1A3D), Color(0xFF3A2D63), Color(0xFF5A4580)),
    DAWN(Color(0xFF3A3672), Color(0xFFB0789F), Color(0xFFF6C7A0)),
    DAY(Color(0xFF27568F), Color(0xFF6FA5D8), Color(0xFFD6E9F2)),
    DUSK(Color(0xFF3B3072), Color(0xFFB56C95), Color(0xFFF5B88A)),
}

/** The three colours of a sky, top (text sits here) to horizon. */
private fun SkyState.colors(): List<Color> {
    val a = Sky.valueOf(from.name); val b = Sky.valueOf(to.name)
    return listOf(lerp(a.top, b.top, t), lerp(a.middle, b.middle, t), lerp(a.horizon, b.horizon, t))
}

/** Where the sun or moon stands at [f] of its way; before 0 and after 1 it is sinking behind the hills. */
private fun place(f: Float, w: Float): Offset {
    val g = f.coerceIn(0f, 1f); val low = 200 - 14 * g
    return Offset(w * (0.12f + 0.76f * g), low - sin(PI.toFloat() * g) * (low - 161) + (if (f < 0) -f else if (f > 1) f - 1 else 0f) * 50)
}

/** How far it is on its travel from where it rose to where it is now. */
private fun onTheWay(f: Float, arrived: Float): Float { val from = maxOf(0f, f - 0.6f) - (if (f < 0.6f) 0.5f else 0f); return from + (f - from) * arrived }

/** The lit part of a moon of radius [r] around 0,0: the edge on one side, the shadow line (half an ellipse) on the other. */
private fun litPath(angle: Double, r: Float) = Path().apply {
    val k = cos(angle * PI / 180).toFloat(); val side = if (angle < 180) 1 else -1
    val steps = 40
    for (i in 0..steps) { val a = PI.toFloat() * i / steps; val x = side * r * sin(a); val y = -r * cos(a); if (i == 0) moveTo(x, y) else lineTo(x, y) }
    for (i in steps downTo 0) { val a = PI.toFloat() * i / steps; lineTo(side * k * r * sin(a), -r * cos(a)) }
    close()
}

/** "Morning, Sam" or "Good morning": the first name, capitalised; before 05:00 it is still evening. */
internal fun greeting(name: String, hour: Int): String {
    val part = if (hour < 5) "Evening" else if (hour < 12) "Morning" else if (hour < 18) "Afternoon" else "Evening"
    val first = name.trim().split(' ').first()
    return if (first.isEmpty()) "Good ${part.lowercase()}" else "$part, ${first.first().uppercase()}${first.drop(1).lowercase()}"
}

@Composable
internal fun GardenHero(name: String, plants: List<Pair<String, Float>>, streak: Int, onName: () -> Unit, onStreak: () -> Unit, climate: String = "", onCare: () -> Unit = {},
    sun: Pair<Int, Int> = 360 to 1080, now: () -> ZonedDateTime = ZonedDateTime::now) {
    var time by remember { mutableStateOf(now()) }
    LaunchedEffect(Unit) { while (true) { time = now(); delay(30_000) } }              // the sun and moon move on while the screen is open
    val hour = time.hour
    val sky = skyAt(hour * 60 + time.minute, sun.first, sun.second); val (top, middle, horizon) = sky.colors()
    val moon = moonAt(time.toInstant().toEpochMilli()); val named = sky.moon != null && sky.dark >= 0.5f
    val way = remember { Animatable(0f) }
    LaunchedEffect(Unit) { way.animateTo(1f, tween(2000, easing = EaseOutCubic)) }
    val grown = plants.map { (_, p) -> animateFloatAsState(p.coerceIn(0f, 1f), spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "plant").value }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    val done = plants.count { it.second >= 1f }
    // Shorter on a phone, so the workout below it is on the first screen; the ground stays, only empty sky goes.
    val tall = if (LocalConfiguration.current.screenWidthDp < 600) 276f else 300f; val dark = 126f / tall

    BoxWithConstraints(
        Modifier.fillMaxWidth().heightIn(min = tall.dp).clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(0f to top, dark to top, maxOf(0.7f, dark + 0.2f) to middle, 1f to horizon))
            .semantics { contentDescription = "Your day as a garden: $done of ${plants.size} in bloom. ${if (named) "In the sky: ${moon.name.lowercase()}. " else ""}" + plants.joinToString(", ") { "${it.first} ${if (it.second >= 1f) "done" else "${Math.round(it.second.coerceIn(0f, 1f) * 100)} percent"}" } + "." },
    ) {
        Canvas(Modifier.matchParentSize().clearAndSetSemantics { }) {
            val w = size.width / density
            val air = Brush.verticalGradient(0f to top, dark to top, maxOf(0.7f, dark + 0.2f) to middle, 1f to horizon, startY = 300f - size.height / density, endY = 300f)
            scale(density, density, Offset.Zero) { translate(0f, size.height / density - 300f) { garden(sky, moon, air, way.value, w, grown, rise.value, if (tall < 300f) 32 else 46) } }
        }
        Column(Modifier.padding(20.dp).padding(end = 64.dp, bottom = 120.dp)) {
            Text(
                greeting(name, hour), style = MaterialTheme.typography.displaySmall, color = Color.White,
                modifier = Modifier.clickable(onClickLabel = "Change your name", role = Role.Button, onClick = onName).heightIn(min = 48.dp),
            )
            Text(time.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)), color = Color.White)
            if (climate.isNotEmpty()) Text(climate, color = Color.White, fontSize = TextSize.Small)
        }
        Box(
            Modifier.align(Alignment.TopEnd).padding(14.dp).heightIn(min = 48.dp).widthIn(min = 56.dp).clip(RoundedCornerShape(50)).background(Color(0xCC1B1424))
                .clickable(role = Role.Button, onClick = onStreak).semantics(mergeDescendants = true) { contentDescription = "$streak day streak" }.padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(Modifier.clearAndSetSemantics { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Sym.Flame, null, tint = Color(0xFFFFD9A8), modifier = Modifier.size(18.dp))
                Text("$streak", color = Color(0xFFFFD9A8), fontWeight = FontWeight.Bold)
            }
        }
        // the moon's name stands beside it, on the side with more room, once it is dark
        if (named) {
            val at = place(sky.moon!!, maxWidth.value); val right = sky.moon < 0.5f
            Text(moon.name, color = Color.White, fontSize = TextSize.Small, maxLines = 1, lineHeight = 16.sp,
                modifier = Modifier.align(if (right) Alignment.BottomStart else Alignment.BottomEnd).padding(start = if (right) (at.x + 26).dp else 0.dp, end = if (right) 0.dp else (maxWidth.value - at.x + 26).dp, bottom = (292 - minOf(at.y, 178f)).dp)
                    .graphicsLayer { alpha = ((way.value - 0.9f) * 10).coerceIn(0f, 1f) }.clearAndSetSemantics { })
        }
        // many plants: names take turns on two lines, so none runs into the next
        val two = plants.size > 6
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = plantInset(plants.size).dp, end = plantInset(plants.size).dp, bottom = if (two) 6.dp else 10.dp)) {
            plants.forEachIndexed { i, (label, _) ->
                // the Care plant opens "Self-care & home" (underlined, so it reads as a link)
                val care = label == "Care"
                Box(Modifier.weight(1f).heightIn(min = 48.dp).then(if (care) Modifier.clickable(onClickLabel = "Open Self-care & home", role = Role.Button, onClick = onCare) else Modifier), contentAlignment = Alignment.BottomCenter) {
                    Text(label, color = Color.White, fontSize = TextSize.Small, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, softWrap = false,
                        modifier = if (two) Modifier.padding(bottom = if (i % 2 == 0) 17.dp else 0.dp).wrapContentWidth(unbounded = true) else Modifier, textDecoration = if (care) TextDecoration.Underline else null)
                }
            }
        }
    }
}

private fun DrawScope.garden(sky: SkyState, moon: MoonPhase, air: Brush, arrived: Float, w: Float, grown: List<Float>, rise: Float, growth: Int) {
    val s = w / 800f; val dark = sky.dark
    fun tint(day: Long, night: Long) = lerp(Color(day), Color(night), dark)
    if (dark > 0f) for (i in 0 until Math.round(34 * maxOf(0.5f, s))) drawCircle(Color.White, if (i % 3 != 0) 1f else 1.6f, Offset(i * 0.7549f % 1 * w, 24 + i * 0.5698f % 1 * 146), alpha = (0.35f + (i % 5) * 0.12f) * dark)
    fun glow(c: Color, at: Offset, r: Float) = drawCircle(Brush.radialGradient(0.45f to c, 1f to c.copy(alpha = 0f), center = at, radius = r), r, at)
    sky.moon?.let { f ->
        val at = place(onTheWay(f, arrived), w); glow(Color(0xFFE9DEF5).copy(alpha = 0.4f * moon.lit.toFloat()), at, 32f)
        drawCircle(Color(0xFF4B4374), 17f, at)
        translate(at.x, at.y) {
            clipPath(litPath(moon.angle, 17f)) {
                drawCircle(Color(0xFFF4EDF8), 17f, Offset.Zero)
                for ((x, y, r) in CRATERS) drawCircle(Color(0xFFD8CFE6), r, Offset(x, y))
            }
        }
    }
    sky.sun?.let { f ->
        val g = onTheWay(f, arrived); val high = sin(PI.toFloat() * g.coerceIn(0f, 1f)); val at = place(g, w); val r = 24 - 7 * high
        glow(Color(0x80FFE2AE), at, r * 1.9f); drawCircle(lerp(Color(0xFFFFCF9A), Color(0xFFFFF3C4), minOf(1f, high * 1.6f)), r, at)
    }
    fun hill(y0: Float, cx1: Float, cy1: Float, x1: Float, y1: Float, y2: Float) = Path().apply {
        moveTo(0f, y0); quadraticTo(cx1, cy1, x1, y1)
        quadraticTo(2 * x1 - cx1, 2 * y1 - cy1, w, y2)   // the SVG "T" command: the control point mirrored
        lineTo(w, 300f); lineTo(0f, 300f); close()
    }
    val far = hill(200f, 170 * s, 162f, 360 * s, 190f, 176f)
    drawPath(far, air); drawPath(far, tint(0xFF7D6FA8, 0xFF3B3466), alpha = 0.8f)      // the sky first, so the sun does not show through the hill
    val trees = tint(0xFF4F4C80, 0xFF2B2850)
    listOf(40, 110, 600, 690, 748).forEachIndexed { i, x ->
        val bx = x * s; val by = 200f - (i % 3) * 4
        drawPath(Path().apply { moveTo(bx, by); lineTo(bx + 9, by - 26); lineTo(bx + 18, by); close() }, trees)
    }
    drawPath(hill(232f, 200 * s, 208f, 420 * s, 226f, 216f), tint(0xFF3F6B5A, 0xFF27324A))
    drawPath(hill(252f, 260 * s, 238f, 520 * s, 250f, 246f), tint(0xFF2F5648, 0xFF1E2A3C))
    if (grown.isEmpty()) return
    val side = plantInset(grown.size); val slot = (w - 2 * side) / grown.size
    grown.forEachIndexed { i, p -> plant(i, side + slot * (i + 0.5f), p.coerceIn(0f, 1f), rise, growth, TONES[i % TONES.size]) }
}

/** Room at both sides for the first and last name when there are many plants. */
private fun plantInset(n: Int): Float = if (n > 6) 12f else 0f

private fun DrawScope.plant(i: Int, x: Float, p: Float, rise: Float, growth: Int, tone: Color) {
    val g = 250f; val h = (28 + growth * p) * (0.4f + 0.6f * rise); val top = g - h
    val sway = if (i % 2 == 1) 6f else -6f
    drawPath(Path().apply { moveTo(x, g); quadraticTo(x + sway, g - h / 2, x, top) }, Color(0xFF5FAE78), style = Stroke(3.5f, cap = StrokeCap.Round))
    val leaf = Color(0xFF6FBF86)
    fun blade(y: Float, dx1: Float, dy1: Float, dx2: Float, dy2: Float, cx: Float, cy: Float) =
        Path().apply { moveTo(x, y); quadraticTo(x + dx1, y + dy1, x + dx2, y + dy2); quadraticTo(x + cx, y + cy, x, y); close() }
    drawPath(blade(g - h * 0.35f, -13f, -3f, -16f, -14f, -3f, -13f), leaf)
    drawPath(blade(g - h * 0.55f, 12f, -4f, 14f, -14f, 2f, -12f), leaf)
    fun oval(cx: Float, cy: Float, rx: Float, ry: Float, color: Color, alpha: Float = 1f) = drawOval(color, Offset(cx - rx, cy - ry), Size(rx * 2, ry * 2), alpha = alpha)
    if (p < 0.999f) oval(x, top - 5, 5 + 3 * p, 8 + 3 * p, if (p > 0) tone else Color(0xFF7FBF8F), 0.55f + 0.45f * p)
    else when (i % 4) {
        0 -> { for (k in 0 until 9) rotate(k * 40f, Offset(x, top)) { oval(x, top - 13, 5f, 12f, tone) }; drawCircle(Color(0xFFF3D98B), 6.5f, Offset(x, top)) }
        1 -> drawPath(Path().apply {
            moveTo(x - 13, top - 20); quadraticTo(x - 9, top - 14, x - 4.5f, top - 19); quadraticTo(x, top - 28, x, top - 28)
            quadraticTo(x, top - 28, x + 4.5f, top - 19); quadraticTo(x + 9, top - 14, x + 13, top - 20)
            quadraticTo(x + 16, top + 6, x, top + 8); quadraticTo(x - 16, top + 6, x - 13, top - 20); close()
        }, tone)
        2 -> { for (k in 0..3) oval(x + if (k % 2 == 1) 6 else -6, top - 2 - k * 9, 7f, 6f, tone); oval(x, top - 38, 5f, 7f, tone) }
        else -> { for (a in 0 until 5) rotate(a * 72f, Offset(x, top)) { drawCircle(tone, 8.5f, Offset(x, top - 10)) }; drawCircle(Color(0xFF2A1F37), 5f, Offset(x, top)) }
    }
}
