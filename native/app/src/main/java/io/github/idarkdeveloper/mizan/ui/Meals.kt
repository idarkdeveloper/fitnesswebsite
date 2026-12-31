package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.ImeAction
import io.github.idarkdeveloper.mizan.data.stillNeeds
import io.github.idarkdeveloper.mizan.data.canCook
import io.github.idarkdeveloper.mizan.data.LeaveOut
import io.github.idarkdeveloper.mizan.data.shownMeals
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.FastTimes
import io.github.idarkdeveloper.mizan.data.fastTimes
import io.github.idarkdeveloper.mizan.data.rtClock
import io.github.idarkdeveloper.mizan.data.PlannedMeal
import io.github.idarkdeveloper.mizan.data.shops
import io.github.idarkdeveloper.mizan.data.ShiftInfo
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.breadKind
import io.github.idarkdeveloper.mizan.data.changeBread
import io.github.idarkdeveloper.mizan.data.dislikes
import io.github.idarkdeveloper.mizan.data.groceryList
import io.github.idarkdeveloper.mizan.data.ingShort
import io.github.idarkdeveloper.mizan.data.subsFor
import io.github.idarkdeveloper.mizan.data.toggleDislike
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.qtyName
import io.github.idarkdeveloper.mizan.data.shiftDays
import io.github.idarkdeveloper.mizan.data.shiftForWeek
import io.github.idarkdeveloper.mizan.data.shiftOn
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.topUps
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

internal fun thousands(v: Number): String = "%,d".format(Locale.UK, Math.round(v.toDouble()))

