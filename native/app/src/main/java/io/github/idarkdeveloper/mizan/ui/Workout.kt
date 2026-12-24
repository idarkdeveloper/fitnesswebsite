package io.github.idarkdeveloper.mizan.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.amount
import io.github.idarkdeveloper.mizan.data.Badge
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Draft
import io.github.idarkdeveloper.mizan.data.Found
import io.github.idarkdeveloper.mizan.data.Outcome
import io.github.idarkdeveloper.mizan.data.Result
import io.github.idarkdeveloper.mizan.data.Signals
import io.github.idarkdeveloper.mizan.data.Step
import io.github.idarkdeveloper.mizan.data.Summary
import io.github.idarkdeveloper.mizan.data.Training
import io.github.idarkdeveloper.mizan.data.VoiceCoach
import io.github.idarkdeveloper.mizan.data.beats
import io.github.idarkdeveloper.mizan.data.bestSet
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.workouts
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** The rest times the web app offers. */
internal val REST_OPTIONS = listOf(30, 60, 90, 120, 180)
internal fun restLabel(s: Int): String = if (s < 60) "$s seconds" else "${if (s % 60 == 0) "${s / 60}" else "${s / 60.0}"} ${if (s == 60) "minute" else "minutes"}"
internal fun clockText(seconds: Long): String = "%d:%02d".format(seconds / 60, seconds % 60)

/** Open a YouTube tutorial in the YouTube app or the browser. */
internal fun openVideo(context: Context, id: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$id"))) }
        .onFailure { Toast.makeText(context, "No app can open this video", Toast.LENGTH_SHORT).show() }
}

