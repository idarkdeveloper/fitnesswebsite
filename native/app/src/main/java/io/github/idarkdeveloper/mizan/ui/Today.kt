package io.github.idarkdeveloper.mizan.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.with
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val MOODS = listOf("Rough", "Low", "Okay", "Good", "Great")

private fun litres(ml: Float): String = (ml / 1000f).let { if (it % 1f == 0f) it.toInt().toString() else "%.2f".format(Locale.UK, it).trimEnd('0') }
private fun sleepText(min: Float): String = "${(min / 60).toInt()}h ${(min % 60).toInt().toString().padStart(2, '0')}m"
private fun kg(v: Float): String = "%.1f".format(Locale.UK, v)
private fun whole(v: Float): String = "%,d".format(Locale.UK, v.toInt())

/** Today: the garden, how you feel, and the four numbers you log most. */
@Composable
fun TodayScreen(store: Store, content: Content, onRoutine: () -> Unit, onWorkout: (start: Boolean) -> Unit, onJournal: () -> Unit, onMeals: () -> Unit) {
    val day = todayKey()
    val water = store.get(day, "water") ?: 0f
    val steps = store.get(day, "steps")
    val sleep = store.get(day, "sleep")
    val weight = store.get(day, "weight")
    val journal = store.life("j:$day") ?: org.json.JSONObject()
    val mood = if (journal.has("mood")) journal.optInt("mood") else null
    var editing by remember { mutableStateOf<String?>(null) }
    var pours by remember { mutableIntStateOf(0) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val training = content.training(store)
        val session = training.session(day)
        val meals = content.meals(day, store)
        val care = content.care(store).forDay(day)
        GardenHero(
            name = store.name,
            plants = listOfNotNull(
                if (session.isNotEmpty()) "Workout" to (if (training.didWorkout(day)) 1f else 0f) else null,
                "Food" to (if (meals.isEmpty()) 0f else meals.count { isDone(store, day, "meal:${it.slot}") } / meals.size.toFloat()),
                "Water" to (water / store.waterGoal),
                "Steps" to ((steps ?: 0f) / store.stepGoal),
                "Sleep" to ((sleep ?: 0f) / store.sleepGoal),
                "Care" to (if (care.isEmpty()) 0f else care.count { isDone(store, day, "care:${it.id}") } / care.size.toFloat()),
            ),
            streak = streak(store, day),
            onName = { editing = "name" },
        )
        val (done, total) = myDay(store, content, day)
        val next = routine(store, content, day).firstOrNull { it.key != null && !isDone(store, day, it.key) }
        Panel(onClick = onRoutine, label = "My day: $done of $total done. Open your routine") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("My day", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                    Text(if (next != null) "Next ${next.time} · ${next.title}" else "Everything is done. Well done.", color = Garden.Muted)
                }
                Text("${if (total == 0) 0 else done * 100 / total}%", style = MaterialTheme.typography.headlineSmall, color = Garden.Apricot)
            }
            Spacer(Modifier.height(10.dp))
            Bar(if (total == 0) 0f else done / total.toFloat(), Garden.Apricot)
        }
        MoodCard(mood, onJournal) { m -> store.lifePut("j:$day", journal.with("mood" to if (mood == m) null else m)) }

        // Today's workout: what is in the session, and one tap to start it
        Panel {
            Text("Today's workout", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            if (session.isEmpty()) {
                Text("Rest day", style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
                Text("A walk or some mobility work helps you recover.", color = Garden.Muted)
            } else {
                val steps = session.map { it to it.steps[training.current(it)] }
                Photo(content, listOf(steps[0].second.id, steps[0].first.id, steps[0].first.steps[0].id), Modifier.fillMaxWidth().padding(top = 8.dp).height(170.dp))
                Text(steps.joinToString(" · ") { it.second.name }, style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.padding(top = 10.dp))
                Text("${session.size} exercises · about ${session.sumOf { l -> training.target(l.steps[training.current(l)]).first } * 2 + 4} min", color = Garden.Muted)
                Spacer(Modifier.height(10.dp))
                if (training.didWorkout(day)) Text("Done for today. Well done.", color = Garden.Leaf, fontWeight = FontWeight.Bold)
                else BigButton("Start workout") { onWorkout(true) }
            }
            TextButton(onClick = { onWorkout(false) }) { Text(if (session.isEmpty()) "See all exercises" else "See the exercises") }
        }

        // This week: training days marked, today filled, a tick on days you trained
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val monday = LocalDate.parse(content.mondayOf(day))
            (0..6).forEach { i ->
                val d = monday.plusDays(i.toLong()); val k = d.toString(); val isToday = k == day
                val trains = d.dayOfWeek.value in training.days; val did = training.didWorkout(k)
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (isToday) Garden.Apricot else Garden.Surface)
                        .border(1.5.dp, if (trains && !isToday) Garden.Apricot else Color.Transparent, RoundedCornerShape(14.dp))
                        .semantics(mergeDescendants = true) { contentDescription = "${d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.UK)} ${d.dayOfMonth}${if (isToday) ", today" else ""}${if (did) ", workout done" else if (trains) ", training day" else ", rest day"}" }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.UK), color = if (isToday) Garden.Ink else Garden.Muted, fontSize = 12.sp, maxLines = 1)
                    Text(d.dayOfMonth.toString(), color = if (isToday) Garden.Ink else Garden.Text, fontFamily = FontFamily.Serif, fontSize = 17.sp)
                    Text(if (did) "✓" else if (trains) "•" else " ", color = if (isToday) Garden.Ink else if (did) Garden.Leaf else Garden.Apricot, fontSize = 12.sp)
                }
            }
        }

        // The 14-week plan: this week's weight target and what the phase asks for
        content.plan?.let { g ->
            val wk = g.weekOf(day)
            if (wk <= g.weeks) {
                val w = wk.coerceAtLeast(1); val ph = g.phase(w) ?: g.phases.first(); val target = g.target(w)
                val now = weight ?: store.lastWeight(day)
                Panel(label = "14-week plan, week $w of ${g.weeks}, ${ph.name}. This week's target ${kg(target)} kilograms") {
                    Text(if (wk == 0) "${g.weeks}-week plan" else "Week $w of ${g.weeks} · ${ph.name}${if (w == g.recovery) " · recovery" else ""}", color = Garden.Apricot, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(kg(target), style = MaterialTheme.typography.displaySmall, color = Garden.Apricot)
                        Text("  kg target by Sunday", color = Garden.Text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 6.dp))
                    }
                    if (now != null) Text(if (now <= target + 0.3f) "On track" else "${kg(now - target)} kg above", color = if (now <= target + 0.3f) Garden.Leaf else Garden.Muted)
                    Spacer(Modifier.height(8.dp))
                    Bar((wk - 1).coerceAtLeast(0) / g.weeks.toFloat(), Garden.Apricot)
                    Text("${whole(ph.steps.toFloat())} steps a day · ${ph.cardio.firstOrNull().orEmpty().removeSuffix(".")}", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
                    Text(ph.focus, color = Garden.Muted, fontSize = 14.sp)
                }
            }
        }

        // Food: the planned meals, ticked as you eat them
        if (meals.isNotEmpty()) Panel {
            val eaten = meals.filter { isDone(store, day, "meal:${it.slot}") }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Food", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text("${eaten.sumOf { it.kcal }} of ${meals.sumOf { it.kcal }} kcal", style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
                    Text("${eaten.sumOf { it.protein }} of ${meals.sumOf { it.protein }} g protein", color = Garden.Muted)
                }
                TextButton(onClick = onMeals) { Text("Recipes") }
            }
            Spacer(Modifier.height(8.dp))
            Bar(eaten.size / meals.size.toFloat(), Garden.Leaf)
            meals.forEach { m ->
                val on = isDone(store, day, "meal:${m.slot}")
                ListRow(m.slot, m.title, done = on, onClick = { store.set(day, "rt:meal:${m.slot}", if (on) null else 1f) }, leading = { Tick(on) }) { Text("${m.kcal} kcal", color = Garden.Muted, fontSize = 14.sp) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val last = weight ?: store.lastWeight(day)
            val goal = store.goalWeight
            Tile(
                "Weight", Garden.Apricot, last?.let { kg(it) } ?: "–", if (last != null) "kg" else "",
                when {
                    last == null -> "Not logged"
                    goal != null -> "${kg(kotlin.math.abs(last - goal))} kg to goal"
                    else -> if (weight != null) "Logged today" else "Last logged"
                },
                if (weight != null) 1f else 0f, Modifier.weight(1f),
            ) { editing = "weight" }
            Tile(
                "Steps", Garden.Lilac, steps?.let { whole(it) } ?: "–", "/ ${whole(store.stepGoal)}",
                when {
                    steps == null -> "Not logged"
                    steps >= store.stepGoal -> "Goal reached"
                    else -> "${whole(store.stepGoal - steps)} to go today"
                },
                (steps ?: 0f) / store.stepGoal, Modifier.weight(1f),
            ) { editing = "steps" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(
                "Sleep", Garden.Apricot, sleep?.let { sleepText(it) } ?: "–", "",
                when {
                    sleep == null -> "Not logged · goal ${sleepText(store.sleepGoal)}"
                    sleep < store.sleepGoal -> "Below target · ${sleepText(store.sleepGoal)}"
                    else -> "Target reached"
                },
                (sleep ?: 0f) / store.sleepGoal, Modifier.weight(1f),
            ) { editing = "sleep" }
            WaterTile(water, store.waterGoal, pours, Modifier.weight(1f), onEdit = { editing = "water" }) {
                store.set(day, "water", water + 250f); pours++
            }
        }
        Spacer(Modifier.height(8.dp))
    }

    when (val f = editing) {
        "name" -> TextDialog("Your first name", store.name, onDismiss = { editing = null }) { store.rename(it); editing = null }
        "weight" -> NumberDialog("Weight today", "kg", weight, 30f, 300f, true, { editing = null }) { store.setByHand(day, f, it); editing = null }
        "steps" -> NumberDialog("Steps today", "steps", steps, 0f, 100000f, false, { editing = null }) { store.setByHand(day, f, it); editing = null }
        "sleep" -> NumberDialog("Sleep last night", "hours", sleep?.div(60f), 0f, 24f, true, { editing = null }) { store.setByHand(day, f, it?.times(60f)); editing = null }
        "water" -> NumberDialog("Water today", "ml", water.takeIf { it > 0f }, 0f, 10000f, false, { editing = null }) { store.set(day, f, it); editing = null }
    }
}

