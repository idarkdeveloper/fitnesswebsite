package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.BodyFields
import io.github.idarkdeveloper.mizan.data.CompField
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.average7
import io.github.idarkdeveloper.mizan.data.fatMass
import io.github.idarkdeveloper.mizan.data.firstOf
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.latestOn
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.waistHip
import io.github.idarkdeveloper.mizan.data.weeklyRate
import io.github.idarkdeveloper.mizan.data.weighIns
import io.github.idarkdeveloper.mizan.data.weightTrend
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/*
 * The web app's "Daily log" (#/track): Food, Body and Steps & sleep for any day, the editors and the trends.
 * Every screen is an inner screen with a route:
 *   "" (the log) · "tab:<food|body|habits>" · "edit:<weight|steps|sleep|water>:<day>" · "trends:<field>"
 *   "comp:<day>" · "compHistory" · "measure:<day>" · "one:<field>:<day>" · "measureHistory"
 *   "add" · "barcode" · "nutrients" · "targets" · "history" (food)
 */

private val DAY_MONTH = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
private val TABS = listOf("food", "body", "habits")

private fun one(v: Float) = "%.1f".format(Locale.UK, v)
private fun whole(v: Float) = "%,d".format(Locale.UK, Math.round(v))
private fun sleepTime(min: Float) = "${(min / 60).toInt()}h ${"%02d".format(Math.round(min % 60))}m"
private fun litres(ml: Float) = "%.2f".format(Locale.UK, ml / 1000f).trimEnd('0').trimEnd('.')
private fun round1(v: Double) = (Math.round(v * 10) / 10.0).toFloat()
private fun back(day: String, days: Long) = LocalDate.parse(day).minusDays(days).toString()
private fun savedFor(day: String) = if (day == todayKey()) "Saved" else "Saved for ${shortDate(day)}"
private fun yearToo(day: String) = shortDate(day) + if (day.take(4) != todayKey().take(4)) " ${day.take(4)}" else ""

/** [start] is the route it opens on; [close] leaves the Daily log (back to Today). */
@Composable
internal fun TrackScreen(store: Store, content: Content, start: String, close: () -> Unit) {
    var stack by rememberSaveable(start) { mutableStateOf(start) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }     // the day on screen, null = today
    var tab by rememberSaveable { mutableStateOf(start.removePrefix("tab:").takeIf { it in TABS } ?: "food") }
    val today = todayKey()
    val day = picked?.takeIf { it < today } ?: today
    val routes = stack.split('\n')
    val route = routes.last()
    fun open(r: String) { stack = stack + "\n" + r }
    fun pop() { if (routes.size > 1) stack = routes.dropLast(1).joinToString("\n") else close() }
    BackHandler { pop() }
    val scroll = rememberScrollState()          // kept here, so coming back from an editor lands where you were

    val parts = route.split(':')
    when (parts[0]) {
        "add", "barcode", "nutrients", "targets" -> FoodPages(store, content, day, route) { next -> if (next == null) pop() else stack = (routes.dropLast(1) + next).joinToString("\n") }
        "health" -> MealPage { HealthPage(store, content, ::pop) }
        "history" -> MealPage { FoodHistory(store, day, ::pop) { picked = it.takeIf { d -> d < today }; tab = "food"; pop() } }
        "edit" -> MealPage { key(route) { EditView(store, parts[1], parts[2], ::pop, health = { open("health") }) { open("trends:${parts[1]}") } } }
        "trends" -> MealPage { TrendsView(store, parts[1], ::pop, onTab = { stack = (routes.dropLast(1) + "trends:$it").joinToString("\n") }) { f, d -> open("edit:$f:$d") } }
        "comp" -> MealPage { key(route) { CompView(store, content.body, parts[1], ::pop) { open("compHistory") } } }
        "compHistory" -> MealPage { CompHistory(store, content.body, ::pop) { open("comp:$it") } }
        "measure" -> MealPage { key(route) { MeasureView(store, content.body, parts[1], ::pop) { open("measureHistory") } } }
        "one" -> MealPage { key(route) { OneMeasure(store, content.body, parts[1], parts[2], ::pop) } }
        "measureHistory" -> MealPage { MeasureHistory(store, content.body, ::pop) { open("measure:$it") } }
        else -> MealPage(scroll) {
            ScreenHeader("Daily log", "", ::pop)
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { picked = back(day, 1) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous day", tint = Garden.Text) }
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (day == today) "Today" else shortDate(day), color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        if (day == today) Text(shortDate(day), color = Garden.Muted, fontSize = 14.sp)
                        else TextButton(onClick = { picked = null }) { Text("Back to today") }
                    }
                    IconButton(enabled = day < today, onClick = { picked = back(day, -1).takeIf { it < today } }) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next day", tint = if (day < today) Garden.Text else Garden.Border)
                    }
                }
            }
            val p = store.hp()
            if (p.str("sex").isEmpty() || p.optDouble("age", 0.0) == 0.0 || p.optDouble("height", 0.0) == 0.0) Panel {
                Text("Set your targets", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                Text("Add your age, height and goal weight, and Mizan works out a daily calorie and protein target for you.", color = Garden.Muted, modifier = Modifier.padding(vertical = 8.dp))
                OutlinedButton(onClick = { open("targets") }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Set up targets") }
            }
            Segmented(listOf("Food", "Body", "Steps & sleep"), TABS.indexOf(tab)) { tab = TABS[it] }
            when (tab) {
                "food" -> FoodTab(store, content, day, ::open)
                "body" -> BodyTab(store, content.body, day, ::open)
                else -> HabitsTab(store, day, ::open)
            }
            val t = store.targets(day)
            val goal = store.goalWeight
            RowGroup(listOf({
                ListRow("Targets & body profile", t?.let { "${whole(it.kcal.toFloat())} kcal a day" + (goal?.let { g -> " · goal ${one(g)} kg" } ?: " · no goal weight yet") } ?: "Not set up yet", { open("targets") }) { Chevron() }
            }))
            val learned = t?.learned
            Text(
                (if (learned != null) "Your target is learned from your own logs: you burn about ${whole(learned.tdee.toFloat())} kcal a day (${learned.days} logged days, ${learned.weighIns} weigh-ins)."
                else "Targets start from the Mifflin–St Jeor formula and adjust themselves once you've logged food and weight for 2–3 weeks.") + " Check with a doctor before big changes to your diet or exercise.",
                color = Garden.Muted, fontSize = 13.sp,
            )
        }
    }
}

