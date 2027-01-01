package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.runtime.produceState
import androidx.compose.ui.semantics.heading
import androidx.compose.material.icons.outlined.Person
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.idarkdeveloper.mizan.data.DayWidget
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.widgetData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.isFast
import io.github.idarkdeveloper.mizan.data.prayerCount
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.newId
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.objects
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.with
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val TONES = listOf(Color(0xFFF5B88A), Color(0xFFC8A8F4), Color(0xFF8FCF9C), Color(0xFF9EC5F5), Color(0xFFF29BB4), Color(0xFFF2D98A))
private val AREAS = listOf("Health & body", "Mind", "Work & study", "Money", "Home", "People")
private fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

@Composable
private fun Page(scroll: ScrollState = rememberScrollState(), content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll).pagePadding(), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

/**
 * The More tab and everything behind it. [route] is "more" or one of the inner screens;
 * [go] opens a screen on top of this one and [back] returns to the one before.
 */
@Composable
fun MoreSection(store: Store, content: Content, route: String, go: (String) -> Unit, back: () -> Unit, train: (Boolean) -> Unit = {}, openExercise: (String) -> Unit = {}) {
    when (route) {
        "report" -> WeekReportScreen(store, content, back)
        "records" -> content.training(store).let { t -> RecordsScreen(t, { id -> t.find(id)?.let { openExercise("step:${it.ladder.id}:${it.index}:records") } }, train, back) }
        "photos" -> PhotosScreen(store, back)
        "journal" -> JournalScreen(store, back)
        "calendar" -> CalendarScreen(store, back)
        "habits" -> HabitsScreen(store, back)
        "goals" -> GoalsScreen(store, back)
        "library" -> LibraryScreen(store, back)
        "money" -> MoneyScreen(store, back)
        "vision" -> VisionScreen(store, back)
        "notes" -> NotesScreen(store, back)
        "reset" -> ResetScreen(store, back)
        "areas" -> AreasScreen(store, back) { go("goals") }
        "breathe" -> BreatheScreen(back)
        "fasting" -> Page { FastingScreen(store, content, back) }
        "prayers" -> Page { PrayersScreen(store, content, back) }
        "widget" -> WidgetScreen(store, content, back)
        "profile" -> ProfileScreen(store, content, back) { go("account") }
        "account" -> AccountScreen(store, remember(content) { Cloud(content.syncUrl, content.syncKey) }, back)
        else -> MoreMenu(store, go)
    }
}

@Composable
private fun MoreMenu(store: Store, go: (String) -> Unit) {
    val context = LocalContext.current
    val today = todayKey()
    val mood = store.life("j:$today")?.takeIf { it.has("mood") && !it.isNull("mood") }?.optInt("mood")
    val coming = store.lifeList("ev:").count { it.second.str("day") >= today }
    val habits = store.lifeList("hab:").size
    var exact by remember { mutableStateOf(Reminders.exactAllowed(context)) }
    LifecycleResumeEffect(Unit) { exact = Reminders.exactAllowed(context); onPauseOrDispose { } }     // back from Android's settings
    val reminding = store.reminders.let { it.daily.enabled || it.plan.enabled || it.water.enabled } || store.prayerAlerts
    Page {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { ScreenHeader("More", "Journal, goals, books, money, notes and settings") }
            IconButton(onClick = { go("profile") }, modifier = Modifier.size(48.dp)) { IconBadge(Sym.User, "Profile and settings") }
        }
        GroupLabel("Your day")
        RowGroup(listOf(
            { ListRow("Journal", mood?.let { "Today: ${MOODS[it]}" } ?: "How are you, really?", { go("journal") }, leading = { IconBadge(Sym.Edit) }) { Chevron() } },
            { ListRow("Calendar", if (coming > 0) "$coming coming up" else "Appointments and plans, shown in your Routine", { go("calendar") }, leading = { IconBadge(Sym.Calendar) }) { Chevron() } },
            { ListRow("Ramadan and fasting", if (store.isFast(today)) "Fasting today" else "Suhoor, iftar and days to make up", { go("fasting") }, leading = { IconBadge(Sym.Moon) }) { Chevron() } },
            { ListRow("Daily prayers", "${store.prayerCount(today)} of 5 today", { go("prayers") }, leading = { IconBadge(Sym.Prayer) }) { Chevron() } },
            { ListRow("My habits", if (habits > 0) "$habits of your own in My day" else "Add your own, like reading or calling family", { go("habits") }, leading = { IconBadge(Sym.Check) }) { Chevron() } },
        ))
        GroupLabel("Your progress")
        RowGroup(listOf(
            { ListRow("Weekly report", "Your week against the one before", { go("report") }, leading = { IconBadge(Sym.Chart) }) { Chevron() } },
            { ListRow("Strength records", "Best sets and weight moved", { go("records") }, leading = { IconBadge(Sym.Award) }) { Chevron() } },
            { ListRow("Progress photos", "Before and after, only on this device", { go("photos") }, leading = { IconBadge(Sym.Camera) }) { Chevron() } },
        ))
        GroupLabel("Plan and reflect")
        RowGroup(listOf(
            { ListRow("Goals", "What you are working towards", { go("goals") }, leading = { IconBadge(Sym.Trophy) }) { Chevron() } },
            { ListRow("Library", "Books you are reading, want to read and finished", { go("library") }, leading = { IconBadge(Sym.Sprout) }) { Chevron() } },
            { ListRow("Money", "Spending against your budget", { go("money") }, leading = { IconBadge(Sym.Wallet) }) { Chevron() } },
            { ListRow("Vision board", "The life you are building", { go("vision") }, leading = { IconBadge(Sym.Star) }) { Chevron() } },
            { ListRow("Notes", "Quick notes and lists", { go("notes") }, leading = { IconBadge(Sym.Note) }) { Chevron() } },
            { ListRow("Sunday reset", "A short weekly check-in", { go("reset") }, leading = { IconBadge(Sym.Refresh) }) { Chevron() } },
            { ListRow("Life areas", "How balanced your life feels", { go("areas") }, leading = { IconBadge(Sym.Heart) }) { Chevron() } },
            { ListRow("Breathe", "In for 4, out for 6", { go("breathe") }, leading = { IconBadge(Sym.Cloud) }) { Chevron() } },
        ))
        GroupLabel("You")
        RowGroup(listOfNotNull<@Composable () -> Unit>(
            { ListRow("Profile & settings", store.name.ifEmpty { "Training, targets, appearance, data" }, { go("profile") }, leading = { IconBadge(Sym.User) }) { Chevron() } },
            { ListRow("Home screen widget", "Your streak and today's session", { go("widget") }, leading = { IconBadge(Icons.Outlined.Widgets) }) { Chevron() } },
            if (reminding && !exact) ({
                ListRow("Deliver reminders on time", "Android may deliver them a few minutes late. Opens Android's \"Alarms and reminders\" switch for Mizan.",
                    { Reminders.askExact(context) }, leading = { IconBadge(Sym.Timer) }) { Chevron() }
            }) else null,
        ))
    }
}