private fun toast(context: Context, text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

private fun spokenName(s: Step) = s.name.replace(Regex("·\\s*([\\d.]+)\\s*kg"), "with $1 kilos").replace("·", ",")

/** What the voice coach says for a set: the exercise (on its first set), set number and target. */
private fun setLine(t: Training, d: Draft, r: Draft.SetRef): String {
    val s = t.find(d.entries[r.e].progId)!!.step; val target = t.target(s).second
    val goal = if (s.hold) "hold $target seconds" else "$target reps${if (s.perSide) " each side" else ""}"
    return "${if (r.s == 0) "${spokenName(s)}. " else ""}Set ${r.s + 1} of ${d.entries[r.e].values.size}. $goal."
}

/** Small bars, one per exercise or warm-up move: 0 to do, 1 current, 2 done. The current one is also taller. */
@Composable
internal fun Segments(states: List<Int>, modifier: Modifier = Modifier, label: String? = null) {
    Row(
        modifier.fillMaxWidth().then(if (label != null) Modifier.semantics { contentDescription = label } else Modifier.clearAndSetSemantics { }),
        horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        states.forEach { s -> Box(Modifier.weight(1f).height(if (s == 1) 8.dp else 5.dp).clip(CircleShape).background(when (s) { 2 -> Garden.Leaf; 1 -> Garden.Apricot; else -> Garden.Surface2 })) }
    }
}

/** The workout in progress (the draft in the Store): warm-up first, then one set at a time. */
@Composable
internal fun WorkoutScreen(t: Training, content: Content, onSaved: (Summary?) -> Unit, onDiscard: () -> Unit) {
    val store = t.store
    val d = Draft.parse(store.draft) ?: return
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var confirmCancel by remember { mutableStateOf(false) }
    var howTo by rememberSaveable { mutableStateOf(false) }
    val coach = remember { VoiceCoach(context) }
    DisposableEffect(Unit) { onDispose { coach.close() } }
    fun say(text: String) { if (store.voice) coach.say(text) }
    fun put(x: Draft) = store.changeDraft(x.json())

    fun discard() { store.changeDraft(null); coach.hush(); onDiscard() }
    fun cancel() { if (d.doneCount > 0) confirmCancel = true else discard() }
    BackHandler { if (howTo) howTo = false else cancel() }

    fun finish() {
        val x = Draft.parse(store.draft) ?: return
        // "Log sets" with nothing ticked counts every set that has a value, as in the web app.
        val entries = x.entries.map { e -> e.progId to e.values.filterIndexed { i, v -> if (x.quick && x.doneCount == 0) v > 0 else e.done[i] } }
        store.changeDraft(null)
        onSaved(t.commit(x.date, entries, if (x.quick) "Quick log" else t.plan.name))
    }

    fun endWarmup(x: Draft) { x.warm?.let { put(x.copy(warm = it.copy(done = true, end = 0), started = System.currentTimeMillis())) } }
    fun warmNext(x: Draft) {
        val w = x.warm ?: return
        if (w.i >= w.list.size - 1) endWarmup(x) else put(x.copy(warm = w.copy(i = w.i + 1, end = 0, switched = false)))
    }

    // One clock for the elapsed time, the rest, the hold and the warm-up timers. They are all stored as end or start times.
    LaunchedEffect(Unit) {
        var lastHeld = -1L; var lastSaid = -1L
        while (true) {
            now = System.currentTimeMillis()
            val x = Draft.parse(store.draft) ?: break
            val w = x.warm
            if (w != null && !w.done && w.end > 0) {
                val move = t.moves[w.list[w.i]]!!
                if (move.perSide && !w.switched && now >= w.end - move.seconds!! * 1000L) { Signals.beep(); toast(context, "Switch sides"); put(x.copy(warm = w.copy(switched = true))) }
                else if (now >= w.end) { Signals.beep(); Signals.buzz(context); warmNext(x) }
            }
            if (x.restEnd > 0) {
                val left = (x.restEnd - now + 999) / 1000
                if (left != lastSaid && (left == 10L || left in 1..3)) { lastSaid = left; say(if (left == 10L) "10 seconds" else "$left") }
                if (now >= x.restEnd) {
                    put(x.copy(restEnd = 0))
                    if (now - x.restEnd < 10_000) { x.current()?.let { say("Go. ${setLine(t, x, it)}") }; Signals.beep(); Signals.buzz(context); toast(context, "Rest over, next set") }
                }
            }
            val held = if (x.holdStart > 0) (x.holdMillis + now - x.holdStart) / 1000 else -1L
            val goal = x.current()?.let { r -> t.find(x.entries[r.e].progId)?.step?.let { t.target(it).second } }
            if (goal != null && lastHeld in 0 until goal && held >= goal) { Signals.beep(); Signals.buzz(context) }
            lastHeld = held
            delay(250)
        }
    }

    if (confirmCancel) AlertDialog(
        onDismissRequest = { confirmCancel = false }, containerColor = Garden.Surface,
        title = { Text("Discard this workout?") }, text = { Text("Sets you marked will not be saved.") },
        confirmButton = { Button(onClick = { confirmCancel = false; discard() }, colors = dangerButtonColors()) { Text("Discard workout") } },
        dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text("Keep going") } },
    )

    val warm = d.warm
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (warm != null && !warm.done) {
            LaunchedEffect(warm.i) {
                val m = t.moves[warm.list[warm.i]]!!
                say("${if (warm.i == 0) "Warm-up. " else ""}${m.name}. ${m.seconds?.let { "$it seconds" } ?: "${m.reps}"}${if (m.perSide) " each side" else ""}.")
            }
            WarmupView(t, d, now, ::cancel, { endWarmup(d) }, { warmNext(d) }, { i -> put(d.copy(warm = warm.copy(i = i, end = 0, switched = false))) }) { m ->
                put(d.copy(warm = warm.copy(end = System.currentTimeMillis() + m.seconds!! * 1000L * (if (m.perSide) 2 else 1), timed = warm.timed + warm.i, switched = false)))
            }
            return@Column
        }

        val cur = d.current()
        val ei = cur?.e ?: (d.entries.size - 1)
        val entry = d.entries[ei]
        val f: Found = t.find(entry.progId) ?: run { LaunchedEffect(Unit) { discard() }; return@Column }
        val step = f.step
        val (_, target) = t.target(step)
        val lvl = t.workingLevel(step)
        val mastered = t.levelsDone(step) >= 3
        val unit = if (step.hold) "s" else "reps"
        val resting = d.restEnd > 0 && cur != null
        val after = cur?.let { c -> d.allSets().firstOrNull { !d.isDone(it) && (it.e > c.e || (it.e == c.e && it.s > c.s)) } }
        LaunchedEffect(d.started, cur) { if (cur != null && d.restEnd == 0L) say(setLine(t, d, cur)) }

        fun rest(x: Draft) = x.copy(restEnd = System.currentTimeMillis() + store.restSeconds * 1000L, holdStart = 0, holdMillis = 0)
        fun recordSet(x: Draft, r: Draft.SetRef) {
            val marked = x.setDone(r, true).copy(cur = null)
            val next = marked.current()
            // A new record is said once per exercise, at the set that beats your best.
            val e = x.entries[r.e]; val history = store.workouts()
            val was = beats(history, e.progId, e.values[r.s])?.takeIf { e.values.indices.none { i -> i != r.s && e.done[i] && beats(history, e.progId, e.values[i]) != null } }
            val news = if (was != null) "New record! " else ""
            if (was != null) Toasts.show("New record: ${t.find(e.progId)?.step?.let { amount(it, e.values[r.s]) } ?: e.values[r.s]}, was $was")
            if (next != null) { put(rest(marked)); say("${news}Set done. Rest ${store.restSeconds} seconds.") }
            else { put(marked.copy(restEnd = 0, holdStart = 0, holdMillis = 0)); say("${news}Last set done. Great work. Tap finish to save your workout.") }
        }

        // Top bar
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = ::cancel) { Icon(Icons.Outlined.Close, "Cancel workout", tint = Garden.Text) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (d.quick) "Log ${step.name}" else t.plan.name, color = Garden.Text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text("${clockText(maxOf(0L, (now - d.started) / 1000))} elapsed", color = Garden.Muted, fontSize = 13.sp)
            }
            IconButton(onClick = { store.changeVoice(!store.voice); if (store.voice) coach.say("Voice coach on.") else coach.hush(); toast(context, if (store.voice) "Voice coach on" else "Voice coach off") }) {
                Icon(if (store.voice) Icons.AutoMirrored.Outlined.VolumeUp else Icons.AutoMirrored.Outlined.VolumeOff, "Voice coach ${if (store.voice) "on" else "off"}", tint = Garden.Text)
            }
        }
        Segments(d.entries.mapIndexed { i, x -> if (x.done.all { it }) 2 else if (i == ei && cur != null) 1 else 0 }, label = "Exercise ${ei + 1} of ${d.entries.size}")

        // The exercise
        Photo(content, listOf(step.id, f.ladder.id, f.ladder.steps[0].id), Modifier.fillMaxWidth().height(200.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${f.ladder.name} · ${f.index + 1} of ${f.ladder.steps.size} · ${if (mastered) "Mastered" else "Level $lvl"}", color = Garden.Muted, fontSize = 13.sp)
                Text(step.name, style = MaterialTheme.typography.headlineMedium, color = Garden.Text)
            }
            OutlinedButton(onClick = { howTo = !howTo }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (howTo) "Close" else "How to") }
        }
        if (howTo) Panel {
            t.videoId(step.id)?.let { id -> OutlinedButton(onClick = { openVideo(context, id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Icon(Icons.Outlined.PlayArrow, null); Text(" Watch how (video)") } }
            step.steps.forEachIndexed { i, x -> Text("${i + 1}. $x", color = Garden.Text, modifier = Modifier.padding(top = 6.dp)) }
            if (step.cues.isNotEmpty()) Text("Form cues", color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 12.dp))
            step.cues.forEach { Text("• $it", color = Garden.Text, modifier = Modifier.padding(top = 4.dp)) }
        }

        val main: @Composable () -> Unit = {
            when {
                cur == null -> BigButton(if (d.quick) "Save sets" else "✓ Finish workout", ::finish)
                resting -> Button(onClick = { put(d.copy(restEnd = 0)); say(setLine(t, d, cur)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Text("Rest ${clockText(maxOf(0L, (d.restEnd - now + 999) / 1000))} · Skip", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                }
                else -> BigButton("Set done") { recordSet(d, cur) }
            }
        }
        val helper = when {
            cur == null -> "Every set is done. Save the workout to check your levels."
            resting -> "Up next: ${t.find(d.entries[cur.e].progId)!!.step.name} · Set ${cur.s + 1}"
            after != null -> "Starts a ${store.restSeconds} s rest, then moves to ${if (after.e == cur.e) "set ${after.s + 1}" else t.find(d.entries[after.e].progId)!!.step.name}."
            else -> "Last set of the workout."
        }

        Panel {
            if (cur != null) {
                Text("Exercise ${ei + 1} of ${d.entries.size}", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text("Set ${cur.s + 1} of ${entry.values.size}", style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
                val best = remember(step.id) { bestSet(store.workouts(), step.id) }
                Text("Target $target $unit${if (step.perSide) " per side" else ""} · ${if (mastered) "mastered" else "level $lvl"}${best?.let { " · best $it" } ?: ""}", color = Garden.Muted)
                val last = if (cur.s > 0 && entry.done[cur.s - 1]) entry.values[cur.s - 1] else {
                    val prev = store.workouts().asReversed().firstNotNullOfOrNull { w -> w.entries.firstOrNull { it.progId == step.id } }
                    prev?.values?.getOrNull(minOf(cur.s, prev.values.size - 1))
                }
                Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatBox("Target", "$target $unit", Modifier.weight(1f))
                    StatBox("Last set", last?.let { "$it $unit" } ?: "–", Modifier.weight(1f))
                }
                val label = "${if (step.hold) "Seconds held" else "Reps done"}${if (step.perSide) ", per side" else ""}"
                Text(label, color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.fillMaxWidth().padding(top = 12.dp), textAlign = TextAlign.Center)
                Stepper(entry.values[cur.s], if (step.hold) 5 else 1, label, if (step.hold) "5 seconds less" else "One fewer rep", if (step.hold) "5 seconds more" else "One more rep") { put(d.setValue(cur, it)) }
                if (step.hold && !resting) HoldTimer(d, now, target, ::put) { seconds ->
                    toast(context, "Hold recorded: $seconds s")
                    recordSet(d.setValue(cur, seconds), cur)
                }
                if (!resting) RestRow(store.restSeconds) { store.changeRest(it) }
                Spacer(Modifier.height(10.dp))
            }
            main()
            Text(helper, color = Garden.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        }

        // All sets: tap to jump to one, tap a finished one to redo it
        RowGroup(d.allSets().map { r ->
            {
                val s = t.find(d.entries[r.e].progId)!!.step
                val done = d.isDone(r); val here = r == cur
                val name = "${s.name} · Set ${r.s + 1}"; val value = "${d.entries[r.e].values[r.s]} ${if (s.hold) "s" else "reps"}"
                Row(
                    Modifier.fillMaxWidth().background(if (here) Garden.Surface2 else Garden.Surface).clickable(role = Role.Button) {
                        put((if (done) d.setDone(r, false) else d).copy(cur = r.e to r.s, restEnd = 0, holdStart = 0, holdMillis = 0))
                    }.semantics(mergeDescendants = true) { contentDescription = "$name, $value, ${if (done) "done, tap to redo" else if (here) "current set" else "not done"}" }
                        .heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Tick(done)
                    Text(name, color = if (done) Garden.Muted else Garden.Text, fontWeight = if (here) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.weight(1f))
                    Text(value, color = Garden.Muted, fontSize = 14.sp)
                }
            }
        })
        TextButton(onClick = { put(d.addSet(ei)) }, modifier = Modifier.heightIn(min = 48.dp)) { Icon(Icons.Outlined.Add, null); Text(" Add a set") }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${d.doneCount} of ${d.allSets().size} sets done", color = Garden.Muted, modifier = Modifier.weight(1f))
            if (cur != null) TextButton(onClick = ::finish, enabled = d.doneCount > 0 || d.quick, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (d.quick) "Save sets" else "Finish early") }
        }
    }
}

@Composable
private fun WarmupView(
    t: Training, d: Draft, now: Long, cancel: () -> Unit, skip: () -> Unit, next: () -> Unit, goto: (Int) -> Unit,
    startTimer: (io.github.idarkdeveloper.mizan.data.Move) -> Unit,
) {
    val w = d.warm!!
    val m = t.moves[w.list[w.i]]!!
    val running = w.end > 0
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = cancel) { Icon(Icons.Outlined.Close, "Cancel workout", tint = Garden.Text) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Warm-up", color = Garden.Text, fontWeight = FontWeight.Bold)
            Text("${w.i + 1} of ${w.list.size} · about ${t.warmupMinutes(w.list)} min", color = Garden.Muted, fontSize = 13.sp)
        }
        TextButton(onClick = skip, modifier = Modifier.heightIn(min = 48.dp)) { Text("Skip") }
    }
    Segments(w.list.indices.map { if (it < w.i) 2 else if (it == w.i) 1 else 0 }, label = "Warm-up move ${w.i + 1} of ${w.list.size}")
    Panel {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("${if (m.seconds != null) "Timed" else "Reps"}${if (m.perSide) " · each side" else ""}", color = Garden.Lilac, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(m.name, style = MaterialTheme.typography.headlineMedium, color = Garden.Text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Text(m.how, color = Garden.Muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            val amount = m.seconds?.let { s -> clockText(if (running) maxOf(0L, (w.end - now + 999) / 1000) else s * (if (m.perSide) 2L else 1L)) } ?: "${m.reps}${if (m.perSide) " each side" else ""}"
            Text(amount, style = MaterialTheme.typography.displayMedium, color = Garden.Apricot, modifier = Modifier.padding(vertical = 10.dp))
            if (m.seconds == null) Text("reps, slow and controlled", color = Garden.Muted, fontSize = 13.sp)
            else if (m.perSide) Text("${m.seconds} s each side", color = Garden.Muted, fontSize = 13.sp)
        }
        Spacer(Modifier.height(10.dp))
        val last = w.i == w.list.size - 1
        if (m.seconds != null && !running && w.i !in w.timed) BigButton(if (m.perSide) "Start ${m.seconds * 2} s timer (switch sides halfway)" else "Start timer") { startTimer(m) }
        else BigButton(if (last) "Start workout" else "Next: ${t.moves[w.list[w.i + 1]]!!.name}", next)
        if (running) Text("Next starts when you tap, or when the timer ends.", color = Garden.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
    }
    RowGroup(w.list.mapIndexed { i, id ->
        {
            val x = t.moves[id]!!
            ListRow(x.name, x.seconds?.let { "${it * (if (x.perSide) 2 else 1)} s" } ?: "${x.reps}${if (x.perSide) "/side" else ""}", { goto(i) }, leading = { Tick(i < w.i) }) {
                if (i == w.i) Text("Now", color = Garden.Apricot, fontWeight = FontWeight.Bold)
            }
        }
    })
    Text("You can turn the warm-up off under Profile → Training.", color = Garden.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun StatBox(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(Garden.Surface2).padding(12.dp).semantics(mergeDescendants = true) { }) {
        Text(label, color = Garden.Muted, fontSize = 13.sp)
        Text(value, color = Garden.Text, style = MaterialTheme.typography.headlineSmall)
    }
}

/** Minus, an editable number, plus. */
@Composable
private fun Stepper(value: Int, by: Int, label: String, less: String, more: String, onChange: (Int) -> Unit) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        OutlinedIconButton(onClick = { onChange(value - by) }, modifier = Modifier.size(56.dp), shape = CircleShape) { Icon(Icons.Outlined.Remove, less, tint = Garden.Text) }
        BasicTextField(
            value = text,
            onValueChange = { s -> val digits = s.filter(Char::isDigit).take(3); if (digits.isEmpty()) text = "" else onChange(digits.toInt()).also { text = digits.toInt().toString() } },
            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), cursorBrush = SolidColor(Garden.Apricot),
            textStyle = MaterialTheme.typography.displaySmall.merge(TextStyle(color = Garden.Text, textAlign = TextAlign.Center)),
            modifier = Modifier.width(132.dp).heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp).semantics { contentDescription = label },
        )
        OutlinedIconButton(onClick = { onChange(value + by) }, modifier = Modifier.size(56.dp), shape = CircleShape) { Icon(Icons.Outlined.Add, more, tint = Garden.Text) }
    }
}

