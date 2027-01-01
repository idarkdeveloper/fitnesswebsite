package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Ladder
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.Workout
import io.github.idarkdeveloper.mizan.data.average7
import io.github.idarkdeveloper.mizan.data.deleteWorkout
import io.github.idarkdeveloper.mizan.data.series
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.weeklyRate
import io.github.idarkdeveloper.mizan.data.workouts
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)
private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
private val CLOCK = DateTimeFormatter.ofPattern("HH:mm", Locale.UK)

private fun one(v: Float) = "%.1f".format(Locale.UK, v)
private fun thousands(v: Float) = "%,d".format(Locale.UK, Math.round(v))
private fun sleepTime(min: Float) = "${(min / 60).toInt()}h ${"%02d".format(Math.round(min % 60))}m"
private fun count(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

/** The web app's Progress view: stats, then Strength, Body, Steps and Workouts. [open] is an inner route of the Exercise tab. */
@Composable
internal fun ProgressPanel(t: Training, content: Content, open: (String) -> Unit, today: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf("strength") }
    var streakInfo by rememberSaveable { mutableStateOf(false) }
    val workouts = t.store.workouts()
    if (workouts.isEmpty()) Panel {
        Text("No workouts yet. Your first one starts your streak.", color = Garden.Text)
        TextButton(onClick = today, modifier = Modifier.heightIn(min = 48.dp)) { Text("Today's session") }
    } else {
        val streak = t.streak()
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Stat("${streak.current}", "Day streak", Modifier.weight(1f), Sym.Flame) { streakInfo = !streakInfo }
            Stat("${workouts.size}", "Workouts", Modifier.weight(1f)) { tab = "history" }
            Stat("${t.masteredCount()}/${t.totalSteps}", "Mastered", Modifier.weight(1f)) { tab = "strength" }
        }
        if (streakInfo) Panel {
            Text("Activity streak", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            Text("Your streak counts consecutive scheduled training days with a logged workout. Rest days are skipped, so they never break it.", color = Garden.Text)
            Text("Current: ${streak.current} · Best: ${streak.best}", color = Garden.Muted, modifier = Modifier.padding(top = 6.dp))
        }
    }
    Chips(listOf("strength" to "Strength", "body" to "Body", "steps" to "Steps", "history" to "Workouts"), tab) { tab = it }
    when (tab) {
        "body" -> Body(t)
        "steps" -> Steps(t)
        "history" -> History(workouts, open, today)
        else -> Strength(t, content, workouts, open) { tab = "history" }
    }
}

@Composable
private fun Stat(value: String, label: String, modifier: Modifier, icon: ImageVector? = null, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(Garden.Surface).clickable(role = Role.Button, onClick = onClick).padding(12.dp).semantics(mergeDescendants = true) { },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(value, style = MaterialTheme.typography.headlineSmall, color = Garden.Apricot, maxLines = 1)
            if (icon != null) Icon(icon, null, tint = Garden.Apricot, modifier = Modifier.size(20.dp))
        }
        Text(label, color = Garden.Muted, fontSize = TextSize.Small, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Heading(title: String, side: String = "") {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() }.weight(1f))
        if (side.isNotEmpty()) Text(side, color = Garden.Muted, fontSize = TextSize.Small)
    }
}

/* ---------- Strength ---------- */