@Composable
internal fun MealPage(scroll: ScrollState = rememberScrollState(), content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

/** The Meal tab: this week's and next week's plan day by day with recipes, and the grocery list for each week. */
@Composable
fun MealsScreen(store: Store, content: Content, nextWeek: Boolean = false, onRoutine: () -> Unit = {}) {
    val today = todayKey(); val ti = LocalDate.parse(today).dayOfWeek.value - 1
    var tab by rememberSaveable { mutableIntStateOf(0) }            // 0 = Meals, 1 = Grocery
    var weekPick by rememberSaveable { mutableIntStateOf(if (nextWeek) 1 else -1) }      // -1 = automatic: the Grocery tab shows next week once its plan is out
    var picked by rememberSaveable { mutableIntStateOf(-1) }        // the day of the week on screen, -1 = the usual one
    var inner by rememberSaveable { mutableStateOf<String?>(null) } // null, "shift", "dislikes", "recipe|<dish>|<portions>" or "item|<ingredient>|<need>"
    var logPick by rememberSaveable { mutableStateOf<String?>(null) }   // the day of the food log on screen, null = today
    var food by rememberSaveable { mutableStateOf<String?>(null) }      // a food screen, or "history"
    var pours by remember { mutableIntStateOf(0) }
    val logDay = logPick?.takeIf { it < today } ?: today
    val scroll = rememberScrollState()          // kept here, so coming back from an inner screen lands where you were
    BackHandler(enabled = inner != null) { inner = null }
    food?.let { route ->
        if (route == "history") {
            BackHandler { food = null }
            MealPage { FoodHistory(store, logDay, { food = null }) { logPick = it.takeIf { d -> d < today }; food = null } }
        } else FoodPages(store, content, logDay, route) { food = it }
        return
    }

    val week = if (weekPick >= 0) weekPick else if (tab == 1) store.shops.week(LocalDate.parse(today)) else 0
    val start = LocalDate.parse(mondayOfDay(today)).plusWeeks(week.toLong()).toString()

    val v = inner
    if (v != null) {
        MealPage {
            val part = v.split('|')
            when (part[0]) {
                "shift" -> ShiftView(store, content, start) { inner = null }
                "dislikes" -> DislikesView(store, content) { inner = null }
                "item" -> GroceryItemView(store, content, start, part[1], part[2].toDouble()) { inner = null }
                else -> content.dishes[part[1]]?.let { RecipeView(content, it, part[2].toDouble(), content.subsFor(store, start)) { inner = null } } ?: run { inner = null }
            }
        }
        return
    }

    var editWater by remember { mutableStateOf(false) }
    if (editWater) NumberSheet(if (logDay == today) "Water today" else "Water on ${shortDate(logDay)}", "ml", store.get(logDay, "water"), 0f, 10000f, false, { editWater = false }) { store.set(logDay, "water", it); editWater = false }
    val sel = if (picked >= 0) picked else if (week == 1) 0 else ti
    val grocery = content.groceryList(store, start)
    MealPage(scroll) {
        val short = DateTimeFormatter.ofPattern("d MMM", Locale.UK)
        ScreenHeader("Meal", "Indian, from German shops · ${LocalDate.parse(start).format(short)} – ${LocalDate.parse(start).plusDays(6).format(short)}")
        SlidingSegmented(listOf("Meals", "Grocery · ${grocery.items.size}"), tab) { i ->
            if (i == 0 && weekPick < 0) weekPick = week       // coming back keeps the week you were looking at
            if (tab != i) picked = -1
            tab = i
        }
        SlidingSegmented(listOf("This week", if (store.shops.week(LocalDate.parse(today)) == 1) "Next week · ready" else "Next week"), week, Role.RadioButton) { weekPick = it; picked = -1 }
        if (tab == 1) GroceryList(store, content, start, week == 1, grocery) { ing, need -> inner = "item|$ing|$need" }
        else {
            if (week == 0) {
                DayNavigator(logDay, today) { logPick = it.takeIf { d -> d < today } }
                val water = store.get(logDay, "water") ?: 0f
                WaterTile(water, store.waterGoal, pours, Modifier.fillMaxWidth(), onEdit = { editWater = true }) { store.set(logDay, "water", water + 250f); pours++ }
                FoodCard(store, content, logDay, planTicks = false) { food = it }
                RowGroup(listOf({ ListRow("History", "Calories and protein, last 14 days", onClick = { food = "history" }) { Chevron() } }))
            }
            WeekPlan(store, content, today, start, sel, onPick = { picked = it }, onShift = { inner = "shift" }, onDislikes = { inner = "dislikes" }, onRecipe = { id, n -> inner = "recipe|$id|$n" }, onRoutine = onRoutine)
        }
        Text("General healthy-eating guidance, not medical advice. If you have diabetes, kidney problems or take regular medication, check the plan with your doctor or a dietitian first.", color = Garden.Muted, fontSize = TextSize.Small)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WeekPlan(store: Store, content: Content, today: String, start: String, sel: Int, onPick: (Int) -> Unit, onShift: () -> Unit, onDislikes: () -> Unit, onRecipe: (String, Double) -> Unit, onRoutine: () -> Unit) {
    Text("Meal plan", style = MaterialTheme.typography.headlineSmall, color = Garden.Text, modifier = Modifier.semantics { heading() })
    val weekShift = content.shifts[store.shiftForWeek(start)]
    RowGroup(listOf({
        ListRow(weekShift?.let { "${it.name}, ${it.hours}" } ?: "No shift this week",
            if (weekShift != null) "${daysText(store.shiftDays())} · meals timed around it" else "Working shifts? Set them and meals are timed around them", onClick = onShift) { Chevron() }
    }, {
        val dl = store.dislikes()
        ListRow("Foods you don't eat", (if (dl.isNotEmpty()) "${dl.joinToString(", ") { dislikeName(content, it) }} · left out of the plan" else "None. Tap to leave something out") +
            (if (store.breadKind() == "durum") " · Dürüm instead of roti" else ""), onClick = onDislikes) { Chevron() }
    }))

    val days = (0..6).map { LocalDate.parse(start).plusDays(it.toLong()) }
    val plans = days.map { content.meals(it.toString(), store) }
    val shifts: List<ShiftInfo?> = days.map { content.shifts[store.shiftOn(it.toString())] }
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        days.forEachIndexed { i, d ->
            val on = i == sel; val kcal = plans[i].sumOf { it.kcal }; val s = shifts[i]
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Garden.Apricot else Garden.Surface)
                    .clickable(role = Role.Tab) { onPick(i) }
                    .semantics { selected = on; contentDescription = "${d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)}, ${s?.let { it.name.lowercase() + ", " }.orEmpty()}${thousands(kcal)} kcal" }
                    .heightIn(min = 68.dp).padding(vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.UK), color = if (on) Garden.Ink else Garden.Text, fontSize = TextSize.Small, fontWeight = if (d.toString() == today) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                Text(thousands(kcal), color = if (on) Garden.Ink else Garden.Muted, fontSize = TextSize.Tiny, maxLines = 1)
                Text(if (s == null) " " else if (s.id == "morning") "Early" else "Late", color = if (on) Garden.Ink else Garden.Lilac, fontSize = TextSize.Micro, maxLines = 1)
            }
        }
    }

    val meals = plans[sel]; val day = days[sel].toString(); val shift = shifts[sel]; val isToday = day == today
    val subs = content.subsFor(store, start)
    Panel(label = null) {
        val name = days[sel].dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)
        Text(if (isToday) "Today · $name" else shortDate(day), color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = TextSize.Small)
        Text("${thousands(meals.sumOf { it.kcal })} kcal · ${thousands(meals.sumOf { it.protein })} g protein", style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
        val t = store.targets(today)
        if (t != null) Text("Target ${thousands(t.kcal)} kcal · ${t.protein} g protein", color = Garden.Muted, fontSize = TextSize.Label)
        if (shift != null) Text("${shift.name}, ${shift.hours} with travel · break ${shift.pause}", color = Garden.Text, fontSize = TextSize.Label)
        store.fastTimes(content, day)?.let { FastNote(it, onRoutine) }
        shownMeals(store, content, day, meals).forEach { (m, name, whenText) ->
            Spacer(Modifier.height(14.dp))
            Text(name + (if (whenText.isEmpty()) "" else " · $whenText"), color = Garden.Apricot, fontWeight = FontWeight.Bold, fontSize = TextSize.Label)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                m.dishes.forEach { (dish, n) ->
                    Text(qtyName(n, dish.name), color = Garden.Text, modifier = Modifier.clip(RoundedCornerShape(12.dp)).border(BorderStroke(1.dp, Garden.Border), RoundedCornerShape(12.dp))
                        .clickable(onClickLabel = "Recipe", role = Role.Button) { onRecipe(dish.id, n) }.heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 13.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${thousands(m.kcal)} kcal · ${thousands(m.protein)} g protein", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
                if (isToday) LogButton(store, content, day, m, name)
            }
        }
    }
    if (shift != null) Panel { Text(shift.tip, color = Garden.Text, fontSize = TextSize.Note) }
    val cooked = meals.flatMap { m -> m.dishes.flatMap { (d, _) -> content.dishes[d.id]?.ing?.keys.orEmpty() } }.toSet()
    val swaps = subs.orEmpty().filterKeys { it in cooked }
    if (swaps.isNotEmpty())
        Text("Using what you bought: ${swaps.entries.joinToString(", ") { (a, b) -> "${content.ingShort(b).lowercase()} instead of ${content.ingShort(a).lowercase()}" }}.", color = Garden.Muted, fontSize = TextSize.Label)
    content.stillNeeds(store, start, meals).takeIf { it.isNotEmpty() }?.let { need ->
        Text("Not ticked in Grocery, but needed for this day: ${need.joinToString(", ") { content.recipeName(it) }}. Tick what you have at home.", color = Garden.Muted, fontSize = TextSize.Label)
    }
    val ups = topUps(meals, store.targets(today), content.canCook(store, start))
    if (ups.isNotEmpty()) Panel {
        val text = ups.joinToString(", ") { (d, n) -> if (n == 1.0) "${d.name} (${d.serving})" else qtyName(n, d.name) }
        Text("To reach your target, add: $text. About +${thousands(ups.sumOf { it.first.kcal * it.second })} kcal, +${thousands(ups.sumOf { it.first.protein * it.second })} g protein.", color = Garden.Text, fontSize = TextSize.Note)
    }
    listOf(sel + 1, sel + 2).filter { it < 7 }.forEach { i ->
        Panel(onClick = { onPick(i) }) {
            Row {
                Text(days[i].dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK), color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() }.weight(1f))
                Text("${thousands(plans[i].sumOf { it.kcal })} kcal · ${thousands(plans[i].sumOf { it.protein })} g", color = Garden.Muted, fontSize = TextSize.Label)
            }
            shifts[i]?.let { Text("${it.name}, ${it.hours}", color = Garden.Muted, fontSize = TextSize.Label) }
            shownMeals(store, content, days[i].toString(), plans[i]).forEach { (m, name, _, time) ->
                Text(name + (if (time.isEmpty()) "" else " · $time"), color = Garden.Apricot, fontSize = TextSize.Small, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                Text(m.title, color = Garden.Text, fontSize = TextSize.Label)
            }
        }
    }
}

