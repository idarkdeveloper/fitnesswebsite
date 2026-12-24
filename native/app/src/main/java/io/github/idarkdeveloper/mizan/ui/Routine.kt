package io.github.idarkdeveloper.mizan.ui

import android.os.Handler
import android.os.Looper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.workedOut
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.TimelineItem
import io.github.idarkdeveloper.mizan.data.subsFor
import io.github.idarkdeveloper.mizan.data.careMask
import io.github.idarkdeveloper.mizan.data.careSet
import io.github.idarkdeveloper.mizan.data.dayTimeline
import io.github.idarkdeveloper.mizan.data.dayTimes
import io.github.idarkdeveloper.mizan.data.hpSet
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.fastTimes
import io.github.idarkdeveloper.mizan.data.nowOnTimeline
import io.github.idarkdeveloper.mizan.data.planLogged
import io.github.idarkdeveloper.mizan.data.prayerCfg
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.timelineShift
import io.github.idarkdeveloper.mizan.data.roomNow
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.weatherNow
import io.github.idarkdeveloper.mizan.data.weatherPlace
import java.time.LocalDate
import java.time.LocalTime

/** One line of the day, for Today's "My day" card. [key] is what it is ticked under; null means information only. */
internal data class RoutineItem(val time: String, val title: String, val sub: String, val key: String?, val min: Double = 0.0)

/** The log key a tick is saved under. Care ticks use "care:<id>" like the web app (so imported ticks show); the rest use "rt:<key>". */
internal fun tickKey(key: String): String = if (key.startsWith("care:")) key else "rt:$key"

/** The day in order: the web app's timeline (see data/Timeline.kt). */
internal fun routine(store: Store, content: Content, day: String): List<RoutineItem> =
    dayTimeline(store, content, day).map { RoutineItem(it.time, it.title, it.sub, it.key.takeIf { _ -> !it.info }, it.min) }

internal fun isDone(store: Store, day: String, key: String) = store.get(day, tickKey(key)) == 1f || (key.startsWith("pray:") && store.get(day, tickKey(key)) == 3f) ||     // 3: made up later
    (key == "workout" && store.workedOut(day)) ||
    (key.startsWith("meal:") && store.planLogged(day, key.removePrefix("meal:")))

/** How much of the day is ticked: (done, total). */
internal fun myDay(store: Store, content: Content, day: String): Pair<Int, Int> =
    routine(store, content, day).filter { it.key != null }.let { list -> list.count { isDone(store, day, it.key!!) } to list.size }

/** What is next in the day: the first thing not done that starts no more than 30 minutes ago. */
internal fun nextItem(store: Store, content: Content, day: String, now: LocalTime = LocalTime.now()): RoutineItem? {
    val at = nowOnTimeline(store, day, now, fajr = store.fastTimes(content, day)?.fajr)
    return routine(store, content, day).firstOrNull { it.key != null && !isDone(store, day, it.key) && it.min + 30 >= at }
}

/**
 * Tick or untick a care routine or one of its steps: the one place the screens do it, so products are used up the same
 * way everywhere (see Store.careSet). Says what the web app says, and after a moment what just ran low.
 */
internal fun tickCare(store: Store, content: Content, day: String, id: String, mask: Int) {
    val care = content.care(store); val r = care.routine(id) ?: return
    val result = store.careSet(day, r, mask)
    if (result.completed) {
        val all = care.forDay(day).all { store.get(day, "care:${it.id}") == 1f }
        Toasts.show(if (all) "All done for today" else "${r.title}: done")
    }
    if (result.low.isNotEmpty()) Handler(Looper.getMainLooper()).postDelayed({ Toasts.show("Running low: ${result.low.joinToString(", ")}") }, 1600)
}

private val PREVIEWS = listOf("" to "This day", "off" to "Off", "morning" to "Early", "evening" to "Late")

/**
 * The Routine tab: one timeline from waking to sleep, for today or an earlier day, or (read-only) for another
 * kind of day. [now] places the "Next" mark.
 */
