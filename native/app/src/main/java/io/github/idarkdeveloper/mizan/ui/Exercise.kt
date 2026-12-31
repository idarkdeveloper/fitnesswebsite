package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.semantics.heading
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Draft
import io.github.idarkdeveloper.mizan.data.Ladder
import io.github.idarkdeveloper.mizan.data.Step
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.focusOf
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.workouts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
private fun ExPage(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

private fun targetText(t: Training, s: Step): String = levelText(s, t.workingLevel(s))

/** The Exercise tab: today's session, your plan, every exercise ladder, and the workout itself. */
@Composable
fun ExerciseScreen(t: Training, content: Content, autoStart: Boolean = false, onFinished: () -> Unit = {}, onStarted: () -> Unit = {}) {
    val day = todayKey()
    var saved by rememberSaveable { mutableStateOf("") }     // the summary of the workout just saved
    var quick by rememberSaveable { mutableStateOf(false) }  // "Log sets" returns to the exercise, a session returns to Today
    var section by rememberSaveable { mutableStateOf("list") }   // "list" (Exercises) or "progress"
    var filter by rememberSaveable { mutableStateOf("all") }
    var inner by rememberSaveable { mutableStateOf("") }     // "", "plans", "workout", "ladder:<id>", "step:<ladder>:<index>"
    var walk by remember { mutableStateOf(false) }           // the steps editor of a rest day's "Log a walk"
    if (walk) FormSheet("Steps", listOf(Field("steps", "Steps today", Kind.NUMBER, t.store.get(day, "steps")?.toInt()?.toString().orEmpty(), max = 6)), "Save", { walk = false },
        validate = { if ((it["steps"]?.toIntOrNull() ?: 0) <= 0) "Enter your step count." else null },
    ) { v -> t.store.setByHand(day, "steps", v["steps"]!!.toFloat()); walk = false; Toasts.show("Steps saved") }
    fun up() { inner = if (inner.startsWith("step:") && inner.endsWith(":records")) "records" else if (inner.startsWith("step:") || inner.startsWith("swap:")) "ladder:" + inner.split(":")[1] else "" }
    BackHandler(enabled = inner.isNotEmpty()) { up() }
    LaunchedEffect(exerciseLink) { exerciseLink?.let { inner = it; exerciseLink = null } }   // a link on Today
    val session = t.session(day)
    LaunchedEffect(autoStart) { if (autoStart) { saved = ""; if (t.store.draft == null) t.start(day); onStarted() } }   // "Start workout" on Today

    // A workout in progress, and then its summary, take over the tab.
    Draft.parse(t.store.draft)?.let { d ->
        quick = d.quick
        WorkoutScreen(t, content, { s -> saved = s?.let(::summaryJson).orEmpty(); if (!d.quick) { inner = ""; if (s == null) onFinished() } }) { if (!d.quick) onFinished() }
        return
    }
    summaryFrom(t, saved)?.let { s -> SummaryScreen(t, s) { saved = ""; if (!quick) onFinished() }; return }

    when {
        inner == "plans" -> ExPage { RoutinePicker(t) { inner = "" } }
        inner.startsWith("ladder:") -> t.ladder(inner.substringAfter(":"))?.let { l ->
            val cur = t.current(l)
            ExPage {
                ScreenHeader(l.name, "") { inner = "" }
                Photo(content, listOf(l.id, l.steps[0].id), Modifier.fillMaxWidth().height(230.dp))
                Text("${l.name} stages", style = MaterialTheme.typography.headlineMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
                Text("${l.blurb} Browse the ${l.steps.size} stages below and pick one you can do comfortably and safely. When in doubt, start with stage 1 and work your way up.", color = Garden.Muted)
                l.steps.forEachIndexed { i, s ->
                    val mastered = t.levelsDone(s) >= 3
                    val here = t.isStarted(l) && i == cur
                    val begun = here || t.levelsDone(s) > 0      // a level only says something once you have started it
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button) { inner = "step:${l.id}:$i" }
                            .semantics(mergeDescendants = true) { contentDescription = "Stage ${i + 1} of ${l.steps.size}: ${s.name}. ${if (here) "Current. " else ""}${if (mastered) "Mastered" else if (begun) "Level ${t.workingLevel(s)} of 3" else ""}".trim() },
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Photo(content, listOf(s.id, l.id, l.steps[0].id), Modifier.weight(0.46f).aspectRatio(16f / 9f))
                        Column(Modifier.weight(0.54f)) {
                            Text("Stage ${i + 1} of ${l.steps.size}${if (here) " · Current" else ""}", color = if (here) Garden.Apricot else Garden.Muted, fontSize = TextSize.Label)
                            Text(s.name, style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                            if (begun) Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LevelRing(t.levelsDone(s))
                                Text(if (mastered) "Mastered" else "Level ${t.workingLevel(s)} of 3", color = Garden.Text)
                            }
                        }
                    }
                }
            }
        } ?: run { inner = "" }
        inner.startsWith("step:") -> inner.split(":").let { p -> t.ladder(p[1])?.let { l -> p[2].toInt().takeIf { it in l.steps.indices }?.let { l to it } } }?.let { (l, i) ->
            key(l.id, i) { ProgressionScreen(t, content, l, i, { inner = "step:${l.id}:$it" }, { inner = "swap:${l.id}" }) { up() } }
        } ?: run { inner = "" }
        inner.startsWith("swap:") -> t.ladder(inner.substringAfter(":"))?.let { l -> SwapScreen(t, l, { inner = "step:${l.id}:$it" }) { up() } } ?: run { inner = "" }
        inner.startsWith("wo:") -> t.store.workouts().firstOrNull { it.id == inner.substringAfter(":") }?.let { w -> ExPage { WorkoutDetail(t, w) { inner = "" } } } ?: run { inner = "" }
        inner == "mobility" -> ExPage { Mobility(t, day) { inner = "" } }
        inner == "records" -> RecordsScreen(t, { id -> t.find(id)?.let { inner = "step:${it.ladder.id}:${it.index}:records" } }, { now -> inner = ""; if (now) t.start(day) }) { inner = "" }
        else -> ExPage {
            ScreenHeader("Exercise", "${t.ladders.size} exercises · ${t.masteredCount()} mastered")
            Chips(listOf("list" to "Exercises", "progress" to "Progress"), section) { section = it }
            if (section == "progress") ProgressPanel(t, content, { inner = it }) { section = "list" }
            else {
            Panel {
                Text("Today's workout", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = TextSize.Small)
                if (session.isEmpty()) {
                    Text("Rest day", style = MaterialTheme.typography.headlineSmall, color = Garden.Text, modifier = Modifier.semantics { heading() })
                    Text("A walk or some mobility work helps you recover.", color = Garden.Muted)
                    Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { walk = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Log a walk") }
                        OutlinedButton(onClick = { inner = "mobility" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("10-min mobility") }
                    }
                } else {
                    session.forEach { l -> val s = l.steps[t.current(l)]; ListRow(s.name, targetText(t, s), { inner = "step:${l.id}:${t.current(l)}" }) { Chevron() } }
                    if (t.didWorkout(day)) Text("Done for today. Well done.", color = Garden.Leaf, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 8.dp))
                    Column(Modifier.padding(top = 8.dp)) { BigButton(if (t.didWorkout(day)) "Train again" else "Start workout") { t.start(day) } }
                }
            }
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text(t.plan.name, style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() }); Text(t.plan.desc, color = Garden.Muted, fontSize = TextSize.Label) }
                    TextButton(onClick = { inner = "plans" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Change") }
                }
                Text("Training days", color = Garden.Muted, fontSize = TextSize.Small, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { d ->
                        val on = d in t.days; val name = DayOfWeek.of(d).getDisplayName(TextStyle.FULL, Locale.UK)
                        Text(
                            name.take(1), textAlign = TextAlign.Center, color = if (on) Garden.Ink else Garden.Muted, fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Garden.Apricot else Garden.Surface2)
                                .clickable(role = Role.Checkbox) { if (!t.toggleDay(d)) Toasts.show("Keep at least one training day") }.semantics { selected = on; contentDescription = name }.heightIn(min = 48.dp).padding(vertical = 13.dp),
                        )
                    }
                }
                Text("${t.days.size} ${if (t.days.size == 1) "day" else "days"} per week. Most people do well with 3–4.", color = Garden.Muted, fontSize = TextSize.Small, modifier = Modifier.padding(top = 8.dp))
            }
            Text("${t.totalSteps} stages in all, easiest first", color = Garden.Muted, fontSize = TextSize.Label)
            Chips(listOf("all" to "All", "progress" to "In progress", "new" to "Not started"), filter) { filter = it }
            val shown = t.ladders.filter { filter == "all" || t.isStarted(it) == (filter == "progress") }
            if (shown.isEmpty()) Text(if (filter == "progress") "Nothing in progress yet. Pick an exercise and start with stage 1." else "You have started every exercise.", color = Garden.Muted)
            listOf("With dumbbells" to shown.filter { it.id.startsWith("db-") }, "Bodyweight" to shown.filter { !it.id.startsWith("db-") }).forEach { (title, list) ->
                if (list.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 8.dp)) {
                        Text(title, style = MaterialTheme.typography.headlineMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
                        Text("  ${list.size}", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(bottom = 4.dp))
                    }
                    list.chunked(2).forEach { pair ->
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            pair.forEach { l -> LadderCard(t, content, l, Modifier.weight(1f)) { inner = "ladder:${l.id}" } }
                            if (pair.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            }
            }
        }
    }
}