private fun dislikeName(content: Content, id: String) = content.planner.leaveOutName(id)

/** "Foods you don't eat" and the bread choice: the plan, recipes and grocery list are worked out again at once. */
@Composable
internal fun DislikesView(store: Store, content: Content, back: () -> Unit) {
    val dl = store.dislikes()
    val used = content.dishes.values.flatMap { it.ing.keys }.toSet()
    fun pick(group: String) = content.planner.groups.firstOrNull { it.first == group }?.second.orEmpty().filter { it in used && it in content.ingredients }
    var dishes by rememberSaveable { mutableStateOf(false) }
    val chip: @Composable (String) -> Unit = { x -> Chip((if (x in dl) "Not for me: " else "") + dislikeName(content, x), x in dl, Role.Checkbox) { store.toggleDislike(x) } }
    ScreenHeader("Foods you don't eat", if (dishes) "Tap a dish you don't want, like lemon rice. Only the meals with it change; the rest of your week stays. Tap again to bring it back."
        else "Tap what you don't eat. Plans, recipes and the grocery list leave out every dish with it and pick others. Tap again to bring it back.", back)
    var typed by rememberSaveable { mutableStateOf("") }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    fun pick(x: LeaveOut) {
        store.toggleDislike(x.id); typed = ""; focus.clearFocus()
        Toasts.show("${x.name}: ${if (x.id in dl) "back in your plan" else "left out of your plan"}")
    }
    val hits = content.planner.findLeaveOut(typed); val can = hits.filter { !it.always }
    OutlinedTextField(typed, { typed = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Type a food or dish") }, placeholder = { Text("peanuts, lemon rice…") }, singleLine = true,
        leadingIcon = { Icon(Sym.Search, contentDescription = null) },
        trailingIcon = { if (typed.isNotEmpty()) IconButton(onClick = { typed = "" }) { Icon(Sym.Close, contentDescription = "Clear") } },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { can.singleOrNull()?.let(::pick) ?: focus.clearFocus() }))
    if (typed.isNotBlank()) {
        if (can.isNotEmpty()) Text("Tap to leave it out.", color = Garden.Muted, fontSize = TextSize.Label)
        listOf("Dishes" to can.filter { it.dish }, "Ingredients" to can.filter { !it.dish }).forEach { (title, list) ->
            if (list.isNotEmpty()) { GroupLabel(title); Chips { list.forEach { x -> Chip((if (x.id in dl) "Not for me: " else "") + x.name, x.id in dl, Role.Checkbox) { pick(x) } } } }
        }
        hits.filter { it.always }.forEach { Text("${it.name}: in almost every meal, so the plan can't leave it out.", color = Garden.Muted) }
        if (hits.isEmpty()) Text("Nothing in your meal plan has “${typed.trim()}”, so there is nothing to leave out.", color = Garden.Muted)
        return
    }
    // What is left out now, in one line that keeps its height, so the list under it never jumps.
    GroupLabel("Left out" + if (dl.isEmpty()) "" else " · ${dl.size}")
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (dl.isEmpty()) Text("Nothing yet", color = Garden.Muted, fontSize = TextSize.Label)
        dl.asReversed().forEach { x -> Box(Modifier.semantics(mergeDescendants = true) { contentDescription = "Bring back ${dislikeName(content, x)}" }) { Chip(dislikeName(content, x) + "  ×", true) { store.toggleDislike(x) } } }
    }
    val stuck = content.planner.nothingLeft(dl, store.breadKind())
    if (stuck.isNotEmpty()) Text("Too much is left out for ${stuck.joinToString(" and ").lowercase()}: nothing remains to choose from, so the plan still uses some of it. Bring something back.", color = Garden.Text, fontSize = TextSize.Label)
    SlidingSegmented(listOf("Ingredients", "Dishes"), if (dishes) 1 else 0) { dishes = it == 1 }
    if (dishes) {
        content.planner.dishGroups { content.dishes[it]?.name ?: it }.forEach { (title, ids) ->
            GroupLabel(title)
            Chips { ids.forEach { chip("dish:$it") } }
        }
        return
    }
    listOf("Vegetables" to pick("veg"), "Protein" to pick("protein"), "Drinks" to listOf("tea")).forEach { (title, list) ->
        GroupLabel(title)
        Chips { list.forEach { chip(it) } }
    }
    GroupLabel("Bread with meals")
    Chips {
        listOf("durum" to "Dürüm, shop-bought", "roti" to "Home-made roti").forEach { (k, label) -> Chip(label, store.breadKind() == k, Role.RadioButton) { store.changeBread(k) } }
    }
    Text("Dürüm: half a flatbread wherever the plan had a roti.", color = Garden.Muted, fontSize = TextSize.Label)
}

