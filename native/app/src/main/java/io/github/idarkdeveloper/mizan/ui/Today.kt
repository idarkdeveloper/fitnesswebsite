package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.semantics.heading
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
import androidx.compose.runtime.saveable.rememberSaveable
import io.github.idarkdeveloper.mizan.data.sunTimes
import io.github.idarkdeveloper.mizan.data.prayerCfg
import io.github.idarkdeveloper.mizan.data.careTimes
import io.github.idarkdeveloper.mizan.data.dayTotals
import io.github.idarkdeveloper.mizan.data.targets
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
import androidx.activity.compose.BackHandler
import io.github.idarkdeveloper.mizan.data.average7
import io.github.idarkdeveloper.mizan.data.firstOf
import io.github.idarkdeveloper.mizan.data.latestOn
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.weeklyRate
import io.github.idarkdeveloper.mizan.data.weighIns
import java.time.LocalDate
import kotlin.math.abs
import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.goalPlan
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.with
import io.github.idarkdeveloper.mizan.data.shiftOn
import io.github.idarkdeveloper.mizan.data.healthDenied
import io.github.idarkdeveloper.mizan.data.watchText
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal val MOODS = listOf("Rough", "Low", "Okay", "Good", "Great")

private fun litres(ml: Float): String = (ml / 1000f).let { if (it % 1f == 0f) it.toInt().toString() else "%.2f".format(Locale.UK, it).trimEnd('0') }
private fun sleepText(min: Float): String = "${(min / 60).toInt()}h ${(min % 60).toInt().toString().padStart(2, '0')}m"
private fun kg(v: Float): String = "%.1f".format(Locale.UK, v)
private fun whole(v: Float): String = "%,d".format(Locale.UK, v.toInt())