/**
 * The stopwatch for a hold, counting up as in the web app, with the target beside it (a beep and buzz when you reach it).
 * "Stop hold" records the seconds you actually held as this set.
 */
@Composable
private fun HoldTimer(d: Draft, now: Long, target: Int, put: (Draft) -> Unit, record: (Int) -> Unit) {
    if (d.holdStart == 0L && d.holdMillis == 0L) {
        OutlinedButton(onClick = { put(d.copy(holdStart = System.currentTimeMillis(), holdMillis = 0, restEnd = 0)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Icon(Icons.Outlined.PlayArrow, null); Text(" Time this hold")
        }
        return
    }
    val held = holdSeconds(d, now)
    val reached = held >= target
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(clockText(held.toLong()), style = MaterialTheme.typography.displayMedium, color = if (reached) Garden.Leaf else Garden.Apricot)
        Text(if (reached) "✓ Target reached · $target s" else "Target $target s", color = if (reached) Garden.Text else Garden.Muted, fontWeight = if (reached) FontWeight.Bold else FontWeight.Normal)
        Button(onClick = { record(holdSeconds(d, System.currentTimeMillis())) }, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) { Text("Stop hold · $held s") }
    }
}

/** Whole seconds held so far. A hold paused by an earlier version keeps the time it had. */
internal fun holdSeconds(d: Draft, now: Long): Int = ((d.holdMillis + if (d.holdStart > 0) maxOf(0L, now - d.holdStart) else 0L) / 1000).toInt()

@Composable
private fun RestRow(seconds: Int, onChange: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Rest after this set $seconds s", color = Garden.Muted, modifier = Modifier.weight(1f))
        TextButton(onClick = { open = !open }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (open) "Close" else "Change") }
    }
    if (open) RestChips(seconds) { onChange(it); open = false }
}