/** "‹ Today ›": which day the water card and the food log show. */
@Composable
private fun DayNavigator(day: String, today: String, onDay: (String) -> Unit) {
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onDay(LocalDate.parse(day).minusDays(1).toString()) }) { Icon(Sym.Back, contentDescription = "Previous day", tint = Garden.Text) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (day == today) "Today" else shortDate(day), color = Garden.Text, fontWeight = FontWeight.Bold)
                if (day == today) Text(shortDate(day), color = Garden.Muted, fontSize = TextSize.Label)
                else TextButton(onClick = { onDay(today) }) { Text("Back to today") }
            }
            IconButton(enabled = day < today, onClick = { onDay(LocalDate.parse(day).plusDays(1).toString()) }) { Icon(Sym.Next, contentDescription = "Next day", tint = if (day < today) Garden.Text else Garden.Border) }
        }
    }
}

/** "Log" on today's meals, or "Logged" to take it back. */
@Composable
private fun LogButton(store: Store, content: Content, day: String, m: PlannedMeal, name: String) {
    val on = isDone(store, day, "meal:${m.slot}")
    val label = if (on) "$name logged. Remove it" else "Log ${name.lowercase()} today"
    OutlinedButton(onClick = { toggleMeal(store, content, day, m.slot) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label }) {
        Text(if (on) "✓ Logged ✕" else "+ Log", color = if (on) Garden.Leaf else Garden.Apricot, fontWeight = FontWeight.Bold)
    }
}

/** The note on a fasting day's card: when suhoor ends and iftar starts. Tapping it opens Routine. */
@Composable
internal fun FastNote(t: FastTimes, onRoutine: () -> Unit) {
    Text(
        buildAnnotatedString {
            withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append("Fasting day.") }
            append(" Suhoor until ${rtClock(t.fajr)}, iftar at ${rtClock(t.maghrib)}. ")
            withStyle(SpanStyle(color = Garden.Lilac, textDecoration = TextDecoration.Underline)) { append("Routine") }
            append(" moves the meals to those times.")
        },
        color = Garden.Text, fontSize = TextSize.Label,
        modifier = Modifier.padding(top = 10.dp).fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Garden.Surface2)
            .clickable(onClickLabel = "Open Routine", role = Role.Button, onClick = onRoutine).heightIn(min = 48.dp).padding(12.dp),
    )
}
