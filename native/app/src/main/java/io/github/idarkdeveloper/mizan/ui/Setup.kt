package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.breadKind
import io.github.idarkdeveloper.mizan.data.dislikes
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.hpSet
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import org.json.JSONArray
import java.util.Locale

/*
 * First-time setup (setup.js in the web app, with the same steps, words and rules): seven short screens a new phone sees
 * once. Every screen after the first can be skipped, and everything asked here can be changed later.
 */

private val MEAT = listOf("chicken", "chickenthigh", "turkey", "lambfeet")
private val FISH = listOf("fish", "salmon", "tuna")

/** What each diet leaves out of the meal plan. */
internal val DIETS = linkedMapOf("all" to emptyList(), "fish" to MEAT, "egg" to MEAT + FISH, "veg" to MEAT + FISH + "eggs")
private val DIET_NAMES = listOf(
    Triple("all", "Everything", "Chicken, turkey, lamb and fish (halal), eggs, vegetables and lentils"),
    Triple("fish", "Fish, but no meat", "With eggs, paneer and lentils"),
    Triple("egg", "Vegetarian with eggs", "No meat or fish"),
    Triple("veg", "Vegetarian without eggs", "No meat, fish or eggs"),
)
private val AVOID = listOf("peanuts" to "Peanuts", "mushrooms" to "Mushrooms", "aubergine" to "Aubergine", "okra" to "Okra", "spinach" to "Spinach", "cabbage" to "White cabbage", "paneer" to "Paneer", "tea" to "Tea and chai")
private val REASONS = listOf(
    Triple("lose", "Lose weight", "A calorie target and a safe weekly pace"),
    Triple("strong", "Get stronger", "Training days that build up level by level"),
    Triple("habits", "Build daily habits", "Steps, water, sleep and a daily routine"),
    Triple("track", "Just keep track", "Log what you like, when you like"),
)
private val DAY_NAMES = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private const val LAST = 6

/** Which routine fits the answers. */
internal fun routineFor(gear: String, level: String, days: Int): String =
    if (gear == "db") { if (level == "new") "dumbbell-gentle" else if (days >= 4) "dumbbell-ul" else "dumbbell-full" }
    else when (level) { "fit" -> "strength-pro"; "some" -> "push-pull-legs"; else -> "foundation" }

/** The lightest goal weight that is still in the healthy range for this height (BMI 18.5). */
internal fun lightestGoal(cm: Double): Int = Math.ceil(18.5 * (cm / 100) * (cm / 100)).toInt()

private fun short(v: Double) = "%.2f".format(Locale.UK, v).trimEnd('0').trimEnd('.')