/** The web app's "Choose a routine": build one around body parts, or take a ready-made one. */
@Composable
internal fun RoutinePicker(t: Training, back: () -> Unit) {
    val focus = t.focus
    var picked by rememberSaveable { mutableStateOf("") }        // the equipment tab before a body part is picked
    val gear = picked.ifEmpty { focus?.gear ?: "db" }
    val current = focus?.let { t.focusPlan(it.parts, gear) }
    val chosenParts = current?.let { focusOf(it.id)?.parts }.orEmpty()
    fun names(ses: List<String>) = ses.mapNotNull { t.ladder(it)?.name?.removePrefix("Dumbbell ") }.joinToString(", ")
    ScreenHeader("Choose a routine", "", back)
    Text("Which body parts do you want to focus on?", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
    Text("Pick one or several, or the whole body. Mizan builds the sessions around them and, with one or two areas, adds a little for the rest of the body so you stay balanced.", color = Garden.Muted, fontSize = TextSize.Label)
    Chips(listOf("db" to "Dumbbells + bench", "bw" to "Bodyweight only"), gear) { picked = it; t.focusGear(it) }
    RowGroup(t.focusParts.map { p ->
        {
            val on = p.id in chosenParts
            Row(
                Modifier.fillMaxWidth().toggleable(value = on, role = Role.Checkbox) { t.toggleFocus(p.id, gear) }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Tick(on)
                Column(Modifier.weight(1f)) { Text(p.label, color = Garden.Text, fontSize = TextSize.Row); Text(p.desc, color = Garden.Muted, fontSize = TextSize.Label) }
            }
        }
    })
    current?.let { c ->
        Panel {
            Text(c.name, style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            c.sessions.forEachIndexed { i, ses -> Text("Session ${i + 1}: ${names(ses)}.", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp)) }
        }
        BigButton("Use this routine", back)
    }
    Text("Or pick a ready-made routine", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() }.padding(top = 8.dp))
    RowGroup(t.plans.map { p ->
        {
            ListRow(p.name, p.desc + if (p.sessions.size > 1) " ${p.sessions.size} rotating sessions." else "", { t.choosePlan(p.id); Toasts.show("Routine: ${p.name}"); back() }, leading = { Tick(p.id == t.plan.id) })
        }
    })
}

