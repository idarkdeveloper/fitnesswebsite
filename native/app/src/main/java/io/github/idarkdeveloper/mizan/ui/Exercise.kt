package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Ladder
import io.github.idarkdeveloper.mizan.data.Step
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.todayKey
import kotlinx.coroutines.delay
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
private fun ExPage(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

private fun targetText(t: Training, s: Step): String = t.target(s).let { (sets, n) -> "$sets × $n ${if (s.hold) "seconds" else "reps"}${if (s.perSide) " each side" else ""}" }

/** The Exercise tab: today's session, your plan, every exercise ladder, and the workout itself. */
@Composable
fun ExerciseScreen(t: Training) {
    val day = todayKey()
    var inner by rememberSaveable { mutableStateOf("") }     // "", "plans", "workout", "ladder:<id>", "step:<ladder>:<index>"
    BackHandler(enabled = inner.isNotEmpty()) { inner = if (inner.startsWith("step:")) "ladder:" + inner.split(":")[1] else "" }
    val session = t.session(day)

    when {
        inner == "workout" && session.isNotEmpty() -> WorkoutScreen(t, session, day) { inner = "" }
        inner == "plans" -> ExPage {
            ScreenHeader("Choose a plan", "It decides which exercises each session has.") { inner = "" }
            RowGroup(t.plans.map { p -> { ListRow(p.name, p.desc, { t.choosePlan(p.id); inner = "" }, leading = { Tick(p.id == t.plan.id) }) } })
        }
        inner.startsWith("ladder:") -> t.ladder(inner.substringAfter(":"))?.let { l ->
            val cur = t.current(l)
            ExPage {
                ScreenHeader(l.name, l.blurb) { inner = "" }
                RowGroup(l.steps.mapIndexed { i, s ->
                    val done = t.levelsDone(s);
                    { ListRow(s.name, when { i < cur || done >= 3 -> "Mastered"; i == cur -> "You are here · level ${t.workingLevel(s)} of 3 · ${targetText(t, s)}"; else -> "Later" },
                        { inner = "step:${l.id}:$i" }, leading = { Tick(i < cur || done >= 3) }) { Chevron() } }
                })
            }
        } ?: run { inner = "" }
        inner.startsWith("step:") -> inner.split(":").let { p -> t.ladder(p[1])?.steps?.getOrNull(p[2].toInt()) }?.let { s ->
            ExPage {
                ScreenHeader(s.name, listOf(s.primary.joinToString(", "), s.secondary.joinToString(", ").let { if (it.isEmpty()) "" else "also $it" }).filter { it.isNotEmpty() }.joinToString(" · ")) { inner = "ladder:" + inner.split(":")[1] }
                Panel { Text(s.overview, color = Garden.Text) }
                Panel {
                    Text("Three levels", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                    s.levels.forEachIndexed { i, (sets, n) -> Text("Level ${i + 1}: $sets × $n ${if (s.hold) "seconds" else "reps"}", color = if (i < t.levelsDone(s)) Garden.Leaf else Garden.Muted, modifier = Modifier.padding(top = 4.dp)) }
                }
                if (s.steps.isNotEmpty()) Panel {
                    Text("How to do it", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                    s.steps.forEachIndexed { i, x -> Text("${i + 1}. $x", color = Garden.Text, modifier = Modifier.padding(top = 6.dp)) }
                }
                if (s.easier.isNotEmpty()) Panel { Text("Too hard?", color = Garden.Lilac, fontWeight = FontWeight.Bold); Text(s.easier, color = Garden.Text) }
                if (s.harder.isNotEmpty()) Panel { Text("Too easy?", color = Garden.Lilac, fontWeight = FontWeight.Bold); Text(s.harder, color = Garden.Text) }
            }
        } ?: run { inner = "" }
        else -> ExPage {
            ScreenHeader("Exercise", if (session.isEmpty()) "Rest day. A walk or some mobility helps you recover." else if (t.didWorkout(day)) "Today's workout is done." else "${session.size} exercises today.")
            Panel {
                Text("Today's workout", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                if (session.isEmpty()) Text("Rest day", style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
                else {
                    session.forEach { l -> val s = l.steps[t.current(l)]; ListRow(s.name, targetText(t, s), { inner = "step:${l.id}:${t.current(l)}" }) { Chevron() } }
                    if (t.didWorkout(day)) Text("Done for today. Well done.", color = Garden.Leaf, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    else Column(Modifier.padding(top = 8.dp)) { BigButton("Start workout") { inner = "workout" } }
                }
            }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(t.plan.name, style = MaterialTheme.typography.titleMedium, color = Garden.Text); Text(t.plan.desc, color = Garden.Muted, fontSize = 14.sp) }
                    TextButton(onClick = { inner = "plans" }) { Text("Change") }
                }
                Text("Training days", color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { d ->
                        val on = d in t.days; val name = DayOfWeek.of(d).getDisplayName(TextStyle.FULL, Locale.UK)
                        Text(
                            name.take(1), textAlign = TextAlign.Center, color = if (on) Garden.Ink else Garden.Muted, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Garden.Apricot else Garden.Surface2)
                                .clickable(role = Role.Checkbox) { t.toggleDay(d) }.semantics { selected = on; contentDescription = name }.heightIn(min = 48.dp).padding(vertical = 13.dp),
                        )
                    }
                }
            }
            GroupLabel("All exercises")
            RowGroup(t.ladders.map { l -> { ListRow(l.name, "Step ${t.current(l) + 1} of ${l.steps.size}: ${l.steps[t.current(l)].name}", { inner = "ladder:${l.id}" }) { Chevron() } } })
        }
    }
}

/** The workout: one set at a time, a rest between sets, and a summary at the end. */
@Composable
private fun WorkoutScreen(t: Training, session: List<Ladder>, day: String, close: () -> Unit) {
    var ex by rememberSaveable { mutableIntStateOf(0) }
    val results = remember { session.map { mutableStateListOf<Int>() } }
    var rest by remember { mutableIntStateOf(0) }
    var summary by remember { mutableStateOf<List<String>?>(null) }
    LaunchedEffect(rest > 0) { while (rest > 0) { delay(1000); rest-- } }

    summary?.let { ups ->
        ExPage {
            ScreenHeader("Workout done", "Saved for ${longDate(day)}.")
            Panel {
                if (ups.isEmpty()) Text("Every set counts. Hit the target in each set to finish a level.", color = Garden.Text)
                else { Text("Level finished", color = Garden.Leaf, fontWeight = FontWeight.Bold); ups.forEach { Text(it, color = Garden.Text) } }
            }
            BigButton("Back to Exercise", close)
        }
        return
    }

    val ladder = session[ex]; val step = ladder.steps[t.current(ladder)]; val (sets, target) = t.target(step)
    var amount by remember(ex, results[ex].size) { mutableIntStateOf(target) }
    val unit = if (step.hold) "seconds" else "reps"
    ExPage {
        ScreenHeader(step.name, "Exercise ${ex + 1} of ${session.size} · set ${results[ex].size + 1} of $sets · target $target $unit${if (step.perSide) " each side" else ""}", close)
        if (rest > 0) Panel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Rest", color = Garden.Muted)
                Text("$rest s", style = MaterialTheme.typography.displaySmall, color = Garden.Apricot)
                TextButton(onClick = { rest = 0 }) { Text("Skip rest") }
            }
        } else Panel {
            Text("How many $unit did you do?", color = Garden.Muted)
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                OutlinedIconButton(onClick = { amount = (amount - 1).coerceAtLeast(0) }, modifier = Modifier.size(56.dp), shape = CircleShape) { Icon(Icons.Outlined.Remove, "One less") }
                Text("$amount", style = MaterialTheme.typography.displaySmall, color = Garden.Text, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 28.dp))
                OutlinedIconButton(onClick = { amount++ }, modifier = Modifier.size(56.dp), shape = CircleShape) { Icon(Icons.Outlined.Add, "One more") }
            }
            BigButton("Set done") {
                results[ex].add(amount)
                if (results[ex].size >= sets) {
                    if (ex < session.size - 1) { ex++; rest = 60 }
                    else summary = t.finish(day, session.mapIndexed { i, l -> l to results[i].toList() }.toMap())
                } else rest = 60
            }
        }
        if (results[ex].isNotEmpty()) Text("Sets so far: ${results[ex].joinToString(", ")}", color = Garden.Muted)
        if (step.steps.isNotEmpty()) Panel {
            Text("How to do it", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
            step.steps.forEachIndexed { i, x -> Text("${i + 1}. $x", color = Garden.Text, modifier = Modifier.padding(top = 6.dp)) }
        }
        OutlinedButton(onClick = close, modifier = Modifier.heightIn(min = 48.dp)) { Text("Stop without saving") }
    }
}