/* ---------- Food ---------- */

@Composable
private fun FoodTab(store: Store, content: Content, day: String, open: (String) -> Unit) {
    FoodCard(store, content, day, planTicks = false) { open(it) }
    val meals = content.meals(day, store)
    if (meals.isNotEmpty()) {
        GroupLabel(if (day == todayKey()) "Today's plan" else "Plan for ${shortDate(day)}")
        RowGroup(meals.map { m ->
            {
                val on = isDone(store, day, "meal:${m.slot}")
                ListRow(m.slot, m.title, done = on, onClick = { toggleMeal(store, content, day, m.slot) }, leading = { Tick(on) }) { Text("${thousands(m.kcal)} kcal", color = Garden.Muted, fontSize = 14.sp) }
            }
        })
    }
    RowGroup(listOf({ ListRow("History", "Calories and protein, last 14 days", { open("history") }) { Chevron() } }))
}

/* ---------- Body ---------- */

@Composable
private fun CardHead(title: String, sub: String = "", actions: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Garden.Text)
            if (sub.isNotEmpty()) Text(sub, color = Garden.Muted, fontSize = 13.sp)
        }
        actions()
    }
}

@Composable
private fun SmallButton(text: String, label: String = text, onClick: () -> Unit) =
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label }) { Text(text, fontWeight = FontWeight.Bold) }

@Composable
private fun BodyTab(store: Store, body: BodyFields, day: String, open: (String) -> Unit) {
    val d = LocalDate.parse(day)
    val weights = store.weighIns()
    val w = store.get(day, "weight")
    val avg = average7(weights, d)
    val current = avg ?: store.latestOn("weight", day)?.second
    val toGo = if (store.goalWeight != null && current != null) current - store.goalWeight!! else null
    var table by rememberSaveable { mutableStateOf(false) }
    Panel {
        CardHead("Weight") {
            SmallButton("Trends", "Weight trends") { open("trends:weight") }
            SmallButton(if (w != null) "Edit" else "Log weight") { open("edit:weight:$day") }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(w?.let { one(it) } ?: "–", style = MaterialTheme.typography.displaySmall, color = if (w != null) Garden.Apricot else Garden.Muted)
            Text(if (w != null) "  kg${if (day == todayKey()) " today" else ""}" else "  Not weighed ${if (day == todayKey()) "today" else "this day"}", color = Garden.Muted, modifier = Modifier.padding(bottom = 6.dp))
        }
        val facts = listOfNotNull(avg?.let { "7-day average ${one(it)} kg" }, toGo?.let { if (it > 0.05f) "${one(it)} kg to goal" else "Goal reached" })
        if (facts.isNotEmpty()) Text(facts.joinToString(" · "), color = Garden.Text)
        Text(weightTrend(weeklyRate(weights, d), toGo, d), color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 6.dp))
        WeightChart(weights, d, store.goalWeight)
        val rows = (0L..29L).map { d.minusDays(it) }.filter { it in weights }
        if (rows.size >= 2) {
            SmallButton(if (table) "Hide the table" else "Show as table") { table = !table }
            if (table) {
                TableRow("Date", "Weight", "7-day avg", true)
                rows.forEach { TableRow(DAY_MONTH.format(it), "${one(weights.getValue(it))} kg", average7(weights, it)?.let { a -> "${one(a)} kg" } ?: "–") }
            }
        }
    }
    CompCard(store, body, day, open)
    MeasureCard(store, body, day, open)
}

@Composable
private fun TableRow(a: String, b: String, c: String, head: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp).semantics(mergeDescendants = true) {}) {
        listOf(a, b, c).forEach { Text(it, Modifier.weight(1f), color = if (head) Garden.Muted else Garden.Text, fontSize = 14.sp, fontWeight = if (head) FontWeight.Bold else FontWeight.Normal) }
    }
}