/* ---------- The garden ---------- */

@Composable
private fun GardenHero(name: String, plants: List<Pair<String, Float>>, streak: Int, onName: () -> Unit) {
    val hour = LocalTime.now().hour
    val night = hour < 6 || hour >= 20
    val greeting = when { hour < 5 -> "Good night"; hour < 12 -> "Morning"; hour < 18 -> "Afternoon"; else -> "Evening" }
    val sky = when {
        night -> listOf(Color(0xFF1E1B3A), Color(0xFF3A2D5C))
        hour < 9 -> listOf(Color(0xFF2A4E86), Color(0xFFE8A27C))
        hour < 17 -> listOf(Color(0xFF245A94), Color(0xFF6F8FCF))
        else -> listOf(Color(0xFF3A2F6B), Color(0xFFE38B6A))
    }
    val grown = plants.map { (_, p) -> animateFloatAsState(p.coerceIn(0f, 1f), spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "plant").value }
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(1100, easing = FastOutSlowInEasing)) }
    val done = plants.count { it.second >= 1f }

    Box(
        Modifier
            .fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.verticalGradient(sky))
            .semantics { contentDescription = "Your garden: $done of ${plants.size} plants in bloom" },
    ) {
        Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
            val w = size.width; val h = size.height
            // the sun or the moon rises as the page opens
            drawCircle(if (night) Color(0xFFE9E4F5) else Color(0xFFF7E9B5), 22.dp.toPx(), Offset(w * 0.78f, h * (0.62f - 0.18f * rise.value)), alpha = rise.value)
            val hill = Path().apply { moveTo(0f, h * 0.62f); cubicTo(w * 0.3f, h * 0.5f, w * 0.6f, h * 0.72f, w, h * 0.56f); lineTo(w, h); lineTo(0f, h); close() }
            drawPath(hill, Color(0xFF7A6FB0))
            val ground = Path().apply { moveTo(0f, h * 0.78f); cubicTo(w * 0.35f, h * 0.7f, w * 0.7f, h * 0.84f, w, h * 0.74f); lineTo(w, h); lineTo(0f, h); close() }
            drawPath(ground, Color(0xFF2F5A4B))
            val slot = w / plants.size
            grown.forEachIndexed { i, p -> plant(Offset(slot * (i + 0.5f), h * 0.84f), p * rise.value, p >= 0.999f, Garden.Moods[(i + 2) % Garden.Moods.size]) }
        }
        Column(Modifier.padding(20.dp)) {
            Text(
                if (name.isBlank()) greeting else "$greeting, $name",
                style = MaterialTheme.typography.displaySmall, color = Color.White,
                modifier = Modifier.clickable(onClickLabel = "Change your name", role = Role.Button, onClick = onName).heightIn(min = 48.dp),
            )
            Text(LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)), color = Color.White)
            Text(
                "$streak day${if (streak == 1) "" else "s"} in a row", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(50)).background(Color(0xCC1B1424)).padding(horizontal = 12.dp, vertical = 7.dp),
            )
        }
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = 10.dp)) {
            plants.forEach { (label, _) -> Text(label, Modifier.weight(1f), color = Color.White, fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1) }
        }
    }
}

