package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.semantics.heading
import io.github.idarkdeveloper.mizan.data.canCook
import io.github.idarkdeveloper.mizan.data.shownFood
import io.github.idarkdeveloper.mizan.data.shownMeals
import androidx.compose.material3.MaterialTheme
import io.github.idarkdeveloper.mizan.data.qtyName
import io.github.idarkdeveloper.mizan.data.topUps
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.shiftOn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.DayTotals
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Targets
import io.github.idarkdeveloper.mizan.data.dayTotals
import io.github.idarkdeveloper.mizan.data.foodOn
import io.github.idarkdeveloper.mizan.data.logPlanned
import io.github.idarkdeveloper.mizan.data.nutOf
import io.github.idarkdeveloper.mizan.data.nutReference
import io.github.idarkdeveloper.mizan.data.removeFood
import io.github.idarkdeveloper.mizan.data.repeatDay
import io.github.idarkdeveloper.mizan.data.restoreFood
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.unlogPlanned
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "today" or "on Mon 21 Dec". */
internal fun onDay(day: String) = if (day == todayKey()) "today" else "on ${shortDate(day)}"

internal fun grams(key: String, v: Double): String = if (key == "salt") "%.1f".format(Locale.UK, v) else thousands(v)

/** " · fat 6 g · carbs 12 g · sugar 5 g · salt 0.1 g" for a food that has them. */
internal fun nutLine(o: JSONObject): String {
    val n = nutOf(o) ?: return ""
    return listOf("fat", "carbs", "sugar", "salt").filter { n.has(it) }.joinToString("") { " · $it ${grams(it, n.getDouble(it))} g" }
}

/** Log or take back a planned meal, with a message that can undo it. */
internal fun toggleMeal(store: Store, content: Content, day: String, slot: String) {
    if (isDone(store, day, "meal:$slot")) {
        store.unlogPlanned(day, slot)?.let { (at, m) -> Toasts.show("Deleted ${shownFood(store, content, day, m.str("name"))}") { store.restoreFood(at, m) } }
    } else content.meals(day, store).firstOrNull { it.slot == slot }?.let { m ->
        val id = store.logPlanned(day, m)
        Feel.done()
        Toasts.show("Added ${shownMeals(store, content, day).first { it.meal.slot == slot }.name} · ${thousands(m.kcal)} kcal") { store.removeFood(id) }
    }
}

internal fun deleteFood(store: Store, m: JSONObject) {
    store.removeFood(m.str("id"))?.let { (at, was) -> Toasts.show("Deleted ${was.str("name")}") { store.restoreFood(at, was) } }
}

/**
 * The day's plan on the Daily log's Food tab (the web app's planCard): each meal with a Log button, the plan against
 * your target, what to add, and a warning when the plan is over your target.
 */