/** "+1.2", "−0.4" or "no change" since the first entry; nothing while there is only one day. */
private fun change(now: Pair<String, Float>?, first: Pair<String, Float>?, whole: Boolean = false): Pair<String, Float>? {
    if (now == null || first == null || first.first == now.first) return null
    val diff = now.second - first.second
    if (abs(diff) < 0.05f) return "no change" to 0f
    return "${if (diff > 0) "+" else "−"}${if (whole) Math.round(abs(diff)).toString() else one(abs(diff))}" to diff
}

@Composable
private fun ValueTile(label: String, value: String, unit: String, diff: Pair<String, Float>?, lowerIsBetter: Boolean, modifier: Modifier, onClick: (() -> Unit)? = null, spoken: String? = null, selected: Boolean = false) {
    val good = diff != null && diff.second != 0f && (diff.second < 0) == lowerIsBetter
    Column(
        modifier.clip(RoundedCornerShape(14.dp)).background(Garden.Surface2)
            .border(1.5.dp, if (selected) Garden.Apricot else Color.Transparent, RoundedCornerShape(14.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { if (spoken != null) contentDescription = spoken }
            .heightIn(min = 56.dp).padding(10.dp),
    ) {
        Text(label, color = Garden.Muted, fontSize = 12.sp, maxLines = 1)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1)
            if (unit.isNotEmpty() && value != "–") Text(" $unit", color = Garden.Muted, fontSize = 12.sp, maxLines = 1)
        }
        if (diff != null) Text(diff.first, color = if (good) Garden.Leaf else Garden.Muted, fontSize = 12.sp, maxLines = 1)
    }
}

@Composable
private fun CompCard(store: Store, body: BodyFields, day: String, open: (String) -> Unit) {
    val (bodyfat, muscle, visceral) = Triple(body.comp[0], body.comp[1], body.comp[2])
    val bf = store.latestOn("bodyfat", day); val mu = store.latestOn("muscle", day); val vi = store.latestOn("visceral", day)
    val more = body.compMore.mapNotNull { f -> store.latestOn(f.key, day)?.let { f to it } }
    val any = bf != null || mu != null || vi != null || more.isNotEmpty()
    val first = (body.comp + body.compMore).mapNotNull { store.firstOf(it.key)?.first }.minOrNull()
    Panel {
        CardHead("Body fat & muscle", if (first != null) "Latest · change since first reading (${LocalDate.parse(first).format(DAY_MONTH)})" else "From your smart scale") {
            if (any) SmallButton("Trends", "Body fat trends") { open("compHistory") }
            SmallButton("Log", "Log body fat and muscle") { open("comp:$day") }
        }
        if (!any) {
            Text("Log body fat %, muscle mass and visceral fat from your smart scale. Losing fat while muscle holds steady is the goal, even in weeks the weight barely moves.", color = Garden.Muted, fontSize = 14.sp)
            return@Panel
        }
        val fm = store.fatMass(bf); val fm0 = store.fatMass(store.firstOf("bodyfat"))
        fun tile(f: CompField, now: Pair<String, Float>?): @Composable (Modifier) -> Unit = { m ->
            ValueTile(f.label, now?.let { if (f.whole) Math.round(it.second).toString() else one(it.second) } ?: "–", f.unit, change(now, store.firstOf(f.key), f.whole), f.lowerIsBetter, m)
        }
        val tiles = listOf<@Composable (Modifier) -> Unit>(
            tile(bodyfat, bf),
            { m -> ValueTile("Fat mass", fm?.let { one(it.second) } ?: "–", "kg", change(fm, fm0), true, m) },
            tile(muscle, mu), tile(visceral, vi),
        ) + more.map { (f, v) -> tile(f, v) }
        tiles.chunked(2).forEach { pair ->
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { it(Modifier.weight(1f)) }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        CompChart(store)
        Text((if (vi != null && vi.second > 12) "Visceral fat (around the organs) is 1–12 on most scales when healthy; it usually falls first with a steady deficit and daily walking. " else "") +
            "Weigh in the morning, before eating or drinking, and watch the trend: the scale's estimates swing with water.", color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
    }
}

/** Body fat % over every reading (needs 2 or more), with muscle mass as a dashed second line on its own scale. */
@Composable
private fun CompChart(store: Store) {
    val bf = store.series("bodyfat", "0000", "9999")
    if (bf.size < 2) return
    val mu = store.series("muscle", bf.first().first, "9999")
    val x0 = LocalDate.parse(bf.first().first).toEpochDay(); val x1 = LocalDate.parse(bf.last().first).toEpochDay()
    val fat = Garden.Apricot; val lean = Garden.Lilac
    val spoken = "Body fat from ${one(bf.first().second)}% on ${shortDate(bf.first().first)} to ${one(bf.last().second)}% on ${shortDate(bf.last().first)}" +
        (if (mu.size > 1) "; muscle mass from ${one(mu.first().second)} to ${one(mu.last().second)} kg" else "") + "."
    Canvas(Modifier.fillMaxWidth().height(90.dp).padding(top = 12.dp).clearAndSetSemantics { contentDescription = spoken }) {
        val p = 4.dp.toPx()
        fun line(s: List<Pair<String, Float>>, color: Color, dashed: Boolean) {
            val lo = s.minOf { it.second }; val span = maxOf(s.maxOf { it.second } - lo, 1f)
            val pts = s.map { (d, v) -> Offset(p + (LocalDate.parse(d).toEpochDay() - x0).toFloat() / maxOf(1, x1 - x0) * (size.width - 2 * p), p + (1 - (v - lo) / span) * (size.height - 2 * p)) }
            val path = Path(); pts.forEachIndexed { i, o -> if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
            drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = if (dashed) androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f, 10f)) else null))
            pts.forEach { drawCircle(color, 3.dp.toPx(), it) }
        }
        if (mu.size > 1) line(mu, lean, true)
        line(bf, fat, false)
    }
    Row(Modifier.fillMaxWidth()) {
        Text(LocalDate.parse(bf.first().first).format(DAY_MONTH), color = Garden.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(LocalDate.parse(bf.last().first).format(DAY_MONTH), color = Garden.Muted, fontSize = 12.sp)
    }
    Text("Solid: body fat %" + if (mu.size > 1) " · Dashed: muscle mass" else "", color = Garden.Muted, fontSize = 13.sp)
}