@Composable
fun RoutineScreen(store: Store, content: Content, onWorkout: (start: Boolean) -> Unit = {}, now: LocalTime = LocalTime.now(),
                  /** Refreshes the forecast; the app passes Store.weatherLoad, tests leave it so nothing goes to the network. */ loadWeather: suspend () -> Unit = {}) {
    val today = todayKey()
    var picked by rememberSaveable { mutableStateOf<String?>(null) }     // an earlier day on screen, null = today
    var preview by rememberSaveable { mutableStateOf("") }               // "" = the real day, or "off" | "morning" | "evening"
    var inner by rememberSaveable { mutableStateOf<String?>(null) }      // null, "prayer", "shift", "care|<routine>" or "recipe|<dish>|<portions>"
    var open by rememberSaveable { mutableStateOf("") }                  // the keys of the unfolded rows, "|" between them
    var editTimes by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()          // kept here, so coming back from an inner screen lands where you were
    val day = picked?.takeIf { it < today } ?: today
    LaunchedEffect(store.weatherPlace()) { loadWeather() }

    inner?.let { v ->
        BackHandler { inner = null }
        MealPage {
            when {
                v == "prayer" -> PrayerView(store, content) { inner = null }
                v == "shift" -> ShiftView(store, content, mondayOfDay(day)) { inner = null }
                v.startsWith("care|") -> content.care(store).routine(v.removePrefix("care|"))?.let { CareRoutineView(store, content, it, day) { inner = null } } ?: run { inner = null }
                else -> {
                    val (_, id, n) = v.split('|')
                    content.dishes[id]?.let { RecipeView(content, it, n.toDouble(), content.subsFor(store, mondayOfDay(day))) { inner = null } } ?: run { inner = null }
                }
            }
        }
        return
    }

    if (editTimes) {
        val (wake, sleep) = store.dayTimes(day, "off")
        FormSheet("Wake & sleep", listOf(Field("wake", "Wake up", Kind.TIME, wake), Field("sleep", "Sleep", Kind.TIME, sleep)), "Save", { editTimes = false }) { v ->
            store.hpSet("wake" to v.getValue("wake"), "sleepAt" to v.getValue("sleep"))
            editTimes = false
            Toasts.show("Wake ${v["wake"]}, sleep ${v["sleep"]}")
        }
    }

    val kind = preview.ifEmpty { null }
    val items = dayTimeline(store, content, day, kind)
    val (wake, sleep) = store.dayTimes(day, kind)
    val shift = content.shifts[store.timelineShift(day, kind)]
    fun done(it: TimelineItem) = kind == null && !it.info && isDone(store, day, it.key)
    val at = nowOnTimeline(store, day, now, kind, store.fastTimes(content, day)?.fajr)
    val next = if (day == today) items.indexOfFirst { !done(it) && it.min + 30 >= at } else -1
    val opened = open.split('|').filter { it.isNotEmpty() }
    fun fold(key: String) { open = (if (key in opened) opened - key else opened + key).joinToString("|") }

    MealPage(scroll) {
        ScreenHeader("Routine", "${shift?.name ?: "Day off"}: wake $wake, sleep $sleep" +
            if (kind != null) " · preview" else " · ${items.count { done(it) }} of ${items.count { !it.info }} done" +
            ((io.github.idarkdeveloper.mizan.data.outNow().takeIf { it.isNotEmpty() } ?: store.weatherNow()).takeIf { day == today && it.isNotEmpty() }?.let { " · outside $it" } ?: "") +
            (store.roomNow().takeIf { day == today && it.isNotEmpty() }?.let { " · room $it" } ?: ""))
        SlidingSegmented(PREVIEWS.map { it.second }, PREVIEWS.indexOfFirst { it.first == preview }, Role.RadioButton) { preview = PREVIEWS[it].first }
        if (kind != null) Column {
            Text("How ${if (kind == "off") "a day off" else "an ${if (kind == "morning") "early" else "late"}-shift day"} goes. Tap \"This day\" to tick things off.", color = Garden.Muted, fontSize = 14.sp)
            TextButton(onClick = { inner = "shift" }) { Text("Set my shifts") }
        }
        DayPicker(day, today) { picked = it.takeIf { d -> d < today } }
        if (store.prayerCfg() == null) RowGroup(listOf({ ListRow("Add prayer times to your day", onClick = { inner = "prayer" }) { Chevron() } }))

        RowGroup(items.mapIndexed { i, item ->
            {
                val ok = done(item)
                val care = item.care?.let { content.care(store).routine(it) }
                val mask = care?.let { store.careMask(day, it.id, it.steps.size) } ?: 0
                val count = if (care != null && kind == null) "${Integer.bitCount(mask)}/${care.steps.size}" else null
                val toggle = {
                    val was = isDone(store, day, item.key)
                    store.set(day, "rt:${item.key}", if (was) null else 1f)
                    if (!was) Toasts.show("Done")
                }
                val log = { toggleMeal(store, content, day, item.meal!!) }
                // What a tap on the row does, as on the web: routines unfold, meals are logged once, the rest tick.
                val tap: (() -> Unit)? = when {
                    care != null -> ({ fold(item.key) })
                    item.info || kind != null || item.workout || (item.meal != null && ok) -> null
                    item.meal != null -> log
                    else -> toggle
                }
                val unfolded = item.key in opened
                Column {
                    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).background(if (i == next) Garden.Surface2 else Garden.Surface).padding(start = 6.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        when {
                            item.info || kind != null -> Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { Box(Modifier.size(8.dp).clip(CircleShape).background(Garden.Muted)) }
                            item.meal != null -> TickButton(ok, if (ok) "${item.title}: logged" else "Log ${item.title.lowercase()}", if (ok) null else log)
                            item.workout -> TickButton(ok, if (ok) "Workout done" else "Go to today's workout", if (ok) null else ({ onWorkout(day == today) }))
                            care != null -> TickButton(ok, "${item.title}: ${if (ok) "done, tap to undo" else "mark done"}") { tickCare(store, content, day, care.id, if (ok) 0 else (1 shl care.steps.size) - 1) }
                            else -> TickButton(ok, "${item.title}: ${if (ok) "done, tap to undo" else "mark done"}", toggle)
                        }
                        Row(
                            Modifier.weight(1f).then(if (tap != null) Modifier.clickable(role = Role.Button, onClick = tap) else Modifier)
                                .semantics(mergeDescendants = true) { if (care != null) stateDescription = if (unfolded) "Steps shown" else "Steps hidden" }
                                .heightIn(min = 56.dp).padding(start = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(item.time, color = Garden.Lilac, fontFamily = Garden.Display, fontSize = 16.sp, modifier = Modifier.width(46.dp))
                            Column(Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(item.title, color = if (ok) Garden.Muted else Garden.Text, fontSize = 17.sp, textDecoration = if (ok) TextDecoration.LineThrough else null, modifier = Modifier.weight(1f, fill = false))
                                    if (count != null) Text(count, color = Garden.Muted, fontSize = 13.sp)
                                    if (i == next) Text("Next", color = Garden.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(Garden.Apricot).padding(horizontal = 6.dp, vertical = 2.dp))
                                }
                                Text(item.sub, color = Garden.Muted, fontSize = 14.sp)
                            }
                            if (care != null) Icon(if (unfolded) Icons.Outlined.KeyboardArrowUp else Icons.Outlined.KeyboardArrowDown, contentDescription = null, tint = Garden.Muted)
                        }
                    }
                    if (care != null && unfolded) Column(Modifier.padding(start = 54.dp, end = 12.dp, bottom = 8.dp)) {
                        care.steps.forEachIndexed { s, (name, how) ->
                            val on = kind == null && mask and (1 shl s) != 0
                            Row(
                                Modifier.fillMaxWidth().then(if (kind == null) Modifier.clickable(role = Role.Checkbox) { tickCare(store, content, day, care.id, mask xor (1 shl s)) } else Modifier)
                                    .semantics(mergeDescendants = true) { if (kind == null) stateDescription = if (on) "done" else "not done" }.heightIn(min = 48.dp).padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                if (kind == null) Tick(on)
                                Column {
                                    Text(name, color = Garden.Text, fontWeight = FontWeight.Bold)
                                    if (how.isNotEmpty()) Text(how, color = Garden.Muted, fontSize = 14.sp)
                                }
                            }
                        }
                        TextButton(onClick = { inner = "care|${care.id}" }) { Text("Notes & details") }
                    }
                    // A cooking step also unfolds the recipe's method, so you can cook from here.
                    val slot = if (item.key.startsWith("cookm:")) item.key.removePrefix("cookm:") else if (item.key == "cook") "Lunch" else null
                    val dishes = slot?.let { s -> content.meals(day, store).firstOrNull { it.slot == s }?.dishes }?.filter { it.first.steps.isNotEmpty() }.orEmpty()
                    if (dishes.isNotEmpty()) Column(Modifier.padding(start = 54.dp, end = 12.dp, bottom = 4.dp)) {
                        TextButton(onClick = { fold(item.key) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (unfolded) "Hide recipe steps" else "Recipe steps") }
                        if (unfolded) dishes.forEach { (dish, n) ->
                            Text(dish.name, color = Garden.Text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                            dish.steps.forEachIndexed { s, text -> Text("${s + 1}. ${content.step(text)}", color = Garden.Text, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp)) }
                            TextButton(onClick = { inner = "recipe|${dish.id}|$n" }, modifier = Modifier.semantics { contentDescription = "Full recipe for ${dish.name}" }) { Text("Full recipe and ingredients") }
                        }
                    }
                }
            }
        })

        OutlinedButton(onClick = { editTimes = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Wake & sleep time on days off") }
        val prayer = store.prayerCfg()
        OutlinedButton(onClick = { inner = "prayer" }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Prayer times" + if (prayer?.optBoolean("on") == true) " · ${prayer.str("place").ifEmpty { "on" }}" else "")
        }
        Text("Shift days use the shift's own times. 7–9 hours of sleep is the target: it is also when your body repairs muscle and controls appetite.", color = Garden.Muted, fontSize = 14.sp)
    }
}

/** The round tick of a row, in a 48 dp target; with no [onClick] it only shows the state. */
@Composable
private fun TickButton(on: Boolean, label: String, onClick: (() -> Unit)?) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) { Tick(on) }
}

/** "‹ Today ›": the day on screen. Like the web app it goes back as far as you like, and no further than today. */
@Composable
private fun DayPicker(day: String, today: String, onDay: (String) -> Unit) {
    Surface(shape = RoundedCornerShape(22.dp), color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onDay(LocalDate.parse(day).minusDays(1).toString()) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous day", tint = Garden.Text) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (day == today) "Today" else shortDate(day), color = Garden.Text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                if (day == today) Text(shortDate(day), color = Garden.Muted, fontSize = 14.sp)
                else TextButton(onClick = { onDay(today) }) { Text("Back to today") }
            }
            IconButton(onClick = { onDay(LocalDate.parse(day).plusDays(1).toString()) }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next day", tint = Garden.Text) }
        }
    }
}