@Composable
internal fun PlanDayCard(store: Store, content: Content, day: String, onWeek: () -> Unit) {
    val meals = content.meals(day, store)
    if (meals.isEmpty()) return
    val date = LocalDate.parse(day)
    val shift = content.shifts[store.shiftOn(day)]
    val t = store.targets(day) ?: store.targets(todayKey())
    val kcal = meals.sumOf { it.kcal }; val protein = meals.sumOf { it.protein }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Meal plan · ${date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.UK)}", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() }.weight(1f))
            TextButton(onClick = onWeek, modifier = Modifier.heightIn(min = 48.dp)) { Text("Week & groceries") }
        }
        if (shift != null) Text("${shift.name}, ${shift.hours}", color = Garden.Muted, fontSize = TextSize.Label)
        shownMeals(store, content, day, meals).forEach { (m, name, whenText) ->
            val on = isDone(store, day, "meal:${m.slot}")
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(name + (if (whenText.isEmpty()) "" else " · $whenText"), color = Garden.Apricot, fontWeight = FontWeight.Bold, fontSize = TextSize.Small)
                    Text(m.title, color = Garden.Text)
                    Text("${thousands(m.kcal)} kcal · ${thousands(m.protein)} g protein", color = Garden.Muted, fontSize = TextSize.Label)
                }
                val label = if (on) "$name logged. Remove it" else "Log ${name.lowercase()} ${if (day == todayKey()) "today" else "on ${shortDate(day)}"}"
                OutlinedButton(onClick = { toggleMeal(store, content, day, m.slot) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label }) {
                    Text(if (on) "✓ Logged ✕" else "+ Log", color = if (on) Garden.Leaf else Garden.Apricot, fontWeight = FontWeight.Bold)
                }
            }
        }
        Text("Plan: ${thousands(kcal)} kcal · ${thousands(protein)} g protein" + (t?.let { " (your target ${thousands(it.kcal)} kcal · ${it.protein} g)" }.orEmpty()) + ".",
            color = Garden.Text, fontSize = TextSize.Label, modifier = Modifier.padding(top = 12.dp))
        val ups = topUps(meals, t, content.canCook(store, mondayOfDay(day)))
        if (ups.isNotEmpty()) {
            val text = ups.joinToString(", ") { (d, n) -> if (n == 1.0) "${d.name} (${d.serving})" else qtyName(n, d.name) }
            Text("To reach your target, add: $text. That's about +${thousands(ups.sumOf { it.first.kcal * it.second })} kcal, +${thousands(ups.sumOf { it.first.protein * it.second })} g protein.",
                color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
        }
        if (t != null && t.kcal < kcal - 100) Text("Your target is below this plan. Skip a roti at lunch or dinner.", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
internal fun Ring(fraction: Float, center: String) {
    val grown = rememberGrown(fraction.coerceIn(0f, 1f))
    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
        val track = Garden.Surface2; val fill = Garden.Apricot
        Canvas(Modifier.size(84.dp)) {
            val w = 9.dp.toPx()
            drawCircle(track, (size.minDimension - w) / 2, style = Stroke(w))
            if (grown > 0f) drawArc(fill, -90f, 360f * grown, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w, cap = StrokeCap.Round))
        }
        Text(center, color = Garden.Text, fontWeight = FontWeight.Bold, modifier = Modifier.popOnChange(center))
    }
}

/** Protein, fat, sugar and salt as four small tiles; the last three turn to "over" above their daily limit. */
@Composable
private fun MacroTiles(t: Targets?, totals: DayTotals) {
    val ref = nutReference(t)
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("protein" to "Protein", "fat" to "Fat", "sugar" to "Sugar", "salt" to "Salt").forEach { (k, label) ->
            val v = totals.of(k); val max = ref.getValue(k); val over = k != "protein" && v > max
            Column(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(Garden.Surface2).padding(8.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$label: ${grams(k, v)} of $max grams${if (over) ", over" else ""}" }) {
                Text(if (over) "$label over" else label, color = if (over) Garden.Warn else Garden.Muted, fontSize = TextSize.Tiny, maxLines = 1)
                Text(grams(k, v), color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Row, maxLines = 1)
                Text("/$max g", color = Garden.Muted, fontSize = TextSize.Tiny, maxLines = 1)
                Bar(if (max == 0) 0f else (v / max).toFloat(), if (over) Garden.Warn else Garden.Leaf)
            }
        }
    }
}

/**
 * The food card of one day: what was eaten against the calorie target, the four tiles, and adding food.
 * With [planTicks] (Today) the planned meals are ticked here and the logged items are a screen of their own;
 * without (Meal tab) the logged items are listed with delete, and "Same as yesterday" is offered.
 */