@Composable
private fun MeasureCard(store: Store, body: BodyFields, day: String, open: (String) -> Unit) {
    val any = body.measures.any { store.latestOn(it.first, day) != null }
    Panel {
        CardHead("Measurements") {
            SmallButton("Trends", "Measurement trends") { open("measureHistory") }
            SmallButton("Log", "Log measurements") { open("measure:$day") }
        }
        Text(if (any) "Latest, and change since your first entry. Tap one to update it." else "Measure every week or two, same time of day. Waist keeps going down even in weeks when the scale doesn’t. Tap a part to start.", color = Garden.Muted, fontSize = 14.sp)
        @Composable fun tile(f: String, m: Modifier) {
            val l = store.latestOn(f, day); val label = body.labels[f] ?: f
            ValueTile(label, l?.let { one(it.second) } ?: "–", "cm", change(l, store.firstOf(f)), true, m, { open("one:$f:$day") },
                "$label: ${l?.let { "${one(it.second)} centimetres" } ?: "not measured"}. Edit")
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { body.left.forEach { tile(it, Modifier.fillMaxWidth()) } }
            Figure(body, null, Modifier.width(96.dp).height(380.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) { body.right.forEach { tile(it, Modifier.fillMaxWidth()) } }
        }
        if (store.firstOf("forearmL") != null || store.firstOf("forearm") != null) Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tile("forearmL", Modifier.weight(1f)); tile("forearm", Modifier.weight(1f))
        }
        val waist = store.latestOn("waist", day); val hips = store.latestOn("hips", day)
        if (waist != null && hips != null) Ratio(store, waist.second, hips.second)
    }
}

/** The body figure from the web app, with the band of [selected] marked. */
@Composable
private fun Figure(body: BodyFields, selected: String?, modifier: Modifier) {
    val path = remember(body) { PathParser().parsePathString(body.figure).toPath() }
    val fill = Garden.Surface2; val line = Garden.Muted; val mark = Garden.Apricot
    Canvas(modifier.clearAndSetSemantics { }) {
        val s = minOf(size.width / 60f, size.height / 160f)
        translate((size.width - 60 * s) / 2, (size.height - 160 * s) / 2) {
            scale(s, s, Offset.Zero) {
                drawCircle(fill, 8f, Offset(30f, 11f)); drawPath(path, fill)
                drawCircle(line, 8f, Offset(30f, 11f), style = Stroke(0.8f)); drawPath(path, line, style = Stroke(0.8f))
                body.band[selected]?.let { b -> drawLine(mark, Offset(b.x1, b.y), Offset(b.x2, b.y), 3f, StrokeCap.Round) }
            }
        }
    }
}