/* ---------- Home-screen widget ---------- */

@Composable
private fun WidgetScreen(store: Store, content: Content, back: () -> Unit) {
    val context = LocalContext.current
    val w = remember { widgetData(store, content) }
    val manager = remember { AppWidgetManager.getInstance(context) }
    val provider = remember { ComponentName(context, DayWidget::class.java) }
    val count = remember { runCatching { manager.getAppWidgetIds(provider).size }.getOrDefault(0) }
    val canPin = remember { Build.VERSION.SDK_INT >= 26 && runCatching { manager.isRequestPinAppWidgetSupported }.getOrDefault(false) }
    Page {
        ScreenHeader("Home screen widget", "Your streak and today's session on your home screen, so you never miss a day. Tap it to open Mizan.", back, "Widget")
        Panel {
            Column(Modifier.semantics(mergeDescendants = true) { contentDescription = "Preview: ${w.said}" }) {
                Text("Day streak", color = Garden.Muted, fontSize = TextSize.Small)
                Text("${w.streak}", style = MaterialTheme.typography.displayMedium, color = Garden.Apricot)
                Text(w.status, color = Garden.Text, fontWeight = FontWeight.Bold)
                if (w.detail.isNotEmpty()) Text(w.detail, color = Garden.Muted, fontSize = TextSize.Label)
            }
        }
        if (canPin) BigButton("+ Add widget") {
            val asked = runCatching { manager.requestPinAppWidget(provider, null, null) }.getOrDefault(false)
            Toasts.show(if (asked) "Confirm on the next screen to place the widget" else "Touch and hold your home screen → Widgets → Mizan")
        }
        if (count > 0) Text(if (count == 1) "One Mizan widget is on your home screen." else "$count Mizan widgets are on your home screen.", color = Garden.Muted, fontSize = TextSize.Label)
        Text("Or: touch and hold an empty spot on your home screen → Widgets → Mizan.", color = Garden.Muted, fontSize = TextSize.Label)
    }
}

/* ---------- Journal ---------- */

private fun JSONObject.moodOrNull(): Int? = if (has("mood") && !isNull("mood")) optInt("mood").coerceIn(0, 4) else null
private fun JSONObject.goodList(): List<String> = (0..2).map { i -> optJSONArray("good")?.takeIf { !it.isNull(i) }?.optString(i, "") ?: "" }

/** The web app's jHas(): a day counts as written with a mood, some text or a good thing. */
internal fun journalHas(j: JSONObject): Boolean = j.moodOrNull() != null || j.str("text").isNotEmpty() || j.goodList().any { it.isNotEmpty() }

/** Change one day's journal; like the web app, an entry with nothing left in it is removed. */
internal fun journalSet(store: Store, day: String, vararg patch: Pair<String, Any?>) {
    val j = (store.life("j:$day") ?: JSONObject()).with(*patch)
    val keep = journalHas(j) || (j.has("energy") && !j.isNull("energy"))
    store.lifePut("j:$day", if (keep) j else null)
}