/** The web app's "Rest timer" choices. */
@Composable
internal fun RestChips(seconds: Int, onPick: (Int) -> Unit) = Chips(REST_OPTIONS.map { it.toString() to restLabel(it) }, seconds.toString()) { onPick(it.toInt()) }

/** A row of choices; the chosen one has a tick as well as the colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(options: List<Pair<String, String>>, chosen: String, onPick: (String) -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) ->
            val on = id == chosen
            Box(
                Modifier.clip(RoundedCornerShape(50)).background(if (on) Garden.Apricot else Garden.Surface2)
                    .clickable(role = Role.RadioButton) { onPick(id) }.semantics { contentDescription = if (on) "$label, chosen" else label }
                    .heightIn(min = 48.dp).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(if (on) "✓ $label" else label, color = if (on) Garden.Ink else Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal) }
        }
    }
}

/* ---------- The summary after saving ---------- */

internal fun summaryJson(s: Summary): String = obj(
    "results" to JSONArray().also { a -> s.results.forEach { r -> a.put(obj("p" to r.progId, "rec" to r.record?.let { JSONArray(listOf(it.first, it.second)) }, "l" to r.outcome.level, "v" to JSONArray(r.outcome.values), "ok" to r.outcome.passed, "up" to r.outcome.leveledUp, "next" to r.unlocked)) } },
    "badges" to JSONArray(s.newBadges.map { it.id }),
).toString()