/** Today: the garden, the day, the workout and the numbers you log most (the web app's Today). */
@Composable
fun TodayScreen(store: Store, content: Content, onRoutine: () -> Unit, onWorkout: (start: Boolean) -> Unit, onJournal: () -> Unit,
    /** Refreshes the forecast; the app passes Store.weatherLoad, tests leave it so nothing goes to the network. */ loadWeather: suspend () -> Unit = {}) {
    val day = todayKey()
    LaunchedEffect(Unit) { loadWeather() }
    val water = store.get(day, "water") ?: 0f
    val steps = store.get(day, "steps")
    val sleep = store.get(day, "sleep")
    val weight = store.get(day, "weight")
    val journal = store.life("j:$day") ?: org.json.JSONObject()
    val mood = if (journal.has("mood")) journal.optInt("mood") else null
    var naming by remember { mutableStateOf(false) }
    var streakInfo by rememberSaveable { mutableStateOf(false) }
    var pours by remember { mutableIntStateOf(0) }
    var food by rememberSaveable { mutableStateOf<String?>(null) }
    var log by rememberSaveable { mutableStateOf<String?>(null) }       // a Daily log route
    var inner by rememberSaveable { mutableStateOf<String?>(null) }     // "plan", "routine", "intro", "grocery:<week>"
    var picked by rememberSaveable { mutableStateOf<String?>(null) }    // the day picked in the week strip
    val selected = picked?.takeIf { it >= LocalDate.parse(day).minusDays(5).toString() && it <= LocalDate.parse(day).plusDays(1).toString() } ?: day
    val scroll = rememberScrollState()          // kept here, so coming back from an inner screen lands where you were
    food?.let { route -> FoodPages(store, content, day, route) { food = it }; return }
    log?.let { route -> TrackScreen(store, content, route) { log = null }; return }
    val training = content.training(store)
    if (inner == "account") { BackHandler { inner = null }; AccountScreen(store, remember(content) { Cloud(content.syncUrl, content.syncKey) }) { inner = null }; return }
    if (inner == "report") { WeekReportScreen(store, content) { inner = null }; return }
    inner?.let { route ->
        val back = { inner = null }
        BackHandler { if (route.startsWith("care:")) inner = "care" else back() }
        MealPage {
            when {
                route == "plan" -> PlanPage(store, content, day, back) { inner = "routine" }
                route == "routine" -> RoutinePicker(training, back)
                route == "intro" -> IntroPage(store, back)
                route == "health" -> HealthPage(store, content, back)
                route == "fasting" -> FastingScreen(store, content, back)
                route == "prayers" -> PrayersScreen(store, content, back)
                route == "city" -> PrayerView(store, content, back)
                route == "care" -> SelfCarePage(store, content, day, back) { inner = "care:$it" }
                route.startsWith("care:") -> content.care(store).routine(route.removePrefix("care:"))
                    ?.let { CareRoutineView(store, content, it, day) { inner = "care" } } ?: back()
                else -> GroceryPage(store, content, day, route.substringAfter(':').toIntOrNull() ?: 0, back)
            }
        }
        return
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).pagePadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val session = training.session(day)
        val meals = content.meals(day, store)
        val care = content.care(store).forDay(day)
        val streak = training.streak()
        GardenHero(
            name = store.name,
            plants = listOfNotNull(
                if (session.isNotEmpty()) "Workout" to (if (training.didWorkout(day)) 1f else 0f) else null,
                // in bloom at 90 % of the calorie target, as on the web; without a target, by the planned meals
                "Food" to (store.targets(day)?.let { (store.dayTotals(day).kcal / (it.kcal * 0.9)).toFloat() }
                    ?: if (meals.isEmpty()) 0f else meals.count { isDone(store, day, "meal:${it.slot}") } / meals.size.toFloat()),
                "Water" to (water / store.waterGoal),
                "Steps" to ((steps ?: 0f) / store.stepGoal),
                "Sleep" to ((sleep ?: 0f) / store.sleepGoal),
                if (care.isNotEmpty()) "Care" to care.count { isDone(store, day, "care:${it.id}") } / care.size.toFloat() else null,
            // and one plant for each of your first three habits
            ) + store.lifeList("hab:").take(3).map { (id, h) -> h.str("name").split(' ').first().take(8) to (if (store.get(day, "rt:hab:$id") == 1f) 1f else 0f) },
            streak = streak.current,
            climate = climateLine(store),
            onName = { naming = true },
            onStreak = { streakInfo = !streakInfo },
            onCare = { inner = "care" },
            sun = remember(day, store.prayerCfg()?.toString()) { content.prayer.sunTimes(java.time.LocalDate.now(), store.prayerCfg()) },
        )
        if (streakInfo) Panel {
            Text("Activity streak", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            Text("Your streak counts consecutive scheduled training days with a logged workout. Rest days are skipped, so they never break it.", color = Garden.Text)
            Text("Current: ${streak.current} · Best: ${streak.best}", color = Garden.Muted, modifier = Modifier.padding(top = 6.dp))
        }
        TodayBanners(store, content)          // a new build, and a workout still waiting
        planBanner(store, day)?.let { (text, week) ->
            Banner(Sym.Bell, text) { OutlinedButton(onClick = { inner = "grocery:$week" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Groceries") } }
        }
        ReportBanner(store, training, day) { inner = "report" }
        FastCard(store, content, day, onFasting = { inner = "fasting" }, onCity = { inner = "city" })
        // The workout comes straight after the garden, so "Start workout" is on the first screen.
        WorkoutCard(
            store, content, selected, day,
            // a past day is logged under its own date
            onStart = { if (selected == day) onWorkout(true) else { if (store.draft == null) training.start(selected); onWorkout(false) } },
            onExercise = { exerciseLink = it; onWorkout(false) },
            onRoutine = { inner = "routine" },
            onWalk = { log = "edit:steps:$day" },
        )
        WeekStrip(training, day, selected) { picked = it }
        PrayerCard(store, content, day, onOpen = { inner = "prayers" })
        MyDayCard(store, content, day, onRoutine)
        val written = journal.str("text").isNotBlank() || (journal.optJSONArray("good")?.let { a -> (0 until a.length()).any { a.optString(it).isNotBlank() } } == true)
        MoodCard(mood, if (written) "Today's entry" else "Write a few lines", onJournal) { m ->
            store.lifePut("j:$day", journal.with("mood" to if (mood == m) null else m))
            if (mood != m) Toasts.show("Feeling ${MOODS[m].lowercase()}: noted")
        }
        store.goalPlan()?.let { PlanCard(store, it, day) { inner = "plan" } }
        IntroRow(store) { inner = "intro" }
        AccountOffer(store, content) { inner = "account" }

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (selected == day) "Today at a glance" else "Log", style = MaterialTheme.typography.titleLarge, color = Garden.Text, modifier = Modifier.semantics { heading() }.weight(1f))
            TextButton(onClick = { log = "trends:steps" }) { Text("Trends") }
            TextButton(onClick = { log = "tab:food" }) { Text("Daily log") }
        }
        // Food: what you ate against your target, and the planned meals ticked as you eat them
        FoodCard(store, content, day, planTicks = true) { food = it }
        val weights = store.weighIns()
        val latest = store.latestOn("weight", day)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val goal = store.goalWeight
            val current = average7(weights, LocalDate.parse(day)) ?: latest?.second
            val start = store.firstOf("weight")?.second
            val rate = weeklyRate(weights, LocalDate.parse(day))
            val facts = listOfNotNull(
                rate?.takeIf { abs(it) >= 0.05f }?.let { "${if (it < 0) "↓" else "↑"} ${kg(abs(it))} kg a week" },
                if (goal != null && current != null && current - goal > 0.05f) "${kg(current - goal)} kg to goal" else null,
            ).joinToString(" · ")
            Tile(
                "Weight", Garden.Apricot, (weight ?: latest?.second)?.let { kg(it) } ?: "–", if (latest != null) "kg" else "",
                when {
                    latest == null -> if (goal != null) "Not logged · goal ${kg(goal)} kg" else "Not logged"
                    facts.isNotEmpty() -> facts
                    weight != null -> "Logged today"
                    else -> "Last: ${shortDate(latest.first)}"
                },
                if (goal != null && start != null && current != null && start > goal) (start - current) / (start - goal) else 0f, Modifier.weight(1f),
            ) { log = "edit:weight:$day" }
            Tile(
                "Steps", Garden.Lilac, steps?.let { whole(it) } ?: "–", "/ ${whole(store.stepGoal)}",
                when {
                    steps == null -> "Not logged · goal ${whole(store.stepGoal)}"
                    steps >= store.stepGoal -> "Goal reached"
                    else -> "${whole(store.stepGoal - steps)} to go today"
                },
                (steps ?: 0f) / store.stepGoal, Modifier.weight(1f),
            ) { log = "edit:steps:$day" }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tile(
                "Sleep", Garden.Apricot, sleep?.let { sleepText(it) } ?: "–", "",
                when {
                    sleep == null -> if (store.healthConnected && "sleep" in store.healthDenied()) "allow in Health Connect" else "Not logged · goal ${sleepText(store.sleepGoal)}"
                    sleep < store.sleepGoal -> "Below target · ${sleepText(store.sleepGoal)}"
                    else -> "Target reached · ${sleepText(store.sleepGoal)}"
                },
                (sleep ?: 0f) / store.sleepGoal, Modifier.weight(1f), warn = sleep != null && sleep < store.sleepGoal,
            ) { log = "edit:sleep:$day" }
            WaterTile(water, store.waterGoal, pours, Modifier.weight(1f), onEdit = { log = "edit:water:$day" }) { addWater(store, day); pours++ }
        }
        if (store.healthConnected) WatchLine(store, day) { inner = "health" }
        Spacer(Modifier.height(8.dp))
    }

    if (naming) TextSheet("Your first name", store.name, onDismiss = { naming = false }) { store.rename(it); naming = false }
}