/** One plant: a stem that grows with progress [p], two leaves, and a flower once the goal is reached. */
private fun DrawScope.plant(base: Offset, p: Float, bloom: Boolean, petal: Color) {
    val height = (18.dp.toPx() + 54.dp.toPx() * p)
    val top = Offset(base.x, base.y - height)
    val green = Color(0xFF7FCB8E)
    drawLine(green, base, top, 4.dp.toPx(), StrokeCap.Round)
    val leaf = 11.dp.toPx() * (0.5f + 0.5f * p)
    val mid = Offset(base.x, base.y - height * 0.45f)
    rotate(-35f, mid) { drawOval(green, Offset(mid.x - leaf * 2, mid.y - leaf / 2), Size(leaf * 2, leaf)) }
    rotate(35f, mid) { drawOval(green, Offset(mid.x, mid.y - leaf / 2), Size(leaf * 2, leaf)) }
    if (bloom) {
        val r = 7.dp.toPx()
        for (k in 0 until 5) rotate(k * 72f, top) { drawCircle(petal, r, Offset(top.x, top.y - r)) }
        drawCircle(Color(0xFFF7E9B5), r * 0.7f, top)
    } else drawCircle(green, 5.dp.toPx() * (0.6f + p), top)
}

/* ---------- Mood ---------- */