@Composable
private fun JournalScreen(store: Store, back: () -> Unit) {
    val today = todayKey()
    var day by rememberSaveable { mutableStateOf(today) }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val j = store.life("j:$day") ?: JSONObject()
    val mood = j.moodOrNull()
    val good = j.goodList()
    val entries = store.lifeList("j:").filter { journalHas(it.second) }.reversed()
    fun jump(d: String) { day = d; scope.launch { scroll.animateScrollTo(0) } }
    Page(scroll) {
        ScreenHeader("How are you, really?", "${if (entries.isNotEmpty()) plural(entries.size, "entry", "entries") + " so far. " else ""}Two minutes a day is plenty.", back, "Journal")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (day == today) "Today" else "Earlier", color = Garden.Muted, fontSize = TextSize.Small)
                    Text(longDate(day), style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
                }
                IconButton(onClick = { day = LocalDate.parse(day).minusDays(1).toString() }) { Icon(Sym.Back, "Previous day", tint = Garden.Text) }
                IconButton(onClick = { day = LocalDate.parse(day).plusDays(1).toString() }, enabled = day < today) { Icon(Sym.Next, "Next day", tint = if (day < today) Garden.Text else Garden.Border) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MOODS.forEachIndexed { i, label ->
                    val on = mood == i
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Garden.Surface2 else Color.Transparent)
                            .clickable(role = Role.RadioButton) {
                                journalSet(store, day, "mood" to if (on) null else i)
                                if (!on) Toasts.show("Feeling ${label.lowercase()}: noted")
                            }.semantics { selected = on }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(Modifier.size(34.dp)) { face(i) }
                        Text(label, color = if (on) Garden.Text else Garden.Muted, fontSize = TextSize.Small, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
            val energy = if (j.isNull("energy")) null else j.optInt("energy")
            Text("Energy: ${energy?.let { "$it of 10" } ?: "not set"}", color = Garden.Text, modifier = Modifier.padding(top = 12.dp))
            RatingSlider(energy, "Energy", "Not set") { journalSet(store, day, "energy" to it) }
            Text("Three good things", color = Garden.Text)
            listOf("Something small that made you smile", "Someone you appreciate", "Something you did well").forEachIndexed { i, hint ->
                OutlinedTextField(
                    value = good[i], onValueChange = { v -> journalSet(store, day, "good" to JSONArray(good.toMutableList().also { g -> g[i] = v.take(140) })) },
                    placeholder = { Text(hint) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = "Good thing ${i + 1}" },
                )
            }
            OutlinedTextField(
                value = j.str("text"), onValueChange = { journalSet(store, day, "text" to it) }, label = { Text("On your mind") }, placeholder = { Text("Write freely.") },
                minLines = 4, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Text("Saved as you type.", color = Garden.Muted, fontSize = TextSize.Small, modifier = Modifier.padding(top = 6.dp))
        }
        MoodMonth(store, day, today, ::jump)
        if (entries.isNotEmpty()) {
            GroupLabel("Recent entries")
            RowGroup(entries.take(7).map { (d, e) ->
                {
                    val m = e.moodOrNull()
                    val line = e.str("text").ifEmpty { e.goodList().firstOrNull { it.isNotEmpty() } ?: m?.let { MOODS[it] }.orEmpty() }.replace('\n', ' ').take(60)
                    ListRow(shortDate(d), line, { jump(d) }, leading = { if (m != null) Canvas(Modifier.size(30.dp)) { face(m) } else Box(Modifier.size(30.dp)) })
                }
            })
        }
    }
}

/** The month of the chosen day, each day coloured by its mood; tap one to go there. */
@Composable
private fun MoodMonth(store: Store, chosen: String, today: String, pick: (String) -> Unit) {
    val month = YearMonth.from(LocalDate.parse(chosen))
    val lead = month.atDay(1).dayOfWeek.value - 1
    Panel {
        Text(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)), style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).clearAndSetSemantics { }) {
            listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, color = Garden.Muted, fontSize = TextSize.Small, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) }
        }
        (List<Int?>(lead) { null } + (1..month.lengthOfMonth())).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                for (c in 0..6) {
                    val n = week.getOrNull(c)
                    if (n == null) { Box(Modifier.weight(1f)); continue }
                    val key = month.atDay(n).toString()
                    val m = store.life("j:$key")?.moodOrNull()
                    val future = key > today; val sel = key == chosen
                    Box(
                        Modifier.weight(1f).heightIn(min = 48.dp).padding(2.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (m != null) Garden.Moods[m] else Color.Transparent)
                            .border(if (sel) 2.dp else 0.dp, if (sel) Garden.Text else Color.Transparent, RoundedCornerShape(12.dp))
                            .clickable(enabled = !future, role = Role.Button) { pick(key) }
                            .clearAndSetSemantics {
                                contentDescription = "${shortDate(key)}${m?.let { ", ${MOODS[it]}" } ?: ""}"; selected = sel
                                if (future) disabled() else onClick { pick(key); true }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("$n", color = if (m != null) Color(0xFF2A1F37) else if (future) Garden.Border else Garden.Text, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.padding(vertical = 12.dp)) }
                }
            }
        }
    }
}

/* ---------- Calendar ---------- */

/** What is wrong with an event, or null; the web app's three messages. */
internal fun eventProblem(title: String, day: String, start: String, end: String): String? = when {
    title.isBlank() -> "Give the event a name."
    day.isBlank() || start.isBlank() || end.isBlank() -> "Pick a day, a start and an end time."
    end <= start -> "The end time is before the start. Pick a later end time."
    else -> null
}

@Composable
private fun CalendarScreen(store: Store, back: () -> Unit) {
    val today = todayKey()
    var editing by remember { mutableStateOf<String?>(null) }   // "" = new, otherwise the id
    val all = store.lifeList("ev:").sortedWith(compareBy({ it.second.str("day") }, { it.second.str("start") }))
    val coming = all.filter { it.second.str("day") >= today }
    val past = all.filter { it.second.str("day") < today }.reversed().take(5)
    @Composable
    fun row(id: String, e: JSONObject, sub: String) = Box(Modifier.semantics { contentDescription = "${e.str("title")}, ${e.str("start")} to ${e.str("end")}. Edit" }) {
        ListRow(e.str("title"), sub, { editing = id }, leading = { Text(e.str("start"), color = Garden.Lilac, fontWeight = FontWeight.Bold) }) { Chevron() }
    }
    Page {
        ScreenHeader("What is coming up", "${if (coming.isNotEmpty()) plural(coming.size, "event") + " coming up" else "Appointments and plans"}. They show in your Routine at their time.", back, "Calendar")
        BigButton("+ Add event") { editing = "" }
        if (coming.isEmpty()) EmptyNote("Nothing planned. Add a dentist visit, a lesson or dinner with a friend.")
        coming.groupBy { it.second.str("day") }.forEach { (d, list) ->
            GroupLabel(when (d) { today -> "Today"; LocalDate.parse(today).plusDays(1).toString() -> "Tomorrow"; else -> longDate(d) })
            RowGroup(list.map { (id, e) -> { row(id, e, "until ${e.str("end")}") } })
        }
        if (past.isNotEmpty()) {
            GroupLabel("Earlier")
            RowGroup(past.map { (id, e) -> { row(id, e, shortDate(e.str("day"))) } })
        }
    }
    editing?.let { id ->
        val e = store.life("ev:$id") ?: obj("title" to "", "day" to today, "start" to "09:00", "end" to "10:00")
        FormSheet(
            if (id.isEmpty()) "Add event" else "Edit event",
            listOf(Field("title", "What, e.g. Dentist", initial = e.str("title"), max = 60), Field("day", "Day", Kind.DATE, e.str("day")), Field("start", "From", Kind.TIME, e.str("start")), Field("end", "To", Kind.TIME, e.str("end"))),
            if (id.isEmpty()) "Add event" else "Save event", { editing = null },
            validate = { v -> eventProblem(v["title"].orEmpty(), v["day"].orEmpty(), v["start"].orEmpty(), v["end"].orEmpty()) },
            onDelete = if (id.isEmpty()) null else ({ drop(store, "ev:$id", "Event deleted"); editing = null }),
        ) { v ->
            store.lifePut("ev:${id.ifEmpty { newId() }}", obj("title" to v["title"]!!.trim(), "day" to v["day"], "start" to v["start"], "end" to v["end"]))
            editing = null; Toasts.show(if (id.isEmpty()) "Event added" else "Event saved")
        }
    }
}