/** A photo from the web app's exercise pictures: the first of [ids] that has one. While it loads, or without one, the exercise's figure in the theme's colour. */
@Composable
internal fun Photo(content: Content, ids: List<String>, modifier: Modifier, shape: Shape = RoundedCornerShape(18.dp)) {
    val id = ids.firstOrNull { content.hasPicture(it) }
    val bitmap by produceState<ImageBitmap?>(null, id) { value = id?.let { withContext(Dispatchers.IO) { content.picture(it)?.asImageBitmap() } } }
    Box(modifier.clip(shape)) {
        if (bitmap == null) Figure(remember(ids) { ids.firstNotNullOfOrNull { content.art(it) } }, Modifier.fillMaxSize())
        bitmap?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

/** One exercise in the grid: its photo, name, where you are, and a dot per stage. */
@Composable
private fun LadderCard(t: Training, content: Content, l: Ladder, modifier: Modifier, onClick: () -> Unit) {
    val cur = t.current(l); val started = t.isStarted(l); val step = l.steps[cur]
    val sub = if (started) "${if (t.levelsDone(step) >= 3) "Mastered" else "Level ${t.workingLevel(step)}"} · ${cur + 1} of ${l.steps.size}" else "Not started · ${l.steps.size} stages"
    Surface(onClick = onClick, modifier = modifier.testTag("ladder-${l.id}").semantics { contentDescription = "${l.name}: $sub" }, shape = RoundedCornerShape(22.dp), color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border)) {
        Column {
            Photo(content, if (started) listOf(step.id, l.id, l.steps[0].id) else listOf(l.id, l.steps[0].id), Modifier.fillMaxWidth().aspectRatio(4f / 3f))
            Column(Modifier.padding(14.dp)) {
                Text(l.name, style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                Text(sub, color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 2.dp))
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    l.steps.forEachIndexed { i, s ->
                        Box(Modifier.weight(1f).height(4.dp).clip(CircleShape).background(when { t.levelsDone(s) >= 3 -> Garden.Leaf; started && i == cur -> Garden.Apricot; else -> Garden.Surface2 }))
                    }
                }
            }
        }
    }
}

/** An empty ring at level 1, an apricot ring once a level is done, a tick when mastered. */
@Composable
private fun LevelRing(done: Int) {
    if (done >= 3) Tick(true) else Box(Modifier.size(26.dp).border(if (done > 0) 4.dp else 2.dp, if (done > 0) Garden.Apricot else Garden.Muted, CircleShape))
}

private val MOBILITY = listOf("catcow", "hipcircles", "armcircles", "trunkrot", "legswings", "glutebridge", "deadbug", "shoulderopen", "march")

/** The web app's rest-day "10-min mobility"; Done ticks rt:mobility. */
@Composable
private fun Mobility(t: Training, day: String, back: () -> Unit) {
    ScreenHeader("10-min mobility", "Slow and easy, no pain. About a minute each, with a breather between.", back)
    RowGroup(MOBILITY.mapNotNull { t.moves[it] }.mapIndexed { i, m ->
        {
            val amount = m.seconds?.let { "${it * (if (m.perSide) 2 else 1) + 20} s" } ?: "${m.reps}${if (m.perSide) " each side" else ""}, twice"
            ListRow("${i + 1}. ${m.name} · $amount", m.how)
        }
    })
    BigButton("✓ Done") { t.store.set(day, "rt:mobility", 1f); back() }
}