/** [open] is told where to go when the setup ends: "prayers", or null for Today. */
@Composable
internal fun SetupScreen(store: Store, content: Content, open: (String?) -> Unit) {
    val today = todayKey()
    var at by rememberSaveable { mutableIntStateOf(0) }
    var aside by rememberSaveable { mutableStateOf("") }        // "account" or "privacy", opened from the first screen
    var problem by rememberSaveable { mutableStateOf("") }
    var reasons by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf(store.name) }
    var sex by rememberSaveable { mutableStateOf("") }
    var age by rememberSaveable { mutableStateOf("") }
    var height by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var goal by rememberSaveable { mutableStateOf("") }
    var activity by rememberSaveable { mutableStateOf(1.375) }
    var level by rememberSaveable { mutableStateOf("new") }
    var gear by rememberSaveable { mutableStateOf("bw") }
    var days by rememberSaveable { mutableStateOf(content.training(store).days.joinToString(",")) }
    var diet by rememberSaveable { mutableStateOf("all") }
    var bread by rememberSaveable { mutableStateOf(store.breadKind()) }
    var avoid by rememberSaveable { mutableStateOf(store.dislikes().joinToString(",")) }
    var wake by rememberSaveable { mutableStateOf("07:00") }
    var sleep by rememberSaveable { mutableStateOf("22:00") }
    var shift by rememberSaveable { mutableStateOf("none") }
    var pray by rememberSaveable { mutableStateOf(false) }
    var rate by rememberSaveable { mutableStateOf(0.5) }
    var steps by rememberSaveable { mutableStateOf(Math.round(store.stepGoal).toString()) }
    var sleepHours by rememberSaveable { mutableStateOf(short(store.sleepGoal / 60.0)) }
    var water by rememberSaveable { mutableStateOf(short(store.waterGoal / 1000.0)) }

    fun picked(list: String) = list.split(',').filter { it.isNotEmpty() }
    fun flip(list: String, v: String) = picked(list).let { if (v in it) it - v else it + v }.joinToString(",")
    fun go(n: Int) { problem = ""; at = n.coerceIn(0, LAST) }

    LaunchedEffect(reasons, sex, age, height, weight, goal, days) { problem = "" }      // being corrected

    /** Save one screen. Returns a message when something has to be corrected first. */
    fun keep(): String {
        when (at) {
            1 -> if (reasons.isEmpty()) return "Pick at least one, or skip this step"
            2 -> {
                val a = parseNum(age); val h = parseNum(height); val w = parseNum(weight); val g = if ("lose" in picked(reasons)) parseNum(goal) else null
                if (sex.isEmpty() || a == null || h == null || w == null) return "Fill in sex, age, height and weight, or skip this step"
                if (a < 14 || a > 100 || h < 100 || h > 250) return "Check age (14–100) and height (100–250 cm)"
                if (w < 30 || w > 300) return "Weight should be between 30 and 300 kg"
                if (g != null && g < lightestGoal(h)) return "For your height, choose a goal of ${lightestGoal(h)} kg or more"
                if (g != null && a < 18) return "Under 18, plan weight loss with a doctor. Leave the goal weight empty"
                store.rename(name)
                store.hpSet("sex" to sex, "age" to Math.round(a), "height" to Math.round(h), "activity" to activity)
                store.changeGoalWeight(g?.let { (Math.round(it * 10) / 10.0).toFloat() })
                store.set(today, "weight", (Math.round(w * 10) / 10.0).toFloat())
            }
            3 -> {
                val on = picked(days).map { it.toInt() }.sorted()
                if (on.isEmpty()) return "Pick at least one day, or skip this step"
                store.lifePut("tr", obj("routineId" to routineFor(gear, level, on.size), "trainingDays" to JSONArray(on)))
            }
            4 -> store.hpSet("dislikes" to (DIETS.getValue(diet) + picked(avoid)).distinct().joinToString(",").ifEmpty { null }, "bread" to bread)
            5 -> {
                val old = store.hp().keys().asSequence().filter { it.startsWith("shift|") }.map { it to null }.toList()
                val new = if (shift == "none") emptyList() else listOf("shift|${mondayOfDay(today)}" to shift)
                store.hpSet(*(old + new + listOf("wake" to wake, "sleepAt" to sleep)).toTypedArray())
            }
            LAST -> {
                if (store.targets(today) != null && store.goalWeight != null) store.hpSet("rate" to rate)
                store.changeGoals(
                    steps = parseNum(steps)?.let { Math.round(it).toFloat().coerceIn(1000f, 50000f) } ?: store.stepGoal,
                    sleep = parseNum(sleepHours)?.let { Math.round(it * 60).toFloat().coerceIn(240f, 720f) } ?: store.sleepGoal,
                    water = parseNum(water)?.let { Math.round(it * 1000).toFloat().coerceIn(500f, 6000f) } ?: store.waterGoal,
                )
            }
        }
        return ""
    }
    fun next() {
        problem = keep()
        if (problem.isNotEmpty()) return
        if (at < LAST) go(at + 1) else { open(if (pray) "prayers" else null); store.finishSetup(offer = true) }
    }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Garden.BgTop, Garden.Bg))).safeDrawingPadding()) {
        if (aside == "account") {
            // Signed in: the account has the answers, so the setup is over once you leave this page.
            fun leave() { if (store.email.isNotEmpty()) { open(null); store.finishSetup(offer = false) } else aside = "" }
            BackHandler { leave() }
            AccountScreen(store, remember(content) { Cloud(content.syncUrl, content.syncKey) }, ::leave)
            return@Box
        }
        if (aside == "privacy") {
            BackHandler { aside = "" }
            MealPage { PrivacyPage(content) { aside = "" } }
            return@Box
        }
        BackHandler(enabled = at > 0) { go(at - 1) }
        key(at) { MealPage(rememberScrollState()) {
            if (at == 0) { Welcome({ go(1) }, { aside = "account" }, { aside = "privacy" }); return@MealPage }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { ScreenHeader(listOf("What brings you here?", "About you", "Training", "Food", "Your day", "Your plan")[at - 1], "", { go(at - 1) }, "Step $at of $LAST") }
                if (at < LAST) TextButton(onClick = { go(at + 1) }, modifier = Modifier.heightIn(min = 48.dp).align(Alignment.Top)) { Text("Skip") }
            }
            Bar(at / LAST.toFloat(), Garden.Apricot)
            when (at) {
                1 -> Options("Pick all that fit", REASONS, picked(reasons), many = true) { reasons = flipReason(picked(reasons), it).joinToString(",") }
                2 -> {
                    Note("Used only to work out your calorie and protein target.")
                    Input(name, "Name (optional)") { name = it.take(40) }
                    Text("Sex (for the formula)", color = Garden.Muted)
                    Chips { Chip("Male", sex == "male", Role.RadioButton) { sex = "male" }; Chip("Female", sex == "female", Role.RadioButton) { sex = "female" } }
                    Input(age, "Age", true) { age = it }
                    Input(height, "Height (cm)", true) { height = it }
                    Input(weight, "Weight (kg)", true) { weight = it }
                    if ("lose" in picked(reasons)) Input(goal, "Goal weight (kg)", true) { goal = it }
                    Options("Activity outside workouts", content.activity.map { (v, label) -> Triple(v.toString(), label, "") }, activity.toString()) { activity = it.toDouble() }
                }
                3 -> {
                    Options("How much do you train now?", listOf(Triple("new", "New to training", ""), Triple("some", "I train now and then", ""), Triple("fit", "I train every week", "")), level) { level = it }
                    Options("What do you have at home?", listOf(Triple("bw", "No equipment", "Bodyweight; some exercises use a pullup bar"), Triple("db", "Dumbbells and a bench", "")), gear) { gear = it }
                    GroupLabel("Which days suit you?")
                    Chips { DAY_NAMES.forEachIndexed { i, d -> Chip(d, "${i + 1}" in picked(days), Role.Checkbox) { days = flip(days, "${i + 1}") } } }
                }
                4 -> {
                    Note("The meal plan is home-cooked Indian and everyday European dishes, all halal.")
                    Options("What do you eat?", DIET_NAMES, diet) { diet = it }
                    Options("Bread with meals", listOf(Triple("roti", "Home-made roti", ""), Triple("durum", "Shop-bought dürüm", "")), bread) { bread = it }
                    GroupLabel("Leave out of the meal plan")
                    Chips { AVOID.forEach { (id, label) -> Chip(label, id in picked(avoid), Role.Checkbox) { avoid = flip(avoid, id) } } }
                    Note("You can leave out any other food or dish later, in Meal. If you have an allergy, always check the recipe and the label yourself.")
                }
                5 -> {
                    Note("Your routine is built around these times.")
                    Time("Wake up", wake) { wake = it }
                    Time("Sleep", sleep) { sleep = it }
                    Options("Do you work shifts?", listOf(Triple("none", "No", ""),
                        Triple("morning", "Yes, early shift this week", "${content.shifts.getValue("morning").hours}, the late shift next week"),
                        Triple("evening", "Yes, late shift this week", "${content.shifts.getValue("evening").hours}, the early shift next week")), shift) { shift = it }
                    Panel {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = pray, role = Role.Checkbox) { pray = it }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Checkbox(checked = pray, onCheckedChange = null)
                            Column { Text("Show prayer times", color = Garden.Text); Text("You choose your city at the end.", color = Garden.Muted, fontSize = TextSize.Label) }
                        }
                    }
                }
                LAST -> {
                    val t = store.targets(today); val now = store.lastWeight(today); val aim = store.goalWeight
                    val losing = t != null && aim != null && now != null && aim < now - 0.2f
                    if (t != null) Panel {
                        Text("${thousands(t.kcal)} kcal and ${t.protein} g protein a day", color = Garden.Apricot, style = MaterialTheme.typography.titleLarge)
                        Text("${if (losing) "Aims to lose about ${short(store.rate.toDouble())} kg a week." else "Enough to hold your weight."} It follows your weight as you log it.", color = Garden.Muted, modifier = Modifier.padding(top = 4.dp))
                    } else Note("Without your age, height and weight there is no calorie target yet. You can add them later in Profile.")
                    val training = content.training(store)
                    Text("Training: ${training.plan.name} on ${training.days.sorted().joinToString(", ") { DAY_NAMES[it - 1] }}.", color = Garden.Text)
                    if (losing) Options("How fast to lose", content.rates.map { (v, label) -> Triple(v.toString(), label, "") }, rate.toString()) { rate = it.toDouble(); store.hpSet("rate" to rate) }
                    GroupLabel("Daily goals")
                    Input(steps, "Steps a day", true) { steps = it }
                    Input(sleepHours, "Sleep (h)", true) { sleepHours = it }
                    Input(water, "Water (L)", true) { water = it }
                }
            }
            if (problem.isNotEmpty()) Text(problem, color = Garden.Warn, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            BigButton(if (at < LAST) "Next" else "Open Today") { next() }
        } }
    }
}