/** Delete one planner entry at once, with Undo. It keeps its id, so a habit gets its done days back too. */
internal fun drop(store: Store, key: String, message: String, restored: () -> Unit = {}) {
    val was = store.life(key) ?: return
    store.lifePut(key, null)
    Toasts.show(message) { store.lifePut(key, was); restored() }
}

/* ---------- My habits ---------- */

@Composable
private fun HabitsScreen(store: Store, back: () -> Unit) {
    val today = todayKey()
    var adding by remember { mutableStateOf(false) }
    var note by rememberSaveable { mutableStateOf("") }
    val habits = store.lifeList("hab:")
    Page {
        ScreenHeader("My habits", "Workout, food, water, steps, sleep and care are already tracked. Add anything else you want to do every day.", back, "My habits")
        if (note.isNotEmpty()) Text(note, color = Garden.Text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        if (habits.isNotEmpty()) RowGroup(habits.map { (id, h) ->
            val done = store.get(today, "rt:hab:$id") == 1f;
            { ListRow(h.str("name"), h.str("at").let { if (it.isEmpty()) "any time" else "at $it" }, { if (!done) Feel.done(); store.set(today, "rt:hab:$id", if (done) null else 1f) }, done = done, leading = { Tick(done) }) {
                IconButton(onClick = { note = ""; drop(store, "hab:$id", "Habit removed") }) { Icon(Sym.Trash, "Remove ${h.str("name")}", tint = Garden.Muted) }
            } }
        })
        BigButton("+ Add habit") { adding = true }
    }
    if (adding) FormSheet("Add habit", listOf(Field("name", "New habit, e.g. Read 20 pages", max = 28), Field("at", "Time (optional)", Kind.TIME)), "Add habit", { adding = false },
        validate = { if (it["name"].isNullOrBlank()) "Give the habit a name first." else null },
    ) { v ->
        val name = v["name"]!!.trim()
        store.lifePut("hab:${newId()}", obj("name" to name, "at" to v["at"]?.ifEmpty { null })); adding = false
        note = "$name added. It is in My day from today."
    }
}

/* ---------- Goals ---------- */

/** A number as the web app writes it: 3, not 3.0. */
internal fun plainNumber(v: Double): String = if (v == Math.rint(v)) v.toLong().toString() else v.toString()
private fun jsonValue(v: Double): Any = if (v == Math.rint(v)) v.toLong() else v

internal fun goalPct(g: JSONObject): Float = g.optJSONArray("steps")?.objects()?.let { s -> if (s.isEmpty()) 0f else s.count { it.optBoolean("done") } / s.size.toFloat() }
    ?: (g.optDouble("value", 0.0) / g.optDouble("target", 1.0)).toFloat().let { if (it.isNaN()) 0f else it.coerceIn(0f, 1f) }

/** One more or one less on a counted goal, between 0 and ten times the target. */
internal fun goalCount(g: JSONObject, by: Int): JSONObject =
    g.with("value" to jsonValue((g.optDouble("value", 0.0) + by).coerceIn(0.0, maxOf(0.0, g.optDouble("target", 1.0) * 10))))

private fun dueText(day: String): String = runCatching { LocalDate.parse(day).format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)) }.getOrDefault(day)

@Composable
private fun GoalsScreen(store: Store, back: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val goals = store.lifeList("g:").sortedBy { it.second.optLong("at") }
    val reached = goals.count { goalPct(it.second) >= 1f }
    Page {
        ScreenHeader("Where you're headed", if (goals.isEmpty()) "A goal with a number or a few steps is easier to keep." else "${goals.size - reached} active, $reached reached", back, "Goals")
        BigButton("+ Add a goal") { adding = true }
        if (goals.isEmpty()) EmptyNote("Nothing here yet. Start with one thing you would be glad to have done by spring.")
        goals.forEachIndexed { i, (id, g) ->
            val tone = TONES[g.optInt("tone", i).mod(TONES.size)]
            val p = goalPct(g)
            val steps = g.optJSONArray("steps")?.objects()
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.str("title"), style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() }.weight(1f))
                    Text("${Math.round(p * 100)}%", style = MaterialTheme.typography.headlineSmall, color = tone)
                }
                if (g.str("why").isNotEmpty()) Text(g.str("why"), color = Garden.Muted, fontSize = TextSize.Label)
                listOfNotNull(g.str("due").takeIf { it.isNotEmpty() }?.let { "By ${dueText(it)}" }, g.str("area").takeIf { it.isNotEmpty() }).joinToString(" · ").let { if (it.isNotEmpty()) Text(it, color = Garden.Muted, fontSize = TextSize.Label) }
                Box(Modifier.padding(vertical = 10.dp)) { Bar(p, tone) }
                if (steps != null) steps.forEachIndexed { k, s ->
                    ListRow(s.str("t"), onClick = {
                        store.lifePut("g:$id", g.with("steps" to JSONArray(steps.mapIndexed { n, x -> if (n == k) x.with("done" to !x.optBoolean("done")) else x })))
                    }, done = s.optBoolean("done"), leading = { Tick(s.optBoolean("done")) })
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    val value = g.optDouble("value", 0.0)
                    Text("${plainNumber(value)} of ${plainNumber(g.optDouble("target", 1.0))} ${g.str("unit")}".trim(), color = Garden.Text, modifier = Modifier.weight(1f))
                    IconButton(onClick = { store.lifePut("g:$id", goalCount(g, -1)) }, enabled = value > 0) { Icon(Sym.Minus, "One less", tint = Garden.Text) }
                    IconButton(onClick = { store.lifePut("g:$id", goalCount(g, 1)) }) { Icon(Sym.Plus, "One more", tint = Garden.Text) }
                }
                TextButton(onClick = { drop(store, "g:$id", "Goal removed") }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Remove goal", color = Garden.Muted) }
            }
        }
    }
    if (adding) FormSheet(
        "Add a goal",
        listOf(Field("title", "Goal, e.g. Read 24 books", max = 70), Field("why", "Why it matters (optional)", max = 90), Field("n", "Target number", Kind.DECIMAL, max = 6), Field("unit", "Counted in, e.g. books", max = 16),
            Field("steps", "Or list the steps, one per line", Kind.LONG, max = 600), Field("due", "Finish by (optional)", Kind.DATE), Field("area", "Life area (optional)", Kind.CHOICE, options = listOf("" to "None") + AREAS.map { it to it })),
        "Add goal", { adding = false },
        validate = { v -> when { v["title"].isNullOrBlank() -> "Give the goal a name."; v["steps"].isNullOrBlank() && (number(v["n"]) ?: 0.0) <= 0 -> "Give the goal a target number, or list its steps."; else -> null } },
    ) { v ->
        val steps = v["steps"].orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        val base = obj("title" to v["title"]!!.trim(), "why" to v["why"].orEmpty().trim(), "due" to v["due"].orEmpty(), "area" to v["area"].orEmpty(), "tone" to goals.size % TONES.size, "at" to System.currentTimeMillis())
        store.lifePut("g:${newId()}", if (steps.isNotEmpty()) base.with("steps" to JSONArray(steps.map { obj("t" to it, "done" to false) })) else base.with("target" to jsonValue(number(v["n"])!!), "value" to 0, "unit" to v["unit"].orEmpty().trim()))
        adding = false; Toasts.show("Goal added")
    }
}