@Composable
private fun MoodCard(mood: Int?, onJournal: () -> Unit, onPick: (Int) -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("How do you feel?", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.weight(1f))
            TextButton(onClick = onJournal) { Text("Write a few lines") }
        }
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MOODS.forEachIndexed { i, label ->
                val on = mood == i
                val pop by animateFloatAsState(if (on) 1.14f else 1f, spring(Spring.DampingRatioMediumBouncy), label = "mood")
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) Garden.Surface2 else Color.Transparent)
                        .border(1.5.dp, if (on) Garden.Apricot else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable(role = Role.RadioButton) { onPick(i) }
                        .semantics { selected = on }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Canvas(Modifier.size(36.dp).scale(pop)) { face(i) }
                    Text(label, Modifier.padding(top = 6.dp), color = if (on) Garden.Text else Garden.Muted, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                }
            }
        }
    }
}

/** A mood face: the curve of the mouth carries the mood (0 rough .. 4 great). */
internal fun DrawScope.face(m: Int) {
    val u = size.width / 36f
    drawCircle(Garden.Moods[m], 16 * u, center)
    drawCircle(Color(0xFF2A1F37), 1.8f * u, Offset(12.5f * u, 15 * u))
    drawCircle(Color(0xFF2A1F37), 1.8f * u, Offset(23.5f * u, 15 * u))
    val c = listOf(-5f, -2.5f, 0f, 3f, 5.5f)[m]
    val mouth = Path().apply { moveTo(11.5f * u, (23 - c / 2) * u); quadraticTo(18 * u, (23 + c) * u, 24.5f * u, (23 - c / 2) * u) }
    drawPath(mouth, Color(0xFF2A1F37), style = Stroke(2 * u, cap = StrokeCap.Round))
}