@Composable
private fun Ratio(store: Store, waist: Float, hips: Float) {
    val female = store.hp().str("sex") == "female"
    val r = waistHip(waist, hips, female)
    val ratio = "%.2f".format(Locale.UK, r.ratio)
    Column(Modifier.padding(top = 14.dp).semantics(mergeDescendants = true) { contentDescription = "Waist-hip ratio $ratio, ${r.band}" }) {
        Row {
            Text("Waist–hip ratio", color = Garden.Text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("$ratio ${r.band}", color = if (r.band == "Healthy") Garden.Leaf else Garden.Apricot, fontWeight = FontWeight.Bold)
        }
        val good = Garden.Leaf; val raised = Garden.Apricot; val high = Color(0xFFD9534F); val marker = Garden.Text
        Canvas(Modifier.fillMaxWidth().height(20.dp).padding(vertical = 6.dp).clearAndSetSemantics { }) {
            fun x(v: Float) = ((v - 0.7f) / 0.4f).coerceIn(0f, 1f) * size.width
            drawRect(good, size = androidx.compose.ui.geometry.Size(x(r.raised), size.height))
            drawRect(raised, Offset(x(r.raised), 0f), androidx.compose.ui.geometry.Size(x(r.high) - x(r.raised), size.height))
            drawRect(high, Offset(x(r.high), 0f), androidx.compose.ui.geometry.Size(size.width - x(r.high), size.height))
            drawLine(marker, Offset(x(r.ratio), -5.dp.toPx()), Offset(x(r.ratio), size.height + 5.dp.toPx()), 3.dp.toPx(), StrokeCap.Round)
        }
        val height = store.hp().optDouble("height", 0.0)
        Text("Waist ÷ hip. For ${if (female) "women" else "men"}, under ${"%.2f".format(Locale.UK, r.raised)} is the healthy range (WHO)." +
            if (height > 0) " Waist-to-height: ${"%.2f".format(Locale.UK, waist / height)}, aim for under 0.50." else "", color = Garden.Muted, fontSize = 13.sp)
    }
}

/* ---------- Steps, sleep and water ---------- */

@Composable
private fun HabitsTab(store: Store, day: String, open: (String) -> Unit) {
    val items = listOf(
        Triple("steps", "Steps", store.stepGoal), Triple("sleep", "Sleep", store.sleepGoal), Triple("water", "Water", store.waterGoal),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (field, title, goal) ->
            val v = store.get(day, field)
            val text = v?.let { show(field, it) } ?: "–"
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(Garden.Surface).clickable(role = Role.Button) { open("edit:$field:$day") }
                    .semantics(mergeDescendants = true) { contentDescription = "$title: ${if (v == null) "not logged" else text} of ${show(field, goal)}. Edit" }.padding(12.dp),
            ) {
                Text(title, color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(text, style = MaterialTheme.typography.titleLarge, color = Garden.Text, maxLines = 1)
                Text("of ${show(field, goal)}", color = Garden.Muted, fontSize = 13.sp, maxLines = 1)
                Box(Modifier.padding(top = 8.dp)) { Bar((v ?: 0f) / goal, Garden.Lilac) }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = { addWater(store, day) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("+ Glass of water") }
        OutlinedButton(onClick = { open("trends:steps") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Trends") }
    }
}

/** A glass of 250 ml on [day], with Undo (the web app's track-water-add). */
internal fun addWater(store: Store, day: String) {
    val before = store.get(day, "water")
    val now = (before ?: 0f) + 250f
    store.setByHand(day, "water", now)
    Toasts.show("Water: ${litres(now)} L") { store.setByHand(day, "water", before) }
}

private fun show(field: String, v: Float): String = when (field) {
    "weight" -> "${one(v)} kg"
    "sleep" -> sleepTime(v)
    "water" -> "${litres(v)} L"
    else -> whole(v)
}

/* ---------- The editors ---------- */

/** "Date" with a step either way and a calendar; never in the future. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateRow(day: String, onDay: (String) -> Unit) {
    val today = todayKey()
    var picking by remember { mutableStateOf(false) }
    Column {
        Text("Date", color = Garden.Muted, fontSize = 13.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onDay(back(day, 1)) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Earlier date", tint = Garden.Text) }
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(if (day == today) "Today · ${shortDate(day)}" else yearToo(day)) }
            IconButton(enabled = day < today, onClick = { onDay(back(day, -1)) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Later date", tint = if (day < today) Garden.Text else Garden.Border) }
        }
    }
    if (picking) {
        val state = rememberDatePickerState(initialSelectedDateMillis = LocalDate.parse(day).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = { TextButton(onClick = { state.selectedDateMillis?.let { onDay(minOf(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate().toString(), today)) }; picking = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

private fun hint(field: String) = when (field) {
    "steps" -> "Copy the total from your phone’s health app or your watch."
    "water" -> "A glass is about 250 ml, a bottle 500 ml."
    "weight" -> "Weigh yourself in the morning, after the toilet and before eating or drinking. Daily numbers swing by 1–2 kg; the 7-day average shows the real trend."
    else -> ""
}

/** Weight, steps, sleep or water on one date (the web app's numberSheet and sleepSheet). */
@Composable
private fun EditView(store: Store, field: String, start: String, done: () -> Unit, health: () -> Unit, trends: () -> Unit) {
    var day by rememberSaveable { mutableStateOf(start) }
    val title = when (field) { "weight" -> "Weight"; "steps" -> "Steps"; "sleep" -> "Sleep"; else -> "Water" }
    ScreenHeader(title, "", done)
    DateRow(day) { day = it }
    fun finish() { Toasts.show(savedFor(day)); done() }
    key(day) {
        val stored = store.get(day, field)
        var error by remember { mutableStateOf("") }
        if (field == "sleep") {
            var hours by rememberSaveable { mutableStateOf(stored?.let { (it / 60).toInt().toString() } ?: "") }
            var minutes by rememberSaveable { mutableStateOf(stored?.let { Math.round(it % 60).toString() } ?: "") }
            Text("How long you slept the night before ${if (day == todayKey()) "today" else shortDate(day)}, counted on the day you woke up.", color = Garden.Muted, fontSize = 14.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Input(hours, "Hours", true, Modifier.weight(1f)) { hours = it; error = "" }
                Input(minutes, "Minutes", true, Modifier.weight(1f)) { minutes = it; error = "" }
            }
            if (error.isNotEmpty()) Text(error, color = Garden.Apricot)
            BigButton("Save") {
                val h = parseNum(hours) ?: 0.0; val m = parseNum(minutes) ?: 0.0
                val total = Math.round(h * 60 + m)
                if (total <= 0 || total > 16 * 60 || m > 59) error = "Enter hours (0–16) and minutes (0–59)"
                else { store.setByHand(day, "sleep", total.toFloat()); finish() }
            }
        } else {
            val (min, max, unit) = when (field) { "weight" -> Triple(30, 350, "kg"); "steps" -> Triple(0, 100000, "steps"); else -> Triple(0, 10000, "ml") }
            // an empty weight starts from the last one, as on the web
            val prefill = (stored ?: if (field == "weight") store.latestOn("weight", day)?.second else null)?.let { if (field == "weight") one(it) else Math.round(it).toString() } ?: ""
            var text by rememberSaveable { mutableStateOf(prefill) }
            Input(text, "${if (field == "weight") "Weight (kg)" else title} ${onDay(day)}${if (field == "water") " (ml)" else ""}", true) { text = it; error = "" }
            Text(hint(field), color = Garden.Muted, fontSize = 14.sp)
            if (error.isNotEmpty()) Text(error, color = Garden.Apricot)
            BigButton("Save") {
                val v = parseNum(text)
                if (v == null || v < min || v > max) error = "Enter a number between ${whole(min.toFloat())} and ${whole(max.toFloat())} $unit"
                else { store.setByHand(day, field, if (field == "weight") round1(v) else Math.round(v).toFloat()); finish() }
            }
        }
        if (field == "sleep" && stored == null && store.healthConnected) TextButton(onClick = health, modifier = Modifier.heightIn(min = 48.dp)) { Text("Not coming from your watch? Check sleep in Health Connect") }
        if (stored != null) OutlinedButton(onClick = {
            val mark = store.get(day, "hc:$field")
            store.setByHand(day, field, null)
            // undo puts it back as it was: a Health Connect number keeps following Health Connect
            Toasts.show("Entry removed") { store.setByHand(day, field, stored); if (mark == 1f) store.set(day, "hc:$field", 1f) }
            done()
        }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Remove this entry") }
    }
    TextButton(onClick = trends, modifier = Modifier.heightIn(min = 48.dp)) { Text("See all days") }
}

/** Write the boxes that changed; returns how many. An emptied box removes that entry. */
private fun saveFields(store: Store, day: String, texts: Map<String, String>, initial: Map<String, String>, whole: (String) -> Boolean): Int {
    var n = 0
    for ((f, text) in texts) {
        if (text.trim() == initial[f]) continue          // untouched: keep the stored number exactly
        val v = parseNum(text)?.let { if (whole(f)) Math.round(it).toFloat() else round1(it) }
        if (v != store.get(day, f)) { store.setByHand(day, f, v); n++ }
    }
    return n
}

@Composable
private fun PairedInputs(fields: List<Triple<String, String, String>>, texts: MutableMap<String, String>) {
    fields.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { (key, label, last) -> Input(texts[key] ?: "", label + if (last.isNotEmpty()) " · last $last" else "", true, Modifier.weight(1f)) { texts[key] = it } }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

/** "Body fat & muscle": one reading from the smart scale. */
@Composable
private fun CompView(store: Store, body: BodyFields, start: String, done: () -> Unit, history: () -> Unit) {
    var day by rememberSaveable { mutableStateOf(start) }
    ScreenHeader("Body fat & muscle", "", done)
    DateRow(day) { day = it }
    Text("Copy the numbers from your scale's app. Fill in what you have; empty fields are left out.", color = Garden.Muted, fontSize = 14.sp)
    key(day) {
        val all = listOf(CompField("weight", "Weight", "kg", 30f, 350f, true)) + body.comp + body.compMore
        fun fmt(f: CompField, v: Float) = if (f.whole) Math.round(v).toString() else one(v)
        val initial = remember { all.associate { f -> f.key to (store.get(day, f.key)?.let { fmt(f, it) } ?: "") } }
        val texts = remember { mutableStateMapOf<String, String>().apply { putAll(initial) } }
        var more by rememberSaveable { mutableStateOf(body.compMore.any { store.get(day, it.key) != null }) }
        var error by remember { mutableStateOf("") }
        fun boxes(list: List<CompField>) = list.map { f -> Triple(f.key, f.label + if (f.unit.isNotEmpty()) " (${f.unit})" else "", store.latestOn(f.key, day)?.let { fmt(f, it.second) } ?: "") }
        PairedInputs(boxes(all.take(4)), texts)
        Text("Muscle mass is the scale's \"Muscle mass\" (not skeletal muscle). Visceral fat is a rating, usually 1–59.", color = Garden.Muted, fontSize = 13.sp)
        TextButton(onClick = { more = !more }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (more) "Less from the scale" else "More from the scale") }
        if (more) PairedInputs(boxes(body.compMore), texts)
        if (error.isNotEmpty()) Text(error, color = Garden.Apricot)
        BigButton("Save") {
            val bad = all.firstOrNull { f -> texts[f.key].orEmpty().let { t -> t.isNotBlank() && t != initial[f.key] && parseNum(t).let { it == null || it < f.min || it > f.max } } }
            if (bad != null) { error = "${bad.label} should be between ${trimmed(bad.min)} and ${trimmed(bad.max)}"; if (bad in body.compMore) more = true }
            else {
                val n = saveFields(store, day, texts, initial) { k -> all.first { it.key == k }.whole }
                Toasts.show(if (n > 0) "Saved for ${shortDate(day)}" else "Nothing changed"); done()
            }
        }
    }
    TextButton(onClick = history, modifier = Modifier.heightIn(min = 48.dp)) { Text("See all dates") }
}

private fun trimmed(v: Float) = if (v % 1f == 0f) v.toInt().toString() else v.toString()

/** "Measurements": all the tape fields on one date. */
@Composable
private fun MeasureView(store: Store, body: BodyFields, start: String, done: () -> Unit, history: () -> Unit) {
    var day by rememberSaveable { mutableStateOf(start) }
    ScreenHeader("Measurements", "", done)
    DateRow(day) { day = it }
    Text("In centimetres. Fill in only what you measured on this date; empty fields are left out.", color = Garden.Muted, fontSize = 14.sp)
    key(day) {
        val initial = remember { body.measures.associate { (f, _) -> f to (store.get(day, f)?.let { one(it) } ?: "") } }
        val texts = remember { mutableStateMapOf<String, String>().apply { putAll(initial) } }
        var error by remember { mutableStateOf("") }
        PairedInputs(body.measures.map { (f, label) -> Triple(f, label, store.latestOn(f, day)?.let { one(it.second) } ?: "") }, texts)
        Text("Shoulders: around the widest part, arms relaxed. Abdomen: around the widest part of the belly. Waist: around your belly button, relaxed, after breathing out. Upper arm: the widest part, arm relaxed by your side. Forearm: just below the elbow. Thigh: halfway between hip and knee. Calf: the widest part, standing. Use the same spot every time.", color = Garden.Muted, fontSize = 13.sp)
        if (error.isNotEmpty()) Text(error, color = Garden.Apricot)
        BigButton("Save") {
            val bad = texts.any { (f, t) -> t.isNotBlank() && t != initial[f] && parseNum(t).let { it == null || it < 10 || it > 300 } }
            if (bad) error = "Measurements should be between 10 and 300 cm"
            else {
                val n = saveFields(store, day, texts, initial) { false }
                Toasts.show(if (n > 0) "Measurements saved for ${shortDate(day)}" else "Nothing changed"); done()
            }
        }
    }
    TextButton(onClick = history, modifier = Modifier.heightIn(min = 48.dp)) { Text("See all dates") }
}

/** One measurement, like a tape: a big number, a slider in 0.1 cm steps, the date and Confirm. */
@Composable
private fun OneMeasure(store: Store, body: BodyFields, field: String, start: String, done: () -> Unit) {
    var day by rememberSaveable { mutableStateOf(start) }
    val label = body.labels[field] ?: field
    ScreenHeader(label, "", done)
    key(day) {
        val mine = store.get(day, field); val last = store.latestOn(field, day)
        val v0 = mine ?: last?.second ?: body.start[field] ?: 50f
        var text by rememberSaveable { mutableStateOf(one(v0)) }
        val lo = maxOf(10f, kotlin.math.floor(v0 - 20)); val hi = minOf(300f, kotlin.math.ceil(v0 + 20))
        val v = parseNum(text)?.toFloat()
        var error by remember { mutableStateOf("") }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Figure(body, field, Modifier.width(96.dp).height(200.dp))
            Text("${v?.let { one(it) } ?: "–"} cm", style = MaterialTheme.typography.displaySmall, color = Garden.Apricot, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
        Slider(value = (v ?: v0).coerceIn(lo, hi), onValueChange = { text = one(round1(it.toDouble())); error = "" }, valueRange = lo..hi,
            modifier = Modifier.semantics { contentDescription = "$label in centimetres" })
        Row(Modifier.fillMaxWidth()) {
            Text(trimmed(lo), color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text(trimmed(hi), color = Garden.Muted, fontSize = 13.sp)
        }
        Input(text, "Exact (cm)", true) { text = it; error = "" }
        DateRow(day) { day = it }
        Text((body.hints[field] ?: "") + if (mine == null && last != null) " Last time: ${one(last.second)} cm on ${shortDate(last.first)}." else "", color = Garden.Muted, fontSize = 14.sp)
        if (error.isNotEmpty()) Text(error, color = Garden.Apricot)
        BigButton("Confirm") {
            if (v == null || v < 10 || v > 300) error = "Enter a size between 10 and 300 cm"
            else {
                store.setByHand(day, field, round1(parseNum(text)!!))
                Toasts.show("$label ${one(v)} cm saved for ${shortDate(day)}"); done()
            }
        }
        if (mine != null) OutlinedButton(onClick = { store.setByHand(day, field, null); Toasts.show("Entry removed") { store.setByHand(day, field, mine) }; done() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Remove this entry") }
    }
}

/* ---------- Histories and trends ---------- */

/** Every day that has one of [keys], newest first, with its values in the order of [keys]. */
private fun dates(store: Store, keys: List<String>): List<Pair<String, List<Pair<String, Float>>>> =
    keys.flatMap { k -> store.series(k, "0000", "9999").map { Triple(it.first, k, it.second) } }
        .groupBy { it.first }.toSortedMap(reverseOrder()).map { (day, l) -> day to l.map { it.second to it.third } }

@Composable
private fun CompHistory(store: Store, body: BodyFields, done: () -> Unit, edit: (String) -> Unit) {
    val all = body.comp + body.compMore
    val rows = dates(store, all.map { it.key })
    val short = mapOf("bodyfat" to "Fat", "muscle" to "Muscle", "visceral" to "Visceral", "bmi" to "BMI", "ffm" to "Fat-free", "subfat" to "Subcut.", "bodywater" to "Water",
        "skeletal" to "Skeletal", "bone" to "Bone", "protein" to "Protein", "bmr" to "BMR", "metage" to "Met. age")
    ScreenHeader("Body fat & muscle trends", "${rows.size} ${if (rows.size == 1) "reading" else "readings"}, newest first. Tap a date to change it.", done)
    CompChart(store)
    if (rows.isNotEmpty()) RowGroup(rows.map { (day, values) ->
        {
            ListRow(yearToo(day), values.joinToString(" · ") { (k, v) -> val f = all.first { it.key == k }; "${short[k]} ${if (f.whole) Math.round(v).toString() else one(v)}${if (f.unit == "%") "%" else if (f.unit.isNotEmpty()) " ${f.unit}" else ""}" }, { edit(day) }) { Chevron() }
        }
    })
    OutlinedButton(onClick = { edit(todayKey()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("+ Add for another date") }
}

@Composable
private fun MeasureHistory(store: Store, body: BodyFields, done: () -> Unit, edit: (String) -> Unit) {
    val rows = dates(store, body.measures.map { it.first })
    ScreenHeader("Measurement trends", if (rows.isEmpty()) "No measurements yet. Log your first one; every date you measure is kept here." else "${rows.size} ${if (rows.size == 1) "date" else "dates"}, newest first. Tap a date to change it.", done)
    if (rows.isEmpty()) { BigButton("Log measurements") { edit(todayKey()) }; return }
    RowGroup(rows.map { (day, values) -> { ListRow(yearToo(day), values.joinToString(" · ") { (k, v) -> "${body.short[k]} ${one(v)}" }, { edit(day) }) { Chevron() } } })
    OutlinedButton(onClick = { edit(todayKey()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("+ Add for another date") }
}

private val TRENDS = listOf("weight" to "Weight", "steps" to "Steps", "sleep" to "Sleep", "water" to "Water")

/** The last 30 days of one value: averages, a chart and every day, each one editable. */
@Composable
private fun TrendsView(store: Store, field: String, done: () -> Unit, onTab: (String) -> Unit, edit: (String, String) -> Unit) {
    val today = todayKey()
    val days = (0L..29L).map { back(today, it) }                       // newest first
    val values = days.map { store.get(it, field) }
    val got = values.filterNotNull()
    fun mean(l: List<Float>) = if (l.isEmpty()) "–" else show(field, l.average().toFloat())
    val goal = when (field) { "weight" -> store.goalWeight; "steps" -> store.stepGoal; "sleep" -> store.sleepGoal; else -> store.waterGoal }
    fun hit(v: Float) = goal != null && (if (field == "weight") v <= goal else v >= goal)
    ScreenHeader("Trends", "", done)
    Segmented(TRENDS.map { it.second }, TRENDS.indexOfFirst { it.first == field }) { onTab(TRENDS[it].first) }
    Panel {
        if (field == "weight") {
            val weights = store.weighIns()
            val avg = average7(weights, LocalDate.parse(today))
            Text("7-day average ${avg?.let { "${one(it)} kg" } ?: "–"}", color = Garden.Text)
            if (got.size > 1) { val ch = got.first() - got.last(); Text("30 days ${if (ch > 0) "+" else if (ch < 0) "−" else ""}${one(abs(ch))} kg", color = Garden.Text) }
            if (avg != null && goal != null) Text(if (avg - goal > 0.05f) "${one(avg - goal)} kg to goal" else "Goal reached", color = Garden.Text)
            Text("Weighed ${got.size} of 30 days", color = Garden.Muted)
            WeightChart(weights, LocalDate.parse(today), store.goalWeight)
        } else {
            Text("7-day average ${mean(values.take(7).filterNotNull())}", color = Garden.Text)
            Text("30-day average ${mean(got)}", color = Garden.Text)
            Text("Goal ${show(field, goal!!)} met on ${got.count { hit(it) }} of ${got.size} logged days", color = Garden.Muted)
            HabitBars(values.reversed(), goal)
            Row(Modifier.fillMaxWidth()) {
                Text("30 days ago", color = Garden.Muted, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text("Today", color = Garden.Muted, fontSize = 12.sp)
            }
        }
    }
    Text("Tap a day to add or change it." + if (field == "sleep") " Sleep counts on the day you woke up." else "", color = Garden.Muted, fontSize = 14.sp)
    RowGroup(days.mapIndexed { i, d ->
        {
            val v = values[i]
            val watch = v != null && store.get(d, "hc:$field") == 1f
            ListRow(if (d == today) "Today" else shortDate(d), if (watch) "From your watch" else "", { edit(field, d) }) {
                Text(v?.let { show(field, it) } ?: "Not logged", color = if (v == null) Garden.Muted else if (hit(v)) Garden.Leaf else Garden.Text)
                Chevron()
            }
        }
    })
    OutlinedButton(onClick = { edit(field, back(today, 30)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("+ An older date") }
}
