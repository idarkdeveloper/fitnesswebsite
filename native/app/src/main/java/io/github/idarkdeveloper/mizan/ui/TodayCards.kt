package io.github.idarkdeveloper.mizan.ui

import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.GoalPlan
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.average7
import io.github.idarkdeveloper.mizan.data.latestOn
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.groceryList
import io.github.idarkdeveloper.mizan.data.weighIns
import io.github.idarkdeveloper.mizan.data.workouts
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** A screen of the Exercise tab to open next ("step:<ladder>:<index>" or "mobility"); Exercise reads and clears it. */
internal var exerciseLink by mutableStateOf<String?>(null)

private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
private fun one(v: Float) = "%.1f".format(Locale.UK, v)
private fun count(n: Int, one: String) = "$n $one${if (n == 1) "" else "s"}"

/* ---------- Banners ---------- */

/**
 * The meal plan banner: from the reminder day until Saturday, until something on that week's list is ticked.
 * Returns the text and 0 (this week) or 1 (next week: from Friday).
 */
internal fun planBanner(store: Store, today: String, now: LocalTime = LocalTime.now()): Pair<String, Int>? {
    val pr = store.reminders.plan
    if (!pr.enabled) return null
    val d = LocalDate.parse(today)
    val t = d.dayOfWeek.value - 1                                   // Monday = 0
    val r = (pr.day + 6) % 7
    val at = runCatching { LocalTime.parse(pr.time) }.getOrDefault(LocalTime.of(18, 0))
    val dueNow = d.dayOfWeek.value % 7 == pr.day && !now.isBefore(at)
    if (!dueNow && !(t > r && t <= 5)) return null
    val week = if (t >= 4) 1 else 0
    val start = LocalDate.parse(mondayOfDay(today)).plusWeeks(week.toLong()).toString()
    if (store.grocery.keys().asSequence().any { it.startsWith("$start|") }) return null     // already shopping from the list
    val whenText = when (t) { 5 -> " Shops are closed tomorrow, so shop today."; 4 -> " Shop tomorrow: shops are closed on Sunday."; else -> "" }
    return (if (week == 1) "Next week's meal plan is ready." else "This week's meal plan is ready.") + whenText to week
}

/** The grocery list of this week (0) or next week (1), opened from the banner; a row's name opens its sheet. */
@Composable
internal fun GroceryPage(store: Store, content: Content, today: String, week: Int, back: () -> Unit) {
    val start = LocalDate.parse(mondayOfDay(today)).plusWeeks(week.toLong()).toString()
    var item by rememberSaveable { mutableStateOf<String?>(null) }      // "<ingredient>|<need>"
    item?.let {
        BackHandler { item = null }
        val (ing, need) = it.split('|')
        GroceryItemView(store, content, start, ing, need.toDouble()) { item = null }
        return
    }
    ScreenHeader("Groceries", "${if (week == 1) "Next week" else "This week"} · ${LocalDate.parse(start).format(DAY_MONTH)} – ${LocalDate.parse(start).plusDays(6).format(DAY_MONTH)}", back)
    GroceryList(store, content, start, week == 1, content.groceryList(store, start)) { ing, need -> item = "$ing|$need" }
}

/* ---------- My day ---------- */