/** What the watch recorded today, and when it was read (the web app's watch line). */
@Composable
private fun WatchLine(store: Store, day: String, onOpen: () -> Unit) {
    val watch = store.watchText(day)
    val title = if (watch.isEmpty()) "Steps, sleep and weight come from Samsung Health" else "Watch today: $watch"
    val sub = "Health Connect · synced ${healthAgo(store.healthState.optString("last"))}"
    RowGroup(listOf({ ListRow(title, sub, onOpen) { Chevron() } }))
}

/** "Self-care & home" (the web app's careCard): today's routines with their ticks, opened from the Care plant. */
@Composable
internal fun SelfCarePage(store: Store, content: Content, day: String, back: () -> Unit, onOpen: (String) -> Unit) {
    val times = careTimes(store, content, day); val care = content.care(store); val list = times.keys.mapNotNull { care.routine(it) }
    val shift = content.shifts[store.shiftOn(day)]
    val weekend = LocalDate.parse(day).dayOfWeek.value >= 6
    ScreenHeader("Self-care & home", shift?.let { "${it.name} · timed around it" } ?: if (weekend) "Weekend: deeper care, laundry and cleaning" else "Day off", back)
    Text("${list.count { isDone(store, day, "care:${it.id}") }} of ${list.size} done", color = Garden.Muted, fontSize = TextSize.Label)
    RowGroup(list.map { r ->
        {
            val on = isDone(store, day, "care:${r.id}")
            val kind = r.kind.ifEmpty { if ("hair" in r.id) "Hair" else if ("beard" in r.id) "Beard" else "Skin" }
            Row(Modifier.fillMaxWidth().padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Checkbox) { tickCare(store, content, day, r.id, if (on) 0 else r.full) }
                        .semantics(mergeDescendants = true) { contentDescription = "${r.title}: ${if (on) "done, tap to undo" else "mark done"}" },
                    contentAlignment = Alignment.Center,
                ) { Tick(on) }
                Row(Modifier.weight(1f).clickable(role = Role.Button) { onOpen(r.id) }.heightIn(min = 56.dp).padding(start = 6.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(r.whenText(times), color = Garden.Lilac, fontFamily = FontFamily.Serif, fontSize = TextSize.Label)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(r.title, color = if (on) Garden.Muted else Garden.Text, fontSize = TextSize.Row, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                            if (!r.title.startsWith(kind)) Text(kind, color = Garden.Text, fontSize = TextSize.Tiny, modifier = Modifier.clip(CircleShape).background(Garden.Surface2).padding(horizontal = 8.dp, vertical = 2.dp))
                        }
                        if (r.sub.isNotEmpty()) Text(r.sub, color = Garden.Muted, fontSize = TextSize.Label)
                    }
                    Chevron()
                }
            }
        }
    })
}