/* ---------- Tiles ---------- */

@Composable
internal fun Panel(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, label: String? = null, content: @Composable () -> Unit) {
    val base = modifier.fillMaxWidth().then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier)
    val shape = RoundedCornerShape(22.dp)
    val body: @Composable () -> Unit = { Column(Modifier.padding(16.dp)) { content() } }
    if (onClick != null) Surface(onClick = onClick, modifier = base, shape = shape, color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border), content = body)
    else Surface(modifier = base, shape = shape, color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border), content = body)
}

@Composable
internal fun Bar(fraction: Float, color: Color) {
    val f by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600, easing = FastOutSlowInEasing), label = "bar")
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Garden.Surface2)) {
        Box(Modifier.fillMaxWidth(f).height(8.dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun Tile(title: String, tone: Color, value: String, unit: String, sub: String, fraction: Float, modifier: Modifier, onClick: () -> Unit) {
    Panel(modifier, onClick, "$title: $value $unit. $sub. Edit") {
        Text(title, color = tone, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = Garden.Text)
            if (unit.isNotEmpty()) Text(" $unit", color = Garden.Muted, fontFamily = FontFamily.Serif, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text(sub, color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.heightIn(min = 36.dp).padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
        Bar(fraction, tone)
    }
}

@Composable
private fun WaterTile(water: Float, goal: Float, pours: Int, modifier: Modifier, onEdit: () -> Unit, onAdd: () -> Unit) {
    Panel(modifier) {
        Column(Modifier.clickable(onClickLabel = "Edit water", role = Role.Button, onClick = onEdit).semantics(mergeDescendants = true) { contentDescription = "Water: ${litres(water)} of ${litres(goal)} litres. Edit" }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Jug(water / goal, pours, Modifier.width(64.dp).height(52.dp))
                Text("Water", color = Garden.Lilac, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp))
            }
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Bottom) {
                Text(litres(water), style = MaterialTheme.typography.headlineMedium, color = Garden.Text)
                Text(" L of ${litres(goal)} L", color = Garden.Muted, fontFamily = FontFamily.Serif, modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp).semantics { contentDescription = "Add a glass of water, 250 millilitres" }, border = BorderStroke(1.dp, Garden.Lilac)) {
            Text("+ 250 ml", color = Garden.Lilac, fontWeight = FontWeight.Bold)
        }
    }
}

/** A jug that shows today's level. Each time [pours] goes up, a glass lifts, tips over and pours into it. */
@Composable
private fun Jug(fraction: Float, pours: Int, modifier: Modifier) {
    val level by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(1100, delayMillis = if (pours > 0) 900 else 0, easing = FastOutSlowInEasing), label = "level")
    val t = remember { Animatable(0f) }
    LaunchedEffect(pours) { if (pours > 0) { t.snapTo(0f); t.animateTo(1f, tween(2600)); t.snapTo(0f) } }
    Canvas(modifier.clearAndSetSemantics { }) {
        val u = size.width / 88f
        val line = Garden.Lilac
        fun seg(a: Float, b: Float) = ((t.value - a) / (b - a)).coerceIn(0f, 1f)
        // jug body 38..72 x 22..68, handle on the right
        val body = Path().apply { addRoundRect(androidx.compose.ui.geometry.RoundRect(38 * u, 22 * u, 72 * u, 68 * u, CornerRadius(6 * u))) }
        val handle = Path().apply { moveTo(72 * u, 32 * u); lineTo(78 * u, 32 * u); quadraticTo(84 * u, 32 * u, 84 * u, 38 * u); lineTo(84 * u, 52 * u); quadraticTo(84 * u, 58 * u, 78 * u, 58 * u); lineTo(72 * u, 58 * u) }
        drawPath(handle, line.copy(alpha = 0.55f), style = Stroke(3 * u, cap = StrokeCap.Round))
        drawPath(body, line.copy(alpha = 0.08f))
        clipPath(body) { drawRect(Garden.Water, Offset(38 * u, (68 - 46 * level) * u), Size(34 * u, 46 * level * u)) }
        drawPath(body, line.copy(alpha = 0.6f), style = Stroke(2.5f * u))
        // the stream, while the glass is tipped
        val pouring = seg(0.36f, 0.44f) * (1f - seg(0.68f, 0.76f))
        if (pouring > 0f) drawLine(Garden.Water, Offset(43 * u, 19 * u), Offset(43 * u, (19 + 45 * seg(0.36f, 0.44f)) * u), 2.4f * u, StrokeCap.Round, alpha = pouring)
        // the glass: rests on the left, lifts, tips, returns
        val lift = seg(0.06f, 0.24f) * (1f - seg(0.72f, 0.9f)); val tip = seg(0.24f, 0.4f) * (1f - seg(0.7f, 0.9f))
        val gx = (14 + (30 - 14) * lift + (44 - 30) * tip) * u; val gy = (46 + (24 - 46) * lift + (12 - 24) * tip) * u
        val full = 1f - 0.95f * seg(0.36f, 0.68f) * (1f - seg(0.88f, 1f))
        rotate(100f * tip, Offset(gx, gy)) {
            val glass = Path().apply { moveTo(gx - 7 * u, gy); lineTo(gx + 7 * u, gy); lineTo(gx + 5.5f * u, gy + 22 * u); quadraticTo(gx + 5.5f * u, gy + 24 * u, gx + 3.5f * u, gy + 24 * u); lineTo(gx - 3.5f * u, gy + 24 * u); quadraticTo(gx - 5.5f * u, gy + 24 * u, gx - 5.5f * u, gy + 22 * u); close() }
            clipPath(glass) { drawRect(Garden.Water, Offset(gx - 7 * u, gy + (3 + 21 * (1 - full)) * u), Size(14 * u, 22 * u)) }
            drawPath(glass, line.copy(alpha = 0.75f), style = Stroke(1.8f * u))
        }
    }
}

/* ---------- Dialogs ---------- */

@Composable
internal fun NumberDialog(title: String, unit: String, current: Float?, min: Float, max: Float, decimals: Boolean, onDismiss: () -> Unit, onSave: (Float?) -> Unit) {
    var text by remember { mutableStateOf(current?.let { if (decimals) "%.1f".format(Locale.UK, it) else it.toInt().toString() } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Garden.Surface,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text, onValueChange = { text = it; error = null }, singleLine = true,
                label = { Text(unit.replaceFirstChar { it.uppercase() }) },
                keyboardOptions = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number),
                isError = error != null, supportingText = { error?.let { Text(it) } },
            )
        },
        confirmButton = {
            Button(onClick = {
                val v = text.replace(',', '.').toFloatOrNull()
                if (text.isBlank()) onSave(null)
                else if (v == null || v < min || v > max) error = "Enter a number between ${whole(min)} and ${whole(max)}"
                else onSave(v)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun TextDialog(title: String, current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Garden.Surface,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it.take(24) }, singleLine = true, label = { Text("Used in the greeting") }) },
        confirmButton = { Button(onClick = { onSave(text) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Days in a row, ending today or yesterday, on which you ticked or logged anything. */
private fun streak(store: Store, day: String): Int {
    fun active(d: String) = store.active(d)
    var d = LocalDate.parse(day); if (!active(d.toString())) d = d.minusDays(1)
    var n = 0; while (n < 400 && active(d.toString())) { n++; d = d.minusDays(1) }
    return n
}