@Composable
internal fun MyDayCard(store: Store, content: Content, day: String, onOpen: () -> Unit) {
    val (done, total) = myDay(store, content, day)
    val next = nextItem(store, content, day)
    val pct = if (total == 0) 0 else Math.round(done * 100f / total)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.weight(1f).heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onOpen)
                    .semantics(mergeDescendants = true) { contentDescription = "My day: $done of $total done.${if (next != null) " Next at ${next.time}: ${next.title}." else ""} Open the routine" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val grown = rememberGrown(pct.toFloat())
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    val track = Garden.Surface2; val fill = Garden.Apricot
                    Canvas(Modifier.size(48.dp)) {
                        val w = 5.dp.toPx()
                        drawCircle(track, (size.minDimension - w) / 2, style = Stroke(w))
                        if (grown > 0f) drawArc(fill, -90f, 3.6f * grown, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
                    }
                    Text("$pct%", color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.popOnChange(pct))
                }
                Column(Modifier.weight(1f)) {
                    Text("My day", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                    Text(if (next != null) "Next ${next.time} · ${next.title}" else "All done. Sleep well.", color = Garden.Muted)
                }
            }
            val key = next?.key
            if (next != null && key != null && key != "workout") {
                val label = if (key.startsWith("meal:")) "Log ${next.title.lowercase()}" else "Mark ${next.title} done"
                Box(Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button) { quickTick(store, content, day, key) }.semantics { contentDescription = label }, contentAlignment = Alignment.Center) { Tick(false) }
            }
        }
    }
}

/** Tick the next item from Today, the same way the Routine does. */
internal fun quickTick(store: Store, content: Content, day: String, key: String) {
    when {
        key.startsWith("care:") -> key.removePrefix("care:").let { id -> content.care(store).routine(id)?.let { tickCare(store, content, day, id, (1 shl it.steps.size) - 1) } }
        key.startsWith("meal:") -> toggleMeal(store, content, day, key.removePrefix("meal:"))
        else -> store.set(day, "rt:$key", 1f)
    }
}

/* ---------- The workout card ---------- */

