package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import io.github.idarkdeveloper.mizan.data.ExerciseArt
import kotlin.math.min

/** The colour of an exercise's dot in Progress (.lad-dot in styles.css). */
internal fun artDot(hue: Float): Color = Color.hsl(hue, 0.75f, 0.58f)

/** An exercise's artwork without its photo (.art in styles.css): the stick figure in the theme's main colour on a soft tint of it. */
@Composable
internal fun Figure(art: ExerciseArt?, modifier: Modifier) {
    val path = remember(art) { art?.path?.takeIf { it.isNotEmpty() }?.let { PathParser().parsePathString(it).toPath() } }
    val body = Garden.Apricot; val raised = Garden.Surface2; val base = Garden.Surface
    Canvas(modifier) {
        val glow = lerp(raised, body, 0.14f)
        drawRect(Brush.radialGradient(0f to glow, 0.6f to raised, 1f to base, center = Offset(size.width * 0.3f, size.height * 0.2f), radius = size.width * 1.1f))
        if (art == null) return@Canvas
        val scale = min(size.width / 160f, size.height / 100f)
        withTransform({ translate((size.width - 160f * scale) / 2, (size.height - 100f * scale) / 2); scale(scale, scale, Offset.Zero) }) {
            val prop = body.copy(alpha = 0.45f)
            fun line(x1: Float, y1: Float, x2: Float, y2: Float, w: Float = 3f) = drawLine(prop, Offset(x1, y1), Offset(x2, y2), w)
            if (art.ground) line(8f, 88f, 152f, 88f)
            art.bar?.let { (x1, y1, x2, y2) -> line(x1, y1, x2, y2) }
            if (art.bars) { line(40f, 50f, 124f, 50f); line(54f, 50f, 54f, 96f); line(110f, 50f, 110f, 96f) }
            if (art.pole) line(100f, 4f, 100f, 96f, 4f)
            if (art.bench) { line(30f, 62f, 124f, 62f); line(44f, 62f, 44f, 88f); line(110f, 62f, 110f, 88f); line(8f, 88f, 152f, 88f) }
            art.weights.forEach { (x1, y1, x2, y2) -> drawLine(body.copy(alpha = 0.55f), Offset(x1, y1), Offset(x2, y2), 9f, StrokeCap.Round) }
            val stroke = Stroke(6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            art.lines.forEach { l ->
                drawPath(Path().apply { moveTo(l[0], l[1]); for (i in 2 until l.size - 1 step 2) lineTo(l[i], l[i + 1]) }, body, style = stroke)
            }
            path?.let { drawPath(it, body, style = stroke) }
            drawCircle(body, 7f, Offset(art.head[0], art.head[1]))
        }
    }
}