@Composable
private fun Welcome(start: () -> Unit, account: () -> Unit, privacy: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Mark { BOOT_MS.toFloat() }
        Text("Welcome to Mizan", style = MaterialTheme.typography.displaySmall, color = Garden.Text, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Text("Training, food, prayer and your day, in one place. Setting it up takes about a minute.", color = Garden.Muted, textAlign = TextAlign.Center)
        Text("What you enter stays on this phone unless you sign in.", color = Garden.Muted, textAlign = TextAlign.Center)
        BigButton("Start", start)
        OutlinedButton(onClick = account, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("I already have an account") }
        TextButton(onClick = privacy, modifier = Modifier.heightIn(min = 48.dp)) { Text("Privacy & terms") }
    }
}

@Composable
private fun Note(text: String) = Text(text, color = Garden.Muted)

/** "Just keep track" stands alone: ticking it clears the others, and ticking another clears it. */
internal fun flipReason(on: List<String>, id: String): List<String> = when {
    id in on -> on - id
    id == "track" -> listOf(id)
    else -> on - "track" + id
}

/** One question with one answer: (id, title, a quieter line). */
@Composable
private fun Options(question: String, list: List<Triple<String, String, String>>, chosen: String, pick: (String) -> Unit) = Options(question, list, listOf(chosen), false, pick)