@Composable
private fun Strength(t: Training, content: Content, workouts: List<Workout>, open: (String) -> Unit, all: () -> Unit) {
    // What you have started comes first; the rest folds away (the first five show until you start one).
    val started = t.ladders.filter { t.started(it) }
    val top = started.ifEmpty { t.ladders.take(5) }; val rest = t.ladders - top.toSet()
    var unfolded by rememberSaveable { mutableStateOf(false) }
    Panel {
        Heading("Mastery ladders", "tap to open")
        val row: @Composable (Ladder) -> Unit = { l ->
            val cur = t.current(l); val begun = t.isStarted(l); val m = l.steps.count { t.isMastered(it) }
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { open("ladder:${l.id}") }.semantics(mergeDescendants = true) { contentDescription = "${l.name}: $m of ${l.steps.size} stages mastered" }.heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                content.art(l.id)?.let { Box(Modifier.size(10.dp).clip(CircleShape).background(artDot(it.hue))) }
                Text(l.name, color = Garden.Text, fontSize = TextSize.Label, modifier = Modifier.width(104.dp))
                Segments(l.steps.mapIndexed { i, s -> if (t.isMastered(s)) 2 else if (begun && i == cur) 1 else 0 }, Modifier.weight(1f))
                Text("$m/${l.steps.size}", color = Garden.Muted, fontSize = TextSize.Small)
            }
        }
        top.forEach { row(it) }
        if (rest.isNotEmpty()) {
            TextButton(onClick = { unfolded = !unfolded }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (unfolded) "Show fewer" else if (started.isEmpty()) "Show all ${t.ladders.size} exercises" else "Show ${count(rest.size, "exercise")} not started")
            }
            if (unfolded) rest.forEach { row(it) }
        }
        Text("Green: mastered · Apricot, taller: current · Grey: not yet", color = Garden.Muted, fontSize = TextSize.Small, modifier = Modifier.padding(top = 8.dp))
    }
    RowGroup(listOf({ ListRow("Your strength records", onClick = { open("records") }, leading = { IconBadge(Sym.Award) }) { Chevron() } }))
    Heading("Challenges", "${t.challenges.count { t.joined(it) }} joined")
    t.challenges.forEach { c ->
        val steps = t.challengeSteps(c); val total = steps.size * 3; val done = steps.sumOf { t.levelsDone(it) }
        val next = steps.firstOrNull { !t.isMastered(it) }; val joined = t.joined(c)
        Panel {
            Heading(c.name, "$done / $total")
            Box(Modifier.padding(top = 8.dp)) { Segments(steps.map { if (t.isMastered(it)) 2 else if (it == next && joined) 1 else 0 }) }
            Text(if (done >= total) "Completed. Every badge earned." else "Next badge: master ${next?.name.orEmpty()}", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 8.dp))
            if (done < total) {
                if (joined) OutlinedButton(onClick = { open("ladder:${c.ladder}") }, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = "Continue ${c.name}" }) { Text("Continue") }
                else OutlinedButton(onClick = { t.join(c); Toasts.show("Joined! ${t.ladder(c.ladder)?.name ?: c.name} is now on your progress board.") }, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = "Join ${c.name}" }) { Text("Join") }
            }
        }
    }
    val badges = t.badges()
    Heading("Badges", "${badges.count { it.earned }} / ${badges.size}")
    Row(Modifier.horizontalScroll(rememberScrollState()).semantics { contentDescription = "Badges, scroll sideways" }, horizontalArrangement = Arrangement.spacedBy(12.dp)) { badges.forEach { Medal(it) } }
    if (workouts.isEmpty()) EmptyNote("No workouts yet. Your sessions will show up here.")
    else {
        RowGroup(workouts.asReversed().take(2).map { w -> { HistoryRow(w, open) } })
        TextButton(onClick = all, modifier = Modifier.heightIn(min = 48.dp)) { Text("All workouts") }
    }
}

/* ---------- Workouts ---------- */

@Composable
private fun HistoryRow(w: Workout, open: (String) -> Unit) {
    ListRow(shortDate(w.day.toString()), "${w.routineName.ifEmpty { "Workout" }} · ${count(w.entries.size, "exercise")} · ${CLOCK.format(w.at.atZone(ZoneId.systemDefault()))}", { open("wo:${w.id}") }) { Chevron() }
}