private fun number(text: String?): Double? = text?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it.isFinite() }

/* ---------- Library ---------- */

@Composable
private fun LibraryScreen(store: Store, back: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val books = store.lifeList("b:").sortedBy { it.second.optLong("at") }
    val year = LocalDate.now().year.toString()
    val finishedThisYear = books.count { it.second.str("status") == "done" && it.second.str("done").startsWith(year) }
    Page {
        ScreenHeader("Your shelf", "${plural(finishedThisYear, "book")} finished in $year.", back, "Library")
        BigButton("+ Add a book") { adding = true }
        listOf(Triple("reading", "Reading now", "Nothing on the go."), Triple("want", "Want to read", "Add the next one you have in mind."), Triple("done", "Finished", "No finished books yet.")).forEach { (status, title, empty) ->
            GroupLabel(title)
            val items = books.filter { it.second.str("status") == status }
            if (items.isEmpty()) EmptyNote(empty) else RowGroup(items.map { (id, b) ->
                { ListRow(b.str("title"), b.str("author")) {
                    when (status) {
                        "want" -> TextButton(onClick = { store.lifePut("b:$id", b.with("status" to "reading")); Toasts.show("Started") }) { Text("Start") }
                        "reading" -> TextButton(onClick = { store.lifePut("b:$id", b.with("status" to "done", "done" to todayKey())); Toasts.show("Finished. Well done.") }) { Text("Finished") }
                    }
                    IconButton(onClick = { drop(store, "b:$id", "Book removed") }) { Icon(Sym.Trash, "Remove ${b.str("title")}", tint = Garden.Muted) }
                } }
            })
        }
    }
    if (adding) FormSheet("Add a book", listOf(Field("title", "Title"), Field("author", "Author (optional)", max = 60), Field("status", "Where is it?", Kind.CHOICE, "reading", listOf("reading" to "Reading now", "want" to "Want to read", "done" to "Finished"))), "Add book", { adding = false },
        validate = { if (it["title"].isNullOrBlank()) "Give the book a title." else null },
    ) { v ->
        store.lifePut("b:${newId()}", obj("title" to v["title"]!!.trim(), "author" to v["author"].orEmpty().trim(), "status" to v["status"], "at" to System.currentTimeMillis(), "done" to if (v["status"] == "done") todayKey() else null))
        adding = false; Toasts.show("Book added")
    }
}

/* ---------- Money ---------- */

internal fun euro(v: Double): String = (if (v < 0) "-" else "") + "€%,.2f".format(Locale.UK, kotlin.math.abs(v))

/** What a money entry stores: the amount to the cent. */
internal fun cents(v: Double): Double = Math.round(v * 100) / 100.0

internal fun moneyProblem(label: String, amount: String, day: String, today: String): String? = when {
    label.isBlank() -> "Say what it was for."
    cents(number(amount) ?: 0.0) <= 0.0 -> "Enter an amount above zero."
    day.isBlank() -> "Pick a day."
    day > today -> "Pick a day up to today."
    else -> null
}