internal fun summaryFrom(t: Training, text: String): Summary? = runCatching {
    val o = JSONObject(text); val res = o.getJSONArray("results"); val ids = o.getJSONArray("badges").let { a -> (0 until a.length()).map { a.getString(it) } }
    Summary((0 until res.length()).map { i ->
        val r = res.getJSONObject(i); val v = r.getJSONArray("v")
        val next = r.optString("next").takeIf { it.isNotEmpty() }
        Result(r.getString("p"), Outcome(r.getInt("l"), (0 until v.length()).map { v.getInt(it) }, r.getBoolean("ok"), r.getBoolean("up"), next != null), next,
            r.optJSONArray("rec")?.let { it.getInt(0) to it.getInt(1) })
    }, t.badges().filter { it.id in ids })
}.getOrNull()

/** "Workout saved": what you did per exercise, levels passed and new badges. */
@Composable
internal fun SummaryScreen(t: Training, s: Summary, done: () -> Unit) {
    BackHandler(onBack = done)
    val levelled = s.results.any { it.outcome.leveledUp }
    val peak = levelled || s.newBadges.isNotEmpty()
    val burst = remember { Animatable(0f) }
    LaunchedEffect(Unit) { burst.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Workout saved", "")
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                if (peak) {
                    val colors = listOf(Garden.Apricot, Garden.Lilac, Garden.Leaf)
                    Canvas(Modifier.fillMaxSize().clearAndSetSemantics { }) {
                        for (k in 0 until 12) {
                            val a = Math.toRadians(k * 30.0); val dir = Offset(Math.cos(a).toFloat(), Math.sin(a).toFloat())
                            drawLine(colors[k % 3], center + dir * (size.width * (0.24f + 0.14f * burst.value)), center + dir * (size.width * (0.3f + 0.18f * burst.value)), 4.dp.toPx(), StrokeCap.Round)
                        }
                    }
                }
                Text(if (levelled) "🏆" else "💪", fontSize = 52.sp, modifier = Modifier.clearAndSetSemantics { })
            }
            Text(if (levelled) "You levelled up. Great work!" else "Every session counts. See you next time!", color = Garden.Muted, textAlign = TextAlign.Center)
        }
        RowGroup(s.results.map { r ->
            {
                val step = t.find(r.progId)!!.step
                var msg = if (r.outcome.passed) (if (r.outcome.leveledUp) "Level ${r.outcome.level} complete!" else "Target hit") else "Logged, keep at it"
                msg += r.record?.let { " · New record: ${amount(step, it.first)}, was ${it.second}." } ?: if (r.outcome.leveledUp) "" else "."
                r.unlocked?.let { msg += " Unlocked ${t.find(it)!!.step.name}." }
                ListRow(step.name, "${r.outcome.values.joinToString(" · ")} ${if (step.hold) "sec" else "reps"}. $msg", leading = { Tick(r.outcome.passed) })
            }
        })
        if (s.newBadges.isNotEmpty()) {
            Text("New badge${if (s.newBadges.size > 1) "s" else ""}", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) { s.newBadges.forEach { Medal(it) } }
        }
        BigButton("Done", done)
    }
}

/** One badge: its number or a trophy when earned, a lock when not. */
@Composable
internal fun Medal(b: Badge) {
    Column(
        Modifier.width(96.dp).semantics(mergeDescendants = true) { contentDescription = "${if (b.earned) "Earned" else "Locked"} badge: ${b.name}. ${b.hint}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(if (b.earned) Garden.Surface2 else Garden.Surface).border(3.dp, if (b.earned) Garden.Apricot else Garden.Border, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                b.num?.let { Text("$it", color = if (b.earned) Garden.Apricot else Garden.Muted, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                Icon(if (b.earned) Icons.Outlined.EmojiEvents else Icons.Outlined.Lock, null, tint = if (b.earned) Garden.Apricot else Garden.Muted, modifier = Modifier.size(if (b.num != null) 18.dp else 30.dp))
            }
        }
        Text(b.name, color = if (b.earned) Garden.Text else Garden.Muted, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp).clearAndSetSemantics { })
    }
}
