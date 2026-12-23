package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.reportDefault
import io.github.idarkdeveloper.mizan.data.reportReady
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.weekReport

/**
 * The web app's .wk-bars: one bar per value, full colour when it reached [goal], with the goal as a dashed line.
 * Without a goal, [lit] says which bars are in full colour. [spoken] says the same in words; [labels] sit under the bars.
 */
@Composable
internal fun SmallBars(values: List<Double?>, goal: Double?, labels: List<String>, spoken: String, lit: (Int) -> Boolean = { false }) {
    val max = maxOf(goal ?: 0.0, values.maxOfOrNull { it ?: 0.0 } ?: 0.0)
    val bar = Garden.Lilac; val line = Garden.Muted
    Column(Modifier.padding(top = 12.dp)) {
        Canvas(Modifier.fillMaxWidth().height(72.dp).semantics { contentDescription = spoken; role = Role.Image }) {
            val gap = 8.dp.toPx(); val w = (size.width - gap * (values.size - 1)) / values.size; val r = CornerRadius(4.dp.toPx())
            values.forEachIndexed { i, v ->
                if (v == null || v <= 0 || max <= 0) return@forEachIndexed
                val h = maxOf(0.04f, (v / max).toFloat()) * size.height
                val full = if (goal != null) v >= goal else lit(i)
                drawRoundRect(bar.copy(alpha = if (full) 1f else 0.55f), Offset(i * (w + gap), size.height - h), Size(w, h), r)
            }
            if (goal != null && max > 0) {
                val y = size.height - (goal / max).toFloat() * size.height
                drawLine(line, Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
            }
        }
        Row(Modifier.padding(top = 4.dp).clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            labels.forEach { Text(it, color = Garden.Muted, fontSize = 11.sp, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.weight(1f)) }
        }
    }
}

/** A heading with its number on the right, a line under it, and anything else (the web app's report cards). */
@Composable
internal fun FigureCard(title: String, big: String, sub: String, extra: @Composable () -> Unit = {}) {
    Panel {
        Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.weight(1f))
            Text(big, style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
        }
        Text(sub, color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        extra()
    }
}

/** Today's "Your weekly report is ready" (Sunday and Monday). */
@Composable
internal fun ReportBanner(store: Store, training: Training, day: String, open: () -> Unit) {
    if (!reportReady(store, day) { training.session(it).isNotEmpty() }) return
    RowGroup(listOf({ ListRow("Your weekly report is ready", onClick = open, leading = { IconBadge(Icons.AutoMirrored.Outlined.ShowChart) }) { Chevron() } }))
}

@Composable
internal fun WeekReportScreen(store: Store, content: Content, back: () -> Unit) = WeekReportScreen(store, content, todayKey(), back)

@Composable
internal fun WeekReportScreen(store: Store, content: Content, today: String, back: () -> Unit) {
    var off by rememberSaveable { mutableStateOf(reportDefault(today)) }
    val training = content.training(store)
    val r = weekReport(store, today, off) { training.session(it).isNotEmpty() }
    BackHandler(onBack = back)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader(r.heading, "", back, "Weekly report")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { off-- }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Week before", tint = Garden.Text) }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(r.range, color = Garden.Text, fontWeight = FontWeight.Bold)
                    Text(r.rangeNote, color = Garden.Muted, fontSize = 13.sp)
                }
                IconButton(onClick = { off++ }, enabled = off < 0) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Week after", tint = if (off < 0) Garden.Text else Garden.Border) }
            }
        }
        if (!r.any) EmptyNote("Nothing logged in this week.")
        else {
            Panel {
                Text(r.focusTitle, style = MaterialTheme.typography.titleMedium, color = Garden.Apricot)
                Text(r.focusText, color = Garden.Text, modifier = Modifier.padding(top = 4.dp))
            }
            r.cards.forEach { c ->
                FigureCard(c.title, c.big, c.sub) { c.bars?.let { SmallBars(it.values, it.goal, listOf("M", "T", "W", "T", "F", "S", "S"), it.spoken) } }
            }
        }
    }
}
