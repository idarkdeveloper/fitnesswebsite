package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.hpSet
import io.github.idarkdeveloper.mizan.data.learnedBurn
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.todayKey
import java.util.Locale

private fun field(store: Store, key: String): String = store.hp().optDouble(key).let { if (it.isNaN()) "" else Math.round(it).toString() }

private fun trim(v: Float): String = "%.2f".format(Locale.UK, v).trimEnd('0').trimEnd('.')

/** "Targets & body profile": what the calorie and protein target is worked out from. */
@Composable
internal fun TargetsView(store: Store, content: Content, back: () -> Unit) {
    val p = store.hp()
    var sex by rememberSaveable { mutableStateOf(p.str("sex")) }
    var age by rememberSaveable { mutableStateOf(field(store, "age")) }
    var height by rememberSaveable { mutableStateOf(field(store, "height")) }
    var goal by rememberSaveable { mutableStateOf(store.goalWeight?.let { "%.1f".format(Locale.UK, it) } ?: "") }
    var activity by rememberSaveable { mutableStateOf(p.optDouble("activity", 1.375)) }
    var rate by rememberSaveable { mutableStateOf(p.optDouble("rate", 0.5)) }
    var adaptive by rememberSaveable { mutableStateOf(!p.has("adaptive") || p.optBoolean("adaptive")) }
    var error by remember { mutableStateOf("") }
    var steps by rememberSaveable { mutableStateOf(Math.round(store.stepGoal).toString()) }
    var sleep by rememberSaveable { mutableStateOf(trim(store.sleepGoal / 60f)) }
    var water by rememberSaveable { mutableStateOf(trim(store.waterGoal / 1000f)) }

    ScreenHeader("Targets & body profile", store.targets(todayKey())?.let { "Now: ${thousands(it.kcal)} kcal and ${it.protein} g protein a day" } ?: "Add sex, age and height to get your targets.", back)
    Text("Sex (for the formula)", color = Garden.Muted)
    Chips { Chip("Male", sex == "male", Role.RadioButton) { sex = "male" }; Chip("Female", sex == "female", Role.RadioButton) { sex = "female" } }
    Input(age, "Age", true) { age = it }
    Input(height, "Height (cm)", true) { height = it }
    Input(goal, "Goal weight (kg)", true) { goal = it }
    GroupLabel("Activity outside logged workouts")
    RowGroup(content.activity.map { (v, label) -> { ListRow(label, onClick = { activity = v }, leading = { Tick(activity == v) }) } })
    GroupLabel("How fast to lose")
    RowGroup(content.rates.map { (v, label) -> { ListRow(label, onClick = { rate = v }, leading = { Tick(rate == v) }) } })
    Text("Losing about 0.5–1% of your body weight a week is a common, sustainable pace. Your target never goes below 1,500 kcal (men) or 1,200 kcal (women).", color = Garden.Muted, fontSize = 14.sp)
    Panel {
        Row(Modifier.clickable(role = Role.Checkbox) { adaptive = !adaptive }.semantics(mergeDescendants = true) { selected = adaptive }.heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Tick(adaptive); Text("Learn my real burn from my logs", color = Garden.Text)
        }
        Text("Adjusts your target from 3 weeks of food and weigh-ins, like MacroFactor.", color = Garden.Muted, fontSize = 14.sp)
        val ad = store.learnedBurn(todayKey())
        Text(if (ad != null) "Your logs: you eat about ${thousands(ad.eaten)} kcal and your weight trend is ${if (ad.slope * 7 > 0) "+" else "−"}${"%.2f".format(Locale.UK, kotlin.math.abs(ad.slope * 7))} kg a week, so you burn about ${thousands(ad.tdee)} kcal a day. From ${ad.days} logged days and ${ad.weighIns} weigh-ins."
            else "Not enough data yet: log all your food on 10+ days and weigh in 6+ times over 2–3 weeks. Until then the formula is used.", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
    }
    GroupLabel("Daily goals")
    Input(steps, "Steps", true) { steps = it }
    Input(sleep, "Sleep (h)", true) { sleep = it }
    Input(water, "Water (L)", true) { water = it }
    if (error.isNotEmpty()) Text(error, color = Garden.Apricot)
    BigButton("Save") {
        val a = parseNum(age); val h = parseNum(height); val g = parseNum(goal)
        error = when {
            sex.isEmpty() || a == null || h == null -> "Add sex, age and height to get your targets"
            a < 14 || a > 100 || h < 100 || h > 250 -> "Check age (14–100) and height (100–250 cm)"
            goal.isNotBlank() && (g == null || g < 30 || g > 300) -> "Goal weight should be between 30 and 300 kg"
            else -> ""
        }
        if (error.isEmpty()) {
            store.hpSet("sex" to sex, "age" to Math.round(a!!), "height" to Math.round(h!!), "activity" to activity, "rate" to rate, "adaptive" to adaptive)
            store.changeGoalWeight(g?.let { (Math.round(it * 10) / 10.0).toFloat() })
            // the web app's limits; an empty box keeps the goal as it is
            store.changeGoals(
                steps = parseNum(steps)?.let { Math.round(it).toFloat().coerceIn(1000f, 50000f) } ?: store.stepGoal,
                sleep = parseNum(sleep)?.let { Math.round(it * 60).toFloat().coerceIn(240f, 720f) } ?: store.sleepGoal,
                water = parseNum(water)?.let { Math.round(it * 1000).toFloat().coerceIn(500f, 6000f) } ?: store.waterGoal,
            )
            Toasts.show("Targets saved")
            back()
        }
    }
}