@Composable
private fun MoneyScreen(store: Store, back: () -> Unit) {
    var offset by rememberSaveable { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf("") }
    val month = YearMonth.now().plusMonths(offset.toLong())
    val rows = store.lifeList("m:").filter { it.second.str("day").startsWith(month.toString()) }.sortedByDescending { it.second.str("day") }
    val inn = rows.filter { it.second.str("kind") == "in" }.sumOf { it.second.optDouble("amount", 0.0) }
    val out = rows.filter { it.second.str("kind") == "out" }.sumOf { it.second.optDouble("amount", 0.0) }
    val budget = store.life("cfg")?.optDouble("budget", 0.0) ?: 0.0
    Page {
        ScreenHeader(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)), "Calm money: what came in, what went out.", back, "Money")
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset-- }) { Icon(Sym.Back, "Previous month", tint = Garden.Text) }
            IconButton(onClick = { offset++ }, enabled = offset < 0) { Icon(Sym.Next, "Next month", tint = if (offset < 0) Garden.Text else Garden.Border) }
            Box(Modifier.weight(1f))
            OutlinedButton(onClick = { dialog = "entry" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("+ Add entry") }
        }
        Panel {
            // In and Out share a row; what is left is the number you came for, so it is the biggest.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf("In" to inn, "Out" to out).forEach { (label, v) ->
                    Column(Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
                        Text(label, color = Garden.Muted, fontSize = TextSize.Label)
                        Text(euro(v), color = Garden.Text, style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 12.dp).semantics(mergeDescendants = true) { }) {
                Text("Left", color = Garden.Muted, fontSize = TextSize.Label)
                Text(euro(inn - out), color = if (inn - out < 0) Garden.Warn else Garden.Leaf, style = MaterialTheme.typography.displayMedium)
            }
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Spending limit", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() }.weight(1f))
                TextButton(onClick = { dialog = "budget" }, modifier = Modifier.heightIn(min = 48.dp)) { Text(if (budget > 0) "Change" else "Set a limit") }
            }
            if (budget > 0) {
                Box(Modifier.padding(vertical = 8.dp).semantics { contentDescription = "Spent of your limit" }) { Bar((out / budget).toFloat().coerceAtMost(1f), if (out > budget) Garden.Warn else Garden.Lilac) }
                Text("${euro(out)} of ${euro(budget)} spent. ${if (out > budget) "${euro(out - budget)} over." else "${euro(budget - out)} to go."}", color = Garden.Muted, fontSize = TextSize.Label)
            } else Text("Set a monthly limit to see how much room is left.", color = Garden.Muted)
        }
        GroupLabel("Entries")
        if (rows.isEmpty()) EmptyNote("Nothing this month. Add what you earned or spent.")
        else RowGroup(rows.map { (id, m) ->
            { ListRow(m.str("label"), shortDate(m.str("day"))) {
                Text((if (m.str("kind") == "in") "+" else "−") + euro(m.optDouble("amount", 0.0)), color = if (m.str("kind") == "in") Garden.Leaf else Garden.Text, fontWeight = FontWeight.Bold)
                IconButton(onClick = { drop(store, "m:$id", "Entry deleted") }) { Icon(Sym.Trash, "Delete ${m.str("label")}", tint = Garden.Muted) }
            } }
        })
    }
    when (dialog) {
        "entry" -> FormSheet("Add entry", listOf(Field("label", "What for, e.g. Groceries", max = 50), Field("amount", "Amount in €", Kind.DECIMAL), Field("kind", "Type", Kind.CHOICE, "out", listOf("out" to "Spent", "in" to "Came in")), Field("day", "Day", Kind.DATE, todayKey())), "Add entry", { dialog = "" },
            validate = { v -> moneyProblem(v["label"].orEmpty(), v["amount"].orEmpty(), v["day"].orEmpty(), todayKey()) },
        ) { v -> store.lifePut("m:${newId()}", obj("label" to v["label"]!!.trim(), "amount" to jsonValue(cents(number(v["amount"])!!)), "kind" to v["kind"], "day" to v["day"])); dialog = ""; Toasts.show("Entry added") }
        "budget" -> FormSheet("Spending limit", listOf(Field("b", "Monthly limit in € (empty for no limit)", Kind.NUMBER, if (budget > 0) plainNumber(budget) else "")), "Save limit", { dialog = "" }) { v ->
            store.lifePut("cfg", (store.life("cfg") ?: JSONObject()).with("budget" to jsonValue(maxOf(0.0, number(v["b"]) ?: 0.0)))); dialog = ""; Toasts.show("Limit saved")
        }
    }
}

/* ---------- Vision board ---------- */

private const val PICTURE_SIDE = 420

/**
 * A chosen picture as the web app stores it: at most 420 px on its long side, JPEG quality 70, as a data URL.
 * Null when it cannot be read.
 */
internal fun pictureDataUrl(bytes: ByteArray): String? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1; while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PICTURE_SIDE) sample *= 2
    val raw = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    // Phone photos are often stored sideways with a note saying how to turn them.
    val turn = runCatching {
        when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    }.getOrDefault(0f)
    val k = minOf(1f, PICTURE_SIDE.toFloat() / maxOf(raw.width, raw.height))
    val matrix = Matrix().apply { postScale(k, k); postRotate(turn) }
    val small = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
    val out = ByteArrayOutputStream()
    small.compress(Bitmap.CompressFormat.JPEG, 70, out)
    "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()

/** The picture inside a data URL, or null. */
internal fun dataUrlPicture(url: String): Bitmap? = runCatching {
    val bytes = Base64.decode(url.substringAfter("base64,"), Base64.DEFAULT)
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}.getOrNull()