@Composable
private fun History(workouts: List<Workout>, open: (String) -> Unit, today: () -> Unit) {
    if (workouts.isEmpty()) {
        EmptyNote("No workouts yet. Your sessions will show up here.")
        BigButton("Go to today's session", today)
        return
    }
    workouts.asReversed().groupBy { MONTH.format(it.day) }.forEach { (month, list) ->
        Heading(month, count(list.size, "workout"))
        RowGroup(list.map { w -> { HistoryRow(w, open) } })
    }
}

/** One saved workout, with the option to delete it. */
@Composable
internal fun WorkoutDetail(t: Training, w: Workout, back: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    ScreenHeader(shortDate(w.day.toString()), "${w.routineName.ifEmpty { "Workout" }} · ${CLOCK.format(w.at.atZone(ZoneId.systemDefault()))}", back)
    RowGroup(w.entries.map { e ->
        {
            val step = t.find(e.progId)?.step
            ListRow("${step?.name ?: e.progId} · Level ${e.level}", "${e.values.joinToString(" · ")} ${if (step == null) "" else if (step.hold) "sec" else "reps"}${if (e.passed) " · target hit" else ""}", leading = { Tick(e.passed) })
        }
    })
    Button(onClick = { asking = true }, colors = dangerButtonColors(), modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Delete workout") }
    Text("Deleting a workout does not undo levels already earned.", color = Garden.Muted, fontSize = TextSize.Small)
    if (asking) AlertDialog(
        onDismissRequest = { asking = false }, containerColor = Garden.Surface,
        title = { Text("Delete this workout?") }, text = { Text("It is removed from your history and streak.") },
        confirmButton = { Button(onClick = { asking = false; t.store.deleteWorkout(w.id); back() }, colors = dangerButtonColors()) { Text("Delete workout") } },
        dismissButton = { TextButton(onClick = { asking = false }) { Text("Cancel") } },
    )
}

/* ---------- Body ---------- */

private val MEASURES = listOf(
    "neck" to "Neck", "shoulder" to "Shoulders", "chest" to "Chest", "waist" to "Waist", "abdomen" to "Abdomen", "hips" to "Hip",
    "armL" to "L-Bicep", "arm" to "R-Bicep", "forearmL" to "L-Forearm", "forearm" to "R-Forearm", "thighL" to "L-Thigh", "thigh" to "R-Thigh", "calfL" to "L-Calf", "calf" to "R-Calf",
)
private val COMPOSITION = listOf(Triple("bodyfat", "Body fat", "%"), Triple("fatmass", "Fat mass", "kg"), Triple("muscle", "Muscle", "kg"), Triple("visceral", "Visceral fat", ""))

@Composable
private fun Body(t: Training) {
    val store = t.store
    val today = LocalDate.parse(todayKey())
    var logging by remember { mutableStateOf(false) }
    val weights = store.series("weight", 800, today).toMap()
    val latest = weights.maxByOrNull { it.key }
    val avg = average7(weights, today)
    val goal = store.goalWeight
    val rate = weeklyRate(weights, today)
    val now = avg ?: latest?.value
    val toGo = if (goal != null && now != null) now - goal else null
    Panel {
        Heading("Weight")
        if (latest == null) Text("No weigh-ins yet", color = Garden.Muted)
        else Row(verticalAlignment = Alignment.Bottom) {
            Text(one(latest.value), style = MaterialTheme.typography.displaySmall, color = Garden.Apricot)
            Text("  kg ${if (latest.key == today) "today" else "on ${shortDate(latest.key.toString())}"}", color = Garden.Muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        val facts = listOfNotNull(avg?.let { "7-day average ${one(it)} kg" }, toGo?.takeIf { it > 0.05f }?.let { "${one(it)} kg to goal" })
        if (facts.isNotEmpty()) Text(facts.joinToString(" · "), color = Garden.Text)
        Text(if (rate != null) "${if (rate > 0) "+" else "−"}${"%.2f".format(Locale.UK, abs(rate))} kg a week" else "Weigh in on 3 or more days across a week to see your trend.", color = if (rate != null && rate < 0) Garden.Leaf else Garden.Muted)
        WeightChart(weights, today, goal)
        if (rate != null && toGo != null && toGo > 0.05f) {
            val head = if (rate <= -store.rate * 0.6f) "On track." else if (rate < -0.05f) "Slower than planned." else "Not losing yet."
            val eta = if (rate < -0.05f) " At this rate you reach ${one(goal!!)} kg around ${MONTH.format(today.plusDays(Math.round(toGo / -rate * 7).toLong()))}." else " Check your food log for a week; if it stays flat for 3 weeks, lower your target a little."
            Text(head + eta, color = Garden.Text, modifier = Modifier.padding(top = 8.dp))
        } else if (toGo != null && toGo <= 0.05f) Text("Goal reached. Set a new goal in Profile → Goals.", color = Garden.Leaf, modifier = Modifier.padding(top = 8.dp))
        Box(Modifier.padding(top = 10.dp)) { BigButton("Log weight") { logging = true } }
    }
    // What the account brought in: body composition and tape measurements, latest and change since the first reading
    fun latestOf(field: String) = store.series(field, 800, today).let { s -> s.lastOrNull()?.let { it to s.first() } }
    fun change(now: Float, first: Float) = if (abs(now - first) < 0.05f) "no change" else "${if (now > first) "+" else "−"}${one(abs(now - first))} since first entry"
    val comp = COMPOSITION.mapNotNull { (f, label, unit) -> latestOf(f)?.let { (l, first) -> Triple(label, "${one(l.second)} $unit".trim(), change(l.second, first.second)) } }
    val tape = MEASURES.mapNotNull { (f, label) -> latestOf(f)?.let { (l, first) -> Triple(label, "${one(l.second)} cm", change(l.second, first.second)) } }
    listOf("Body composition" to comp, "Measurements" to tape).forEach { (title, rows) ->
        if (rows.isNotEmpty()) { Heading(title); RowGroup(rows.map { (label, value, diff) -> { ListRow(label, diff) { Text(value, color = Garden.Text) } } }) }
    }
    Panel {
        Heading("Last 7 days", "averages")
        listOf(Triple("Steps", "steps", store.stepGoal), Triple("Sleep", "sleep", store.sleepGoal)).forEach { (label, field, target) ->
            val v = store.series(field, 7, today).map { it.second }.takeIf { it.isNotEmpty() }?.average()?.toFloat()
            Text("$label: ${if (v == null) "not logged" else "${if (field == "sleep") sleepTime(v) else thousands(v)} · ${Math.round(v / target * 100)}% of goal"}", color = Garden.Text, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (logging) NumberSheet("Weight", "kg today", weights[today] ?: latest?.value, 30f, 350f, true, { logging = false }) { v -> store.setByHand(todayKey(), "weight", v); logging = false }
}

/** The last 30 days: weigh-ins as dots, the 7-day average as a line, the goal dashed; the same in words underneath. */
@Composable
internal fun WeightChart(weights: Map<LocalDate, Float>, today: LocalDate, goal: Float?) {
    val days = (29 downTo 0).map { today.minusDays(it.toLong()) }
    val dots = days.mapIndexedNotNull { i, d -> weights[d]?.let { i to it } }
    if (dots.size < 2) { Text(if (dots.size == 1) "One more weigh-in and your 30-day chart appears here." else "Your 30-day chart appears after two weigh-ins.", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 10.dp)); return }
    val line = days.mapIndexedNotNull { i, d -> average7(weights, d)?.let { i to it } }
    var lo = (dots + line).minOf { it.second }; var hi = (dots + line).maxOf { it.second }
    val showGoal = goal != null && goal >= lo - 3 && goal <= hi + 3
    if (showGoal) { lo = minOf(lo, goal!!); hi = maxOf(hi, goal) }
    val pad = maxOf(0.6f, (hi - lo) * 0.15f); lo = floor(lo - pad); hi = ceil(hi + pad)
    val measure = rememberTextMeasurer()
    val style = TextStyle(color = Garden.Muted, fontSize = TextSize.Micro)
    val grid = Garden.Border; val trend = Garden.Apricot; val dot = Garden.Text; val goalColor = Garden.Leaf
    val summary = "Weight over the last 30 days: ${one(dots.first().second)} kg on ${DAY_MONTH.format(days[dots.first().first])}, ${one(dots.last().second)} kg on ${DAY_MONTH.format(days[dots.last().first])}."
    // tap or drag across the chart to read one day
    var at by remember(today) { mutableStateOf<Int?>(null) }
    at?.let { i -> Text(chartReadout(weights, days[i]), color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Label, modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) }
    Canvas(
        Modifier.fillMaxWidth().height(170.dp).padding(top = 10.dp).semantics {
            contentDescription = "30-day weight chart. Tap or drag to read one day."
        }.pointerInput(today) { detectTapGestures { at = chartDay(it.x, size.width.toFloat(), 40.dp.toPx(), 6.dp.toPx()) } }
            .pointerInput(today) { detectHorizontalDragGestures { change, _ -> change.consume(); at = chartDay(change.position.x, size.width.toFloat(), 40.dp.toPx(), 6.dp.toPx()) } },
    ) {
        val left = 40.dp.toPx(); val bottom = size.height - 18.dp.toPx(); val top = 8.dp.toPx(); val right = size.width - 6.dp.toPx()
        fun x(i: Int) = left + i / 29f * (right - left)
        fun y(v: Float) = top + (hi - v) / (hi - lo) * (bottom - top)
        for (v in listOf(lo, (lo + hi) / 2, hi)) {
            drawLine(grid, Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx())
            val text = measure.measure(if (v % 1f == 0f) v.toInt().toString() else one(v), style)
            drawText(text, topLeft = Offset(left - text.size.width - 6.dp.toPx(), y(v) - text.size.height / 2))
        }
        if (showGoal) {
            drawLine(goalColor, Offset(left, y(goal!!)), Offset(right, y(goal)), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 12f)))
            val text = measure.measure("Goal ${one(goal)}", style)
            drawText(text, topLeft = Offset(right - text.size.width, y(goal) - text.size.height - 2.dp.toPx()))
        }
        val path = Path()
        line.forEachIndexed { j, (i, v) -> if (j == 0) path.moveTo(x(i), y(v)) else path.lineTo(x(i), y(v)) }
        drawPath(path, trend, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        dots.forEach { (i, v) -> drawCircle(dot, 2.5.dp.toPx(), Offset(x(i), y(v))) }
        at?.let { i ->
            drawLine(dot, Offset(x(i), top), Offset(x(i), bottom), 1.dp.toPx())
            weights[days[i]]?.let { drawCircle(trend, 5.dp.toPx(), Offset(x(i), y(it))) }
        }
        drawText(measure.measure(DAY_MONTH.format(days.first()), style), topLeft = Offset(left, bottom + 4.dp.toPx()))
        val now = measure.measure(if (today.toString() == todayKey()) "Today" else DAY_MONTH.format(today), style)
        drawText(now, topLeft = Offset(right - now.size.width, bottom + 4.dp.toPx()))
    }
    Text("Line: 7-day average · Dots: weigh-ins${if (showGoal) " · Dashed: goal" else ""}", color = Garden.Muted, fontSize = TextSize.Small)
    Text(summary, color = Garden.Muted, fontSize = TextSize.Small)
}

/* ---------- Steps, sleep and water ---------- */

/** Which of the chart's 30 days a touch at [x] falls on. */
internal fun chartDay(x: Float, width: Float, left: Float, right: Float): Int =
    Math.round((x - left) / (width - left - right).coerceAtLeast(1f) * 29f).coerceIn(0, 29)

/** "Wed 16 Dec · 92.4 kg · avg 92.1", the web app's chart tooltip. */
internal fun chartReadout(weights: Map<LocalDate, Float>, day: LocalDate): String =
    shortDate(day.toString()) + " · " + (weights[day]?.let { "${one(it)} kg" } ?: "no weigh-in") + (average7(weights, day)?.let { " · avg ${one(it)}" }.orEmpty())

/** Bars for the last days, oldest first, with the goal dashed; a day with nothing logged is a stub. */
@Composable
internal fun HabitBars(values: List<Float?>, goal: Float) {
    val top = maxOf(goal, values.filterNotNull().maxOrNull() ?: 0f, 1f) * 1.08f
    val bar = Garden.Lilac; val reached = Garden.Leaf; val none = Garden.Surface2; val line = Garden.Apricot
    Canvas(Modifier.fillMaxWidth().height(96.dp).padding(top = 8.dp).clearAndSetSemantics { }) {
        val w = size.width / values.size
        values.forEachIndexed { i, v ->
            val height = if (v == null) 2.dp.toPx() else v / top * size.height
            drawRoundRect(if (v == null) none else if (v >= goal) reached else bar, Offset(i * w + 1.dp.toPx(), size.height - height), Size(w - 2.dp.toPx(), height), CornerRadius(2.dp.toPx()))
        }
        val y = size.height - goal / top * size.height
        drawLine(line, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)))
    }
}

private data class Habit(val field: String, val title: String, val goal: Float, val show: (Float) -> String)

@Composable
private fun Steps(t: Training) {
    val store = t.store
    val today = LocalDate.parse(todayKey())
    var editing by remember { mutableStateOf("") }
    val habits = listOf(
        Habit("steps", "Steps", store.stepGoal) { thousands(it) },
        Habit("sleep", "Sleep", store.sleepGoal) { sleepTime(it) },
        Habit("water", "Water", store.waterGoal) { "${"%.2f".format(Locale.UK, it / 1000).trimEnd('0').trimEnd('.')} L" },
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        habits.forEach { h ->
            val v = store.get(todayKey(), h.field)
            Stat(v?.let(h.show) ?: "–", "${h.title} · of ${h.show(h.goal)}", Modifier.weight(1f)) { editing = h.field }
        }
    }
    OutlinedButton(onClick = { store.set(todayKey(), "water", (store.get(todayKey(), "water") ?: 0f) + 250f) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("+ Glass of water") }
    habits.forEach { h ->
        val days = (29 downTo 0).map { today.minusDays(it.toLong()) }
        val values = days.map { store.get(it.toString(), h.field) }
        val got = values.filterNotNull()
        fun mean(l: List<Float>) = if (l.isEmpty()) "–" else h.show(l.average().toFloat())
        val met = got.count { it >= h.goal }
        Panel {
            Heading(h.title, "last 30 days")
            HabitBars(values, h.goal)
            Text("7-day average ${mean(values.takeLast(7).filterNotNull())} · 30-day average ${mean(got)}", color = Garden.Text, fontSize = TextSize.Label, modifier = Modifier.padding(top = 8.dp))
            Text("Goal ${h.show(h.goal)} (dashed) met on $met of ${got.size} logged days.", color = Garden.Muted, fontSize = TextSize.Label)
        }
    }
    habits.firstOrNull { it.field == editing }?.let { h ->
        val v = store.get(todayKey(), h.field)
        val close = { editing = "" }
        when (h.field) {
            "steps" -> NumberSheet("Steps", "steps today", v, 0f, 100000f, false, close) { store.setByHand(todayKey(), "steps", it); close() }
            "sleep" -> NumberSheet("Sleep", "hours last night", v?.div(60f), 0f, 16f, true, close) { store.setByHand(todayKey(), "sleep", it?.times(60f)); close() }
            else -> NumberSheet("Water", "ml today", v, 0f, 10000f, false, close) { store.setByHand(todayKey(), "water", it); close() }
        }
    }
}