@Composable
internal fun FoodCard(store: Store, content: Content, day: String, planTicks: Boolean, onOpen: (String) -> Unit) {
    val t = store.targets(day); val totals = store.dayTotals(day); val items = store.foodOn(day)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Food", color = Garden.Lilac, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (planTicks) {
                TextButton(onClick = { onOpen("barcode") }) { Text("Barcode") }
                IconButton(onClick = { onOpen("add") }) { Icon(Sym.Plus, contentDescription = "Add food", tint = Garden.Apricot) }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Ring(if (t == null) 0f else (totals.kcal / t.kcal).toFloat(), if (t == null) "–" else "${Math.round(totals.kcal / t.kcal * 100)}%")
            Column {
                Text("${thousands(totals.kcal)} kcal", style = androidx.compose.material3.MaterialTheme.typography.headlineSmall, color = Garden.Text)
                if (t != null) {
                    val left = t.kcal - totals.kcal
                    Text("of ${thousands(t.kcal)} · ${if (left >= 0) "${thousands(left)} left" else "${thousands(-left)} over"}", color = Garden.Muted)
                } else {
                    Text("No target yet", color = Garden.Muted)
                    TextButton(onClick = { onOpen("targets") }) { Text("Set your target") }
                }
            }
        }
        MacroTiles(t, totals)
        TextButton(onClick = { onOpen("nutrients") }) { Text("All nutrients") }
        if (planTicks) {
            shownMeals(store, content, day).forEach { (m, name) ->
                val on = isDone(store, day, "meal:${m.slot}")
                val text = m.title.let { if (it.length > 38) it.take(37) + "…" else it }
                ListRow(name, text, done = on, onClick = { toggleMeal(store, content, day, m.slot) }, leading = { Tick(on) }) { Text("${thousands(m.kcal)} kcal", color = Garden.Muted, fontSize = TextSize.Label) }
            }
            TextButton(onClick = { onOpen("list") }) { Text("${if (day == todayKey()) "Today's food" else "Food"} (${items.size})") }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onOpen("add") }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("+ Add food") }
                OutlinedButton(onClick = { onOpen("barcode") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Barcode") }
            }
            val before = store.foodOn(LocalDate.parse(day).minusDays(1).toString())
            if (before.isNotEmpty() && items.isEmpty()) OutlinedButton(onClick = {
                val ids = store.repeatDay(day)
                Toasts.show("Logged ${ids.size} ${if (ids.size == 1) "item" else "items"} from yesterday") { ids.forEach { store.removeFood(it) } }
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text("Same as yesterday · ${before.size} ${if (before.size == 1) "item" else "items"}, ${thousands(before.sumOf { it.optDouble("kcal", 0.0) })} kcal")
            }
            items.forEach { FoodRow(store, content, it) }
        }
    }
}

@Composable
private fun FoodRow(store: Store, content: Content, m: JSONObject) {
    val time = runCatching { Instant.parse(m.str("at")).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("HH:mm")) }.getOrNull()
    val protein = m.optDouble("protein", 0.0)
    val name = shownFood(store, content, m.str("day"), m.str("name"))
    ListRow(name, "${thousands(m.optDouble("kcal", 0.0))} kcal" + (if (protein > 0) " · ${thousands(protein)} g protein" else "") + (time?.let { " · $it" } ?: "")) {
        IconButton(onClick = { deleteFood(store, m) }, modifier = Modifier.semantics { contentDescription = "Delete $name" }) { Icon(Sym.Trash, contentDescription = null, tint = Garden.Muted) }
    }
}

/** "Food today": everything logged on [day], each with delete. */
@Composable
internal fun FoodList(store: Store, content: Content, day: String, back: () -> Unit, onAdd: () -> Unit) {
    val items = store.foodOn(day)
    ScreenHeader("Food ${onDay(day)}", if (items.isEmpty()) "Nothing logged yet." else "${items.size} ${if (items.size == 1) "item" else "items"} · ${thousands(items.sumOf { it.optDouble("kcal", 0.0) })} kcal", back)
    if (items.isNotEmpty()) RowGroup(items.map { m -> { FoodRow(store, content, m) } })
    BigButton("+ Add food", onAdd)
}

private val NUT_VIEW = listOf(Triple("protein", "Protein", "aim"), Triple("fat", "Fat", "max"), Triple("sat", "of which saturates", "max"), Triple("carbs", "Carbs", "about"), Triple("sugar", "of which sugar", "max"), Triple("salt", "Salt", "max"))

/** Every nutrient of the day against the EU reference intakes. */
@Composable
internal fun NutrientsView(store: Store, day: String, back: () -> Unit) {
    val t = store.targets(day); val totals = store.dayTotals(day); val ref = nutReference(t)
    ScreenHeader("Nutrients", "${onDay(day)} · ${thousands(totals.kcal)} kcal eaten", back)
    Panel {
        NUT_VIEW.forEach { (k, name, word) ->
            val v = totals.of(k); val r = ref.getValue(k); val over = word == "max" && v > r
            Column(Modifier.padding(vertical = 8.dp, horizontal = if (k == "sat" || k == "sugar") 12.dp else 0.dp).semantics(mergeDescendants = true) {}) {
                Row {
                    Text(name, color = Garden.Text, modifier = Modifier.weight(1f))
                    Text("${grams(k, v)} / ${grams(k, r.toDouble())} g $word${if (over) " · over" else ""}", color = if (over) Garden.Warn else Garden.Muted)
                }
                Bar(if (r == 0) 0f else (v / r).toFloat(), if (over) Garden.Warn else Garden.Leaf)
            }
        }
    }
    val miss = totals.missing
    if (miss > 0) Text("${if (miss == totals.count) (if (totals.count == 1) "This item has" else "These items have") else "$miss of ${totals.count} items ${if (miss == 1) "has" else "have"}"} no fat, carbs or salt details, so those totals are low. Add the label values under Add food → Other food.", color = Garden.Muted, fontSize = TextSize.Label)
    Panel {
        Text("What are these daily amounts?", color = Garden.Text, fontWeight = FontWeight.Bold)
        Text("They are the EU reference intakes printed on food labels as % RI or % RM (Referenzmenge): fat 70 g, saturates 20 g, carbs 260 g, sugar 90 g and salt 6 g for 2,000 kcal. " +
            (if (t != null) "Fat, saturates, carbs and sugar are scaled to your ${thousands(t.kcal)} kcal target. Protein is your own target (1.6 g per kg of goal weight)." else "Set your calorie target to scale them to you. Protein uses 50 g until then.") +
            " Fat, saturates, sugar and salt are upper limits, not goals. Less sugar and salt is better.", color = Garden.Muted, fontSize = TextSize.Label)
    }
}

/** "Food history": the last 14 days against the target; tap a day to open it. */
@Composable
internal fun FoodHistory(store: Store, selected: String, back: () -> Unit, onDay: (String) -> Unit) {
    val today = LocalDate.parse(todayKey())
    val days = (0..13).map { today.minusDays(it.toLong()) }
    val logged = days.take(7).map { store.foodOn(it.toString()).sumOf { m -> m.optDouble("kcal", 0.0) } }.filter { it > 0 }
    ScreenHeader("Food history", if (logged.isEmpty()) "Calories and protein, last 14 days" else "Last 7 days: about ${thousands(logged.average())} kcal a day on the ${logged.size} day${if (logged.size == 1) "" else "s"} you logged.", back)
    if (days.none { store.foodOn(it.toString()).isNotEmpty() }) { EmptyNote("Nothing logged in the last 2 weeks. Foods you add appear here by day."); return }
    RowGroup(days.mapIndexed { i, d ->
        val k = d.toString(); val ms = store.foodOn(k)
        val kcal = ms.sumOf { it.optDouble("kcal", 0.0) }; val protein = ms.sumOf { it.optDouble("protein", 0.0) }
        val t = store.targets(k)
        val label = when (i) { 0 -> "Today"; 1 -> "Yesterday"; else -> shortDate(k) };
        {
            Row(Modifier.fillMaxWidth().background(if (k == selected) Garden.Surface2 else Garden.Surface).clickable(role = Role.Button) { onDay(k) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp)
                .semantics(mergeDescendants = true) { contentDescription = "$label: ${if (ms.isEmpty()) "nothing logged" else "${thousands(kcal)} kcal, ${thousands(protein)} grams protein"}. Open this day" },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(label, color = Garden.Text, modifier = Modifier.weight(1f))
                Box(Modifier.weight(1f)) { if (ms.isNotEmpty() && t != null) Bar((kcal / t.kcal).toFloat(), if (kcal > t.kcal * 1.05) Garden.Warn else Garden.Leaf) }
                Text(if (ms.isEmpty()) "–" else "${thousands(kcal)} kcal\n${thousands(protein)} g protein", color = Garden.Muted, fontSize = TextSize.Label)
            }
        }
    })
}