/** The card of the selected day: its session, start or log it, or what a rest day offers. */
@Composable
internal fun WorkoutCard(store: Store, content: Content, day: String, today: String, onStart: () -> Unit, onExercise: (String) -> Unit, onRoutine: () -> Unit, onWalk: () -> Unit) {
    val t = content.training(store)
    val session = t.session(day)
    val done = t.didWorkout(day)
    val future = day > today
    val eyebrow = if (day == today) "Today's workout" else shortDate(day)
    val name = t.plan.name.replace(Regex("\\s*Routine$", RegexOption.IGNORE_CASE), "")
    var all by rememberSaveable { mutableStateOf(false) }
    var rest by rememberSaveable { mutableStateOf(false) }
    // The web app's "feature" card: plum in the Garden theme, green in the others, white ink on both.
    val garden = Garden.palette.id == "garden"
    val feature = if (garden) listOf(Color(0xFF6B4A9A), Color(0xFF543A7C), Color(0xFF402B60)) else listOf(Color(0xFF5F7D08), Color(0xFF4A6604), Color(0xFF3A5203))
    val ink = Color.White; val soft = Color.White.copy(alpha = 0.86f)
    val ctaInk = if (garden) Color(0xFF2A1F37) else Color(0xFF2C3D02)
    val line = Color.White.copy(alpha = 0.7f); val fill = Color.White.copy(alpha = 0.12f)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(Brush.linearGradient(feature))) {
        @Composable fun head(title: String, sub: String) = Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(eyebrow.uppercase(Locale.UK), color = ink, fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.4.sp)
                Text(title, style = MaterialTheme.typography.headlineSmall, color = ink, modifier = Modifier.padding(top = 2.dp))
                Text(sub, color = soft, fontSize = 14.sp)
            }
            Box(Modifier.size(48.dp).clip(CircleShape).background(fill).border(1.5.dp, line, CircleShape).clickable(role = Role.Button, onClick = onRoutine)
                .semantics { contentDescription = "Adjust routine (${t.plan.name})" }, contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Tune, contentDescription = null, tint = ink)
            }
        }
        if (session.isEmpty()) {
            Column(Modifier.padding(16.dp)) {
                head("Rest day", "A walk or some mobility work helps you recover.")
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val outline = ButtonDefaults.outlinedButtonColors(containerColor = fill, contentColor = ink)
                    OutlinedButton(onClick = onWalk, colors = outline, border = BorderStroke(1.dp, line), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Log a walk") }
                    OutlinedButton(onClick = { onExercise("mobility") }, colors = outline, border = BorderStroke(1.dp, line), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("10-min mobility") }
                }
            }
            return@Column
        }
        val steps = session.map { it to it.steps[t.current(it)] }
        val sets = steps.sumOf { t.target(it.second).first }
        Box {
            Photo(content, listOf(steps[0].second.id, steps[0].first.id, steps[0].first.steps[0].id), Modifier.fillMaxWidth().height(180.dp), shape = androidx.compose.ui.graphics.RectangleShape)
            Row(Modifier.align(Alignment.BottomStart).padding(12.dp).clip(RoundedCornerShape(50)).background(Color(0xD10E1116)).heightIn(min = 32.dp).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Outlined.Timer, contentDescription = null, tint = Color(0xFFF2F4F7), modifier = Modifier.size(16.dp))
                Text("about ${t.minutes(session)} min", color = Color(0xFFF2F4F7), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Column(Modifier.padding(16.dp)) {
            head(name, "${count(session.size, "exercise")} · ${count(sets, "set")}${if (done) " · done ✓" else ""}")
            Row(Modifier.padding(top = 16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                steps.forEach { (l, s) ->
                    Box(Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button) { onExercise("step:${l.id}:${t.current(l)}") }.semantics { contentDescription = s.name }) {
                        Photo(content, listOf(s.id, l.id, l.steps[0].id), Modifier.size(56.dp), shape = androidx.compose.ui.graphics.RectangleShape)
                    }
                }
            }
            Button(onClick = onStart, enabled = done || !future, modifier = Modifier.padding(top = 16.dp).fillMaxWidth().heightIn(min = 56.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = ctaInk, disabledContainerColor = Color.White.copy(alpha = 0.5f), disabledContentColor = ctaInk)) {
                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                Text(if (done) "Train again" else if (future) "Upcoming" else "Start workout", fontWeight = FontWeight.Bold, fontSize = 17.sp, modifier = Modifier.padding(start = 8.dp))
            }
            Row(Modifier.padding(top = 4.dp).fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { all = !all }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (all) Icons.Outlined.ExpandMore else Icons.Outlined.ChevronRight, contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                Text("${if (all) "Hide" else "See all"} ${count(session.size, "exercise")} · rest ${store.restSeconds} s", color = ink, fontWeight = FontWeight.SemiBold)
            }
            if (all) {
                steps.forEach { (l, s) ->
                    val (n, target) = t.target(s); val level = t.workingLevel(s)
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { onExercise("step:${l.id}:${t.current(l)}") }.semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Photo(content, listOf(s.id, l.id, l.steps[0].id), Modifier.width(56.dp).height(40.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.name, color = ink)
                            Text("${l.name} · ${if (t.isMastered(s)) "Mastered" else "Level $level"} · $n × $target${if (s.hold) " s" else ""}", color = soft, fontSize = 13.sp)
                        }
                        Row(Modifier.clearAndSetSemantics { }, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            (0..2).forEach { i ->
                                val filled = t.levelsDone(s) > i
                                Box(Modifier.size(9.dp).clip(CircleShape).background(if (filled) ink else Color.Transparent).border(1.5.dp, if (filled || i == level - 1) ink else line.copy(alpha = 0.45f), CircleShape))
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Rest timer ${store.restSeconds} s", color = soft, modifier = Modifier.weight(1f))
                    TextButton(onClick = { rest = !rest }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Change", color = ink, fontWeight = FontWeight.Bold) }
                }
                if (rest) RestChips(store.restSeconds) { store.changeRest(it); rest = false }
            }
        }
    }
}

/** Five days back, today and tomorrow, so the next day is always in view. Tap a day to see or log its session. */
@Composable
internal fun WeekStrip(training: Training, today: String, selected: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        (0..6).forEach { i ->
            val d = LocalDate.parse(today).plusDays(i - 5L); val k = d.toString(); val on = k == selected
            val trains = training.session(k).isNotEmpty(); val did = training.didWorkout(k)
            val isToday = k == today
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                    .background(if (isToday || on) Garden.Surface2 else if (trains) Garden.Apricot.copy(alpha = 0.10f).compositeOver(Garden.Surface) else Garden.Surface)
                    .border(if (isToday || on) 2.dp else 1.dp, if (isToday || on) Garden.Apricot else if (trains) Garden.Apricot.copy(alpha = 0.3f) else Garden.Border, RoundedCornerShape(14.dp))
                    .clickable(role = Role.RadioButton) { onPick(k) }
                    .semantics(mergeDescendants = true) { this.selected = on; contentDescription = "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)} ${d.dayOfMonth}${if (k == today) ", today" else ""}: ${if (did) "workout done" else if (trains) "training day" else "rest day"}" }
                    .heightIn(min = 64.dp).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK), color = if (isToday) Garden.Apricot else Garden.Muted, fontSize = 12.sp, maxLines = 1)
                Text(d.dayOfMonth.toString(), color = if (trains && !isToday) Garden.Apricot else Garden.Text, fontFamily = Garden.Display, fontSize = 17.sp)
                Box(Modifier.height(16.dp), contentAlignment = Alignment.Center) {
                    if (did) Icon(Icons.Outlined.Check, contentDescription = null, tint = Garden.Leaf, modifier = Modifier.size(14.dp))
                    else if (trains && k >= today) Icon(Icons.Outlined.FitnessCenter, contentDescription = null, tint = Garden.Apricot, modifier = Modifier.size(14.dp))
                }
            }
        }
    }
}