@Composable
private fun VisionScreen(store: Store, back: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var adding by rememberSaveable { mutableStateOf(false) }
    var words by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }    // the chosen file's address
    var problem by rememberSaveable { mutableStateOf("") }
    val choose = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> if (uri != null) picked = uri.toString() }
    val cards = store.lifeList("v:").sortedBy { it.second.optLong("at") }

    fun save() {
        val text = words.trim()
        if (text.isEmpty()) { problem = "Add a few words for the card."; return }
        val file = picked
        adding = false; words = ""; picked = null; problem = ""
        scope.launch {
            val img = file?.let { f -> withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(Uri.parse(f))!!.use { it.readBytes() } }.getOrNull()?.let(::pictureDataUrl) } }
            store.lifePut("v:${newId()}", obj("text" to text, "img" to (img ?: JSONObject.NULL), "at" to System.currentTimeMillis()))
            Toasts.show(if (file != null && img == null) "That picture could not be read. The card was added without it." else "Card added")
        }
    }

    Page {
        ScreenHeader("Vision board", "Pictures and words for the year you want.", back, "Vision board")
        if (!adding) BigButton("+ Add a card") { adding = true }
        else Panel {
            OutlinedTextField(value = words, onValueChange = { words = it.take(60); problem = "" }, label = { Text("Words") }, placeholder = { Text("e.g. A week by the sea") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(onClick = { choose.launch("image/*") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 48.dp)) { Text(if (picked == null) "Picture (optional)" else "✓ Picture chosen · change") }
            Text("The picture is made smaller before it is saved.", color = Garden.Muted, fontSize = TextSize.Small)
            if (problem.isNotEmpty()) Text(problem, color = Garden.Warn, modifier = Modifier.padding(top = 6.dp).semantics { liveRegion = LiveRegionMode.Polite })
            Box(Modifier.padding(top = 10.dp)) { BigButton("Add card", ::save) }
            TextButton(onClick = { adding = false; words = ""; picked = null; problem = "" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Cancel") }
        }
        if (cards.isEmpty()) EmptyNote("An empty board. Add a photo or a few words for something you want this year.")
        cards.chunked(2).forEachIndexed { r, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { c, (id, v) ->
                    val img = v.str("img").takeIf { it.startsWith("data:") }
                    var read by remember(img) { mutableStateOf(img == null) }        // off the main thread, so the board scrolls while photos load
                    val picture by produceState<ImageBitmap?>(null, img) { value = img?.let { withContext(Dispatchers.Default) { dataUrlPicture(it)?.asImageBitmap() } }; read = true }
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Garden.Surface)) {
                        val p = picture
                        if (p != null) Image(p, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.testTag("vision-photo").fillMaxWidth().aspectRatio((p.width.toFloat() / p.height).coerceIn(0.6f, 1.6f)))
                        else if (!read) Box(Modifier.fillMaxWidth().aspectRatio(1f).background(Garden.Surface2))
                        else Box(Modifier.fillMaxWidth().height(70.dp).background(TONES[(r * 2 + c) % TONES.size]))
                        Text(v.str("text"), style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.padding(14.dp))
                        IconButton(onClick = { drop(store, "v:$id", "Card removed") }, modifier = Modifier.align(Alignment.End)) { Icon(Sym.Trash, "Remove ${v.str("text")}", tint = Garden.Muted) }
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
}

/* ---------- Notes ---------- */

@Composable
private fun NotesScreen(store: Store, back: () -> Unit) {
    var open by rememberSaveable { mutableStateOf("") }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val notes = store.lifeList("n:").sortedByDescending { it.second.optLong("at") }
    val current = notes.firstOrNull { it.first == open } ?: notes.firstOrNull()
    // Keep showing the same note while another is added by a sync or the list re-orders as you type.
    LaunchedEffect(current?.first) { open = current?.first.orEmpty() }
    Page(scroll) {
        ScreenHeader("Notes", if (notes.isEmpty()) "A place for loose thoughts." else plural(notes.size, "note"), back, "Notes")
        BigButton("+ New note") { val id = newId(); store.lifePut("n:$id", obj("title" to "", "body" to "", "at" to System.currentTimeMillis())); open = id }
        if (current == null) EmptyNote("No notes yet.")
        else {
            val (id, n) = current
            fun edit(field: String, v: String) { store.lifePut("n:$id", n.with(field to v, "at" to System.currentTimeMillis())) }
            Panel {
                OutlinedTextField(value = n.str("title"), onValueChange = { edit("title", it.take(80)) }, label = { Text("Title") }, placeholder = { Text("Untitled") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = n.str("body"), onValueChange = { edit("body", it) }, label = { Text("Note") }, placeholder = { Text("Write here. Saved as you type.") }, minLines = 9, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                TextButton(onClick = { drop(store, "n:$id", "Note deleted") { open = id }; open = "" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Delete this note", color = Garden.Danger) }
            }
            if (notes.size > 1) {
                GroupLabel("All notes")
                RowGroup(notes.map { (other, x) ->
                    {
                        Box(Modifier.semantics { selected = other == id }) {
                            ListRow(x.str("title").ifEmpty { "Untitled" }, x.str("body").lineSequence().firstOrNull()?.take(60).orEmpty().ifEmpty { "Empty" }, { open = other; scope.launch { scroll.animateScrollTo(0) } }) {
                                if (other == id) Text("Open", color = Garden.Apricot, fontWeight = FontWeight.Bold) else Chevron()
                            }
                        }
                    }
                })
            }
        }
    }
}

/* ---------- Sunday reset ---------- */

private val RESET_STEPS = listOf("Look back at last week's calendar", "Check each goal and update the numbers", "Clear out your notes", "Put next week's events in the calendar", "Pick three things that matter", "Tidy your space for ten minutes")

/** The average of the week's moods, rounded as the web app does; "No entries" without any. */
internal fun averageMood(moods: List<Int>): String = if (moods.isEmpty()) "No entries" else MOODS[Math.round(moods.average()).toInt().coerceIn(0, 4)]

@Composable
private fun ResetScreen(store: Store, back: () -> Unit) {
    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
    val r = store.life("r:$monday") ?: JSONObject()
    val checks = r.optJSONObject("checks") ?: JSONObject()
    val top = (0..2).map { i -> r.optJSONArray("top")?.takeIf { !it.isNull(i) }?.optString(i, "") ?: "" }
    val week = (0..6).map { today.minusDays(it.toLong()).toString() }
    val habitsDone = week.sumOf { d -> store.lifeList("hab:").count { store.get(d, "rt:hab:${it.first}") == 1f } }
    val moods = week.mapNotNull { store.life("j:$it")?.moodOrNull() }
    val nextStart = LocalDate.parse(monday).plusDays(7).toString(); val nextEnd = LocalDate.parse(monday).plusDays(14).toString()
    val nextEvents = store.lifeList("ev:").count { it.second.str("day") >= nextStart && it.second.str("day") < nextEnd }
    val done = RESET_STEPS.indices.count { checks.optBoolean(it.toString()) }
    Page {
        ScreenHeader("Sunday reset", "Week of ${LocalDate.parse(monday).format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK))}. $done of ${RESET_STEPS.size} done.", back, "Sunday reset")
        Panel {
            listOf("Your habits done, last 7 days" to habitsDone.toString(), "Average mood" to averageMood(moods), "Events next week" to nextEvents.toString()).forEach { (label, v) ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = Garden.Muted, modifier = Modifier.weight(1f))
                    Text(v, style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
                }
            }
        }
        GroupLabel("The reset")
        RowGroup(RESET_STEPS.mapIndexed { i, s ->
            val on = checks.optBoolean(i.toString());
            { ListRow(s, onClick = { store.lifePut("r:$monday", r.with("checks" to checks.with(i.toString() to !on))) }, done = on, leading = { Tick(on) }) }
        })
        Panel {
            Text("Three things that matter", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            top.forEachIndexed { i, t ->
                OutlinedTextField(value = t, onValueChange = { v -> store.lifePut("r:$monday", r.with("top" to JSONArray(top.toMutableList().also { it[i] = v.take(100) }))) },
                    placeholder = { Text("Next week I will…") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).semantics { contentDescription = "Thing ${i + 1}" })
            }
            Text("Saved as you type.", color = Garden.Muted, fontSize = TextSize.Small, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** A slider from 1 to 10. Until it is touched it is grey and has no value; letting go of it where it stands counts as choosing that number. */
@Composable
private fun RatingSlider(value: Int?, name: String, none: String, set: (Int) -> Unit) {
    val quiet = Garden.Muted.copy(alpha = 0.6f)
    Slider(
        value = (value ?: 5).toFloat(), onValueChange = { set(Math.round(it)) }, onValueChangeFinished = { if (value == null) set(5) }, valueRange = 1f..10f, steps = 8,
        colors = if (value == null) SliderDefaults.colors(thumbColor = quiet, activeTrackColor = quiet) else SliderDefaults.colors(),
        modifier = Modifier.semantics { contentDescription = name; if (value == null) stateDescription = none },
    )
}

/* ---------- Life areas ---------- */

@Composable
private fun AreasScreen(store: Store, back: () -> Unit, goals: () -> Unit) {
    val areas = store.life("areas") ?: JSONObject()
    val values = AREAS.map { if (areas.isNull(it)) null else areas.optInt(it) }      // null = not rated yet
    val tied = store.lifeList("g:").sortedBy { it.second.optLong("at") }.map { it.second }
    Page {
        ScreenHeader("Life areas", "Rate each area from 1 to 10. A round wheel rolls best.", back, "Life areas")
        Panel {
            AREAS.forEachIndexed { i, a ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = if (i == 0) 0.dp else 8.dp)) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(TONES[i]))
                    Text("$a: ${values[i]?.let { "$it of 10" } ?: "not rated"}", color = Garden.Text)
                }
                RatingSlider(values[i], a, "Not rated") { store.lifePut("areas", areas.with(a to it)) }
                val names = tied.filter { it.str("area") == a }.map { it.str("title") }
                if (names.isNotEmpty()) Text("Goals: ${names.joinToString(", ")}", color = Garden.Muted, fontSize = TextSize.Label)
            }
            Text("Tie a goal to an area when you add a goal.", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 12.dp))
            TextButton(onClick = goals, modifier = Modifier.heightIn(min = 48.dp)) { Text("Add a goal") }
        }
        Panel {
            Text("Your wheel", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.semantics { heading() })
            val said = "Life areas: " + AREAS.mapIndexed { i, a -> "$a ${values[i]?.let { "$it of 10" } ?: "not rated"}" }.joinToString(", ")
            Canvas(Modifier.fillMaxWidth().height(260.dp).semantics { contentDescription = said }) {
                val c = center; val radius = size.minDimension * 0.42f
                fun pt(i: Int, v: Float): Offset { val a = Math.PI * 2 * i / AREAS.size - Math.PI / 2; return Offset(c.x + (cos(a) * radius * v / 10f).toFloat(), c.y + (sin(a) * radius * v / 10f).toFloat()) }
                fun ring(v: (Int) -> Float) = Path().apply { AREAS.indices.forEach { i -> pt(i, v(i)).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }; close() }
                listOf(2.5f, 5f, 7.5f, 10f).forEach { v -> drawPath(ring { v }, Garden.Border, style = Stroke(1.dp.toPx())) }
                AREAS.indices.forEach { drawLine(Garden.Border, c, pt(it, 10f), 1.dp.toPx()) }
                val shape = ring { values[it]?.toFloat() ?: 0f }
                drawPath(shape, Garden.Lilac.copy(alpha = 0.3f)); drawPath(shape, Garden.Lilac, style = Stroke(2.5.dp.toPx()))
                AREAS.indices.forEach { i -> values[i]?.let { drawCircle(TONES[i], 4.5.dp.toPx(), pt(i, it.toFloat())) } }
            }
        }
    }
}

/* ---------- Breathe ---------- */

@Composable
private fun BreatheScreen(back: () -> Unit) {
    var minutes by remember { mutableIntStateOf(0) }       // 0 = not running
    var inhale by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("Pick how long.") }
    LaunchedEffect(minutes) {
        if (minutes == 0) return@LaunchedEffect
        val end = System.currentTimeMillis() + minutes * 60_000L
        while (System.currentTimeMillis() < end) {
            inhale = true; message = "Breathe in"; delay(4000)
            inhale = false; message = "Breathe out"; delay(6000)
        }
        minutes = 0; message = "Done. Notice how you feel."
    }
    val size by animateFloatAsState(if (inhale) 1f else 0.6f, tween(if (inhale) 4000 else 6000, easing = FastOutSlowInEasing), label = "breath")
    Page {
        ScreenHeader("Breathe", "In for 4, out for 6. A few minutes slows your heart rate.", back, "Breathe")
        Panel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.padding(16.dp).size(170.dp).scale(size).clip(androidx.compose.foundation.shape.CircleShape).background(Brush.radialGradient(listOf(Garden.Lilac, Garden.Apricot))).clearAndSetSemantics { })
                Text(message, style = MaterialTheme.typography.titleMedium, color = Garden.Text, textAlign = TextAlign.Center)
                Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (minutes == 0) listOf(1, 3, 5).forEach { m -> OutlinedButton(onClick = { minutes = m }) { Text("$m min") } }
                    else OutlinedButton(onClick = { minutes = 0; inhale = false; message = "Pick how long." }) { Text("Stop") }
                }
            }
        }
    }
}