/* ---------- Mood ---------- */

@Composable
private fun MoodCard(mood: Int?, link: String, onJournal: () -> Unit, onPick: (Int) -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("How do you feel?", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() }.weight(1f))
            TextButton(onClick = onJournal) { Text(link) }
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
                    Text(label, Modifier.padding(top = 6.dp), color = if (on) Garden.Text else Garden.Muted, fontSize = TextSize.Small, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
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
    val f = rememberGrown(fraction.coerceIn(0f, 1f))
    Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(Garden.Surface2)) {
        Box(Modifier.fillMaxWidth(f).height(8.dp).clip(CircleShape).background(color))
    }
}

@Composable
private fun Tile(title: String, tone: Color, value: String, unit: String, sub: String, fraction: Float, modifier: Modifier, warn: Boolean = false, onClick: () -> Unit) {
    Panel(modifier, onClick, "$title: $value $unit. $sub. Edit") {
        Text(title, color = tone, fontWeight = FontWeight.Bold)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = Garden.Text, modifier = Modifier.popOnChange(value))
            if (unit.isNotEmpty()) Text(" $unit", color = Garden.Muted, fontFamily = FontFamily.Serif, modifier = Modifier.padding(bottom = 3.dp))
        }
        Text(sub, color = if (warn) Garden.Warn else Garden.Muted, fontWeight = if (warn) FontWeight.Bold else null, fontSize = TextSize.Small, modifier = Modifier.heightIn(min = 36.dp).padding(top = 4.dp))
        Spacer(Modifier.height(8.dp))
        Bar(fraction, tone)
    }
}

@Composable
internal fun WaterTile(water: Float, goal: Float, pours: Int, modifier: Modifier, onEdit: () -> Unit, onAdd: () -> Unit) {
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

/* ---------- Editors ---------- */

@Composable
internal fun NumberSheet(title: String, unit: String, current: Float?, min: Float, max: Float, decimals: Boolean, onDismiss: () -> Unit, onSave: (Float?) -> Unit) {
    var text by remember { mutableStateOf(current?.let { if (decimals) "%.1f".format(Locale.UK, it) else it.toInt().toString() } ?: "") }
    var error by remember { mutableStateOf<String?>(null) }
    EditSheet(title, onDismiss) {
        OutlinedTextField(
            value = text, onValueChange = { text = it; error = null }, singleLine = true, modifier = Modifier.fillMaxWidth(),
            label = { Text(unit.replaceFirstChar { it.uppercase() }) },
            keyboardOptions = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number),
            isError = error != null, supportingText = { error?.let { Text(it) } },
        )
        BigButton("Save") {
            val v = text.replace(',', '.').toFloatOrNull()
            if (text.isBlank()) onSave(null)
            else if (v == null || v < min || v > max) error = "Enter a number between ${whole(min)} and ${whole(max)}"
            else onSave(v)
        }
    }
}

@Composable
internal fun TextSheet(title: String, current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(current) }
    EditSheet(title, onDismiss) {
        OutlinedTextField(value = text, onValueChange = { text = it.take(40) }, singleLine = true, label = { Text("Used in the greeting") }, modifier = Modifier.fillMaxWidth())
        BigButton("Save") { onSave(text) }
    }
}