/* ---------- The 14-week plan ---------- */

private fun weekStartOf(g: GoalPlan, n: Int) = LocalDate.parse(g.start).plusWeeks(n - 1L)

/** The 7-day average, or the latest weigh-in. */
private fun currentWeight(store: Store, today: String): Float? = average7(store.weighIns(), LocalDate.parse(today)) ?: store.latestOn("weight", today)?.second

@Composable
internal fun PlanCard(store: Store, g: GoalPlan, today: String, onOpen: () -> Unit) {
    val wk = g.weekOf(today)
    if (wk > g.weeks) return
    val w = wk.coerceAtLeast(1); val ph = g.phase(w) ?: g.phases.first(); val target = g.target(w)
    val now = currentWeight(store, today)
    val eyebrow = if (wk > 0) "Week $w of ${g.weeks} · ${ph.name}${if (w == g.recovery) " · recovery" else ""}" else "${g.weeks}-week plan"
    Panel(onClick = onOpen, label = "14-week plan, ${if (wk > 0) "week $w of ${g.weeks}, ${ph.name}" else "starts ${LocalDate.parse(g.start).format(DAY_MONTH)}"}. This week's target ${one(target)} kilograms. Open the plan") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(eyebrow, color = Garden.Apricot, fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Chevron()
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(one(target), style = MaterialTheme.typography.displaySmall, color = Garden.Apricot)
            Text("  ${if (wk > 0) "kg target by Sunday" else "kg, week 1 target"}", color = Garden.Text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
        }
        Box(Modifier.padding(vertical = 8.dp)) { Bar((wk - 1).coerceAtLeast(0) / g.weeks.toFloat(), Garden.Apricot) }
        if (wk == 0) Text("${if (LocalDate.parse(today).plusDays(1).toString() == g.start) "Starts tomorrow" else "Starts ${shortDate(g.start)}"} · rest today", color = Garden.Text, fontSize = 14.sp)
        Text("${if (wk > 0) "" else "From then: "}${thousands(ph.steps)} steps a day · strength Tue, Thu, Sat · ${ph.cardio.firstOrNull().orEmpty().replace(Regex("^Sunday: "), "Sun ").removeSuffix(".")}", color = Garden.Muted, fontSize = 14.sp)
        if (now != null) Text("Now ${one(now)} kg" + if (wk > 0) " · ${if (now <= target + 0.3f) "on track" else "${one(now - target)} kg above"}" else "", color = Garden.Text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
internal fun PlanPage(store: Store, content: Content, today: String, back: () -> Unit, onRoutine: () -> Unit) {
    val g = content.plan ?: return
    val wk = g.weekOf(today).coerceIn(1, g.weeks); val ph = g.phase(wk) ?: g.phases.first()
    val now = currentWeight(store, today)
    ScreenHeader("14-week plan", "", back)
    Text("From ${one(g.startKg)} kg to about ${one(g.target(g.weeks))} kg by the end of February, the first stretch to ${one(g.goalKg)} kg (around September–October 2027 at a safe 0.7–1 kg a week).${now?.let { " Now: ${one(it)} kg (7-day average)." }.orEmpty()}", color = Garden.Muted)
    Panel {
        Text("This week: ${ph.name}${if (wk == g.recovery) ", recovery week" else ""}.", color = Garden.Text, fontWeight = FontWeight.Bold)
        Text(ph.focus, color = Garden.Text)
        (listOf(if (wk == g.recovery) "Strength: 2 sets per exercise, no finisher. Let your body recover." else ph.strength,
            "${thousands(ph.steps)} steps every day (your step goal is set to this).") + ph.cardio +
            "About 1,800–1,900 kcal and 135 g protein a day: your food target follows your goal and weight.").forEach {
            Text("• $it", color = Garden.Text, modifier = Modifier.padding(top = 6.dp))
        }
    }
    GroupLabel("Week by week")
    RowGroup((1..g.weeks).map { n ->
        {
            val p = g.phase(n) ?: g.phases.first()
            ListRow("W$n · ${weekStartOf(g, n).format(DAY_MONTH)} · ${p.name}${if (n == g.recovery) " · recovery" else ""}", "${thousands(p.steps)} steps${if (n == wk) " · this week" else ""}", done = false) {
                Text("${one(g.target(n))} kg", color = if (n == wk) Garden.Apricot else Garden.Text, fontWeight = FontWeight.Bold)
            }
        }
    })
    Text("Weight targets are for the end of each week. Read your 7-day average, not single days. If the average stalls for 3 weeks, walk an extra 2,000 steps a day before cutting food. Check with your doctor before the interval weeks if you have heart, blood pressure or joint problems.", color = Garden.Muted, fontSize = 13.sp)
    OutlinedButton(onClick = onRoutine, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Strength routine: ${content.training(store).plan.name}") }
}

/* ---------- First run ---------- */

@Composable
internal fun IntroRow(store: Store, onOpen: () -> Unit) {
    if (store.seenIntro || store.workouts().isNotEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.weight(1f)) { RowGroup(listOf({ ListRow("New here? How levels work", onClick = onOpen) { Chevron() } })) }
        IconButton(onClick = { store.dismissIntro() }) { Icon(Icons.Outlined.Close, contentDescription = "Hide this tip", tint = Garden.Muted) }
    }
}

@Composable
internal fun IntroPage(store: Store, back: () -> Unit) {
    ScreenHeader("How Mizan works", "", back)
    listOf(
        "Each exercise is a ladder of stages." to "Start on a stage you can do with clean form, stage 1 if unsure.",
        "Hit a level's target" to "(e.g. 2 sets of 15) to complete it. Finish level 3 to move up to the next progression.",
        "Train on your scheduled days." to "Rest days never break your streak.",
    ).forEachIndexed { i, (a, b) -> Panel { Text("${i + 1}. $a", color = Garden.Text, fontWeight = FontWeight.Bold); Text(b, color = Garden.Muted) } }
    BigButton("Got it") { store.dismissIntro(); back() }
}