/** The same question with one answer, or with several when [many]. */
@Composable
private fun Options(question: String, list: List<Triple<String, String, String>>, chosen: List<String>, many: Boolean, pick: (String) -> Unit) {
    GroupLabel(question)
    RowGroup(list.map { (id, title, sub) -> {
        val on = id in chosen
        val tap = if (many) Modifier.toggleable(on, role = Role.Checkbox) { pick(id) } else Modifier.selectable(on, role = Role.RadioButton) { pick(id) }
        Row(Modifier.fillMaxWidth().then(tap).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tick(on)
            Column(Modifier.weight(1f)) { Text(title, color = Garden.Text); if (sub.isNotEmpty()) Text(sub, color = Garden.Muted, fontSize = TextSize.Label) }
        }
    } })
}

@Composable
private fun Time(label: String, value: String, pick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("$label: $value") }
    if (open) TimeDialog(label, value, { open = false }) { pick(it); open = false }
}

/** On Today after the setup, once a workout or a meal is logged: keep it in your account too? */
@Composable
internal fun AccountOffer(store: Store, content: Content, signIn: () -> Unit) {
    if (!store.offerAccount || store.email.isNotEmpty() || content.syncUrl.isEmpty() || (store.mealLog.isEmpty() && store.lifeList("wo:").isEmpty())) return
    Panel {
        Text("Save this to your account?", color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        Text("Right now it is only on this phone. Signed in, it is backed up and on your other devices too.", color = Garden.Muted, modifier = Modifier.padding(vertical = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { store.closeOffer() }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Not now") }
            androidx.compose.material3.Button(onClick = signIn, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text("Sign in") }
        }
    }
}
