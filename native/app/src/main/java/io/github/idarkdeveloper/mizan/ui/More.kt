package io.github.idarkdeveloper.mizan.ui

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
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Air
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Cloud
import io.github.idarkdeveloper.mizan.data.Content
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
private fun euro(v: Double): String = "€%,.2f".format(Locale.UK, v)
private fun plural(n: Int, one: String, many: String = one + "s") = "$n ${if (n == 1) one else many}"

@Composable
private fun Page(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

/** The More tab and everything behind it. [route] is "more" or one of the inner screens. */
@Composable
fun MoreSection(store: Store, content: Content, route: String, go: (String) -> Unit) {
    val back = { go("more") }
    when (route) {
        "journal" -> JournalScreen(store, back)
        "calendar" -> CalendarScreen(store, back)
        "habits" -> HabitsScreen(store, back)
        "goals" -> GoalsScreen(store, back)
        "library" -> LibraryScreen(store, back)
        "money" -> MoneyScreen(store, back)
        "vision" -> VisionScreen(store, back)
        "notes" -> NotesScreen(store, back)
        "reset" -> ResetScreen(store, back)
        "areas" -> AreasScreen(store, back)
        "breathe" -> BreatheScreen(back)
        "profile" -> ProfileScreen(store, content, back) { go("account") }
        "account" -> AccountScreen(store, remember(content) { Cloud(content.syncUrl, content.syncKey) }) { go("profile") }
        else -> MoreMenu(store, go)
    }
}

@Composable
private fun MoreMenu(store: Store, go: (String) -> Unit) {
    val today = todayKey()
    val mood = store.life("j:$today")?.takeIf { it.has("mood") }?.optInt("mood")
    val coming = store.lifeList("ev:").count { it.second.str("day") >= today }
    val habits = store.lifeList("hab:").size
    Page {
        ScreenHeader("More", "Journal, goals, books, money and notes")
        GroupLabel("Your day")
        RowGroup(listOf(
            { ListRow("Journal", mood?.let { "Today: ${MOODS[it]}" } ?: "How are you, really?", { go("journal") }, leading = { IconBadge(Icons.Outlined.Edit) }) { Chevron() } },
            { ListRow("Calendar", if (coming > 0) "$coming coming up" else "Appointments and plans", { go("calendar") }, leading = { IconBadge(Icons.Outlined.CalendarMonth) }) { Chevron() } },
            { ListRow("My habits", if (habits > 0) plural(habits, "habit") + " of your own" else "Add your own, like reading", { go("habits") }, leading = { IconBadge(Icons.Outlined.CheckCircle) }) { Chevron() } },
        ))
        GroupLabel("Plan and reflect")
        RowGroup(listOf(
            { ListRow("Goals", "What you are working towards", { go("goals") }, leading = { IconBadge(Icons.Outlined.EmojiEvents) }) { Chevron() } },
            { ListRow("Library", "Books you are reading, want to read and finished", { go("library") }, leading = { IconBadge(Icons.AutoMirrored.Outlined.MenuBook) }) { Chevron() } },
            { ListRow("Money", "Spending against your budget", { go("money") }, leading = { IconBadge(Icons.Outlined.Savings) }) { Chevron() } },
            { ListRow("Vision board", "The life you are building", { go("vision") }, leading = { IconBadge(Icons.Outlined.StarBorder) }) { Chevron() } },
            { ListRow("Notes", "Quick notes and lists", { go("notes") }, leading = { IconBadge(Icons.AutoMirrored.Outlined.StickyNote2) }) { Chevron() } },
            { ListRow("Sunday reset", "A short weekly check-in", { go("reset") }, leading = { IconBadge(Icons.Outlined.Refresh) }) { Chevron() } },
            { ListRow("Life areas", "How balanced your life feels", { go("areas") }, leading = { IconBadge(Icons.Outlined.FavoriteBorder) }) { Chevron() } },
            { ListRow("Breathe", "In for 4, out for 6", { go("breathe") }, leading = { IconBadge(Icons.Outlined.Air) }) { Chevron() } },
        ))
        GroupLabel("You")
        RowGroup(listOf({ ListRow("Profile & settings", store.name.ifEmpty { "Your name, goals, appearance, data" }, { go("profile") }, leading = { IconBadge(Icons.Outlined.AccountCircle) }) { Chevron() } }))
    }
}

/* ---------- Journal ---------- */

@Composable
private fun JournalScreen(store: Store, back: () -> Unit) {
    val today = todayKey()
    var day by remember { mutableStateOf(today) }
    val j = store.life("j:$day") ?: JSONObject()
    val mood = if (j.has("mood")) j.optInt("mood") else null
    val good = (0..2).map { i -> j.optJSONArray("good")?.optString(i, "") ?: "" }
    fun save(vararg p: Pair<String, Any?>) = store.lifePut("j:$day", j.with(*p))
    val entries = store.lifeList("j:").filter { it.second.has("mood") || it.second.str("text").isNotEmpty() }.reversed()
    Page {
        ScreenHeader("How are you, really?", "${if (entries.isNotEmpty()) plural(entries.size, "entry", "entries") + " so far. " else ""}Two minutes a day is plenty.", back)
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(if (day == today) "Today" else "Earlier", color = Garden.Muted, fontSize = 13.sp)
                    Text(longDate(day), style = MaterialTheme.typography.titleMedium, color = Garden.Text)
                }
                IconButton(onClick = { day = LocalDate.parse(day).minusDays(1).toString() }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous day", tint = Garden.Text) }
                IconButton(onClick = { day = LocalDate.parse(day).plusDays(1).toString() }, enabled = day < today) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next day", tint = if (day < today) Garden.Text else Garden.Border) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MOODS.forEachIndexed { i, label ->
                    val on = mood == i
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Garden.Surface2 else Color.Transparent)
                            .clickable(role = Role.RadioButton) { save("mood" to if (on) null else i) }.padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Canvas(Modifier.size(34.dp)) { face(i) }
                        Text(label, color = if (on) Garden.Text else Garden.Muted, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
                    }
                }
            }
            val energy = j.optInt("energy", 5)
            Text("Energy: $energy of 10", color = Garden.Text, modifier = Modifier.padding(top = 12.dp))
            Slider(value = energy.toFloat(), onValueChange = { save("energy" to it.toInt()) }, valueRange = 1f..10f, steps = 8, modifier = Modifier.semantics { contentDescription = "Energy" })
            Text("Three good things", color = Garden.Text)
            listOf("Something small that made you smile", "Someone you appreciate", "Something you did well").forEachIndexed { i, hint ->
                OutlinedTextField(
                    value = good[i], onValueChange = { v -> save("good" to JSONArray(good.toMutableList().also { g -> g[i] = v.take(140) })) },
                    placeholder = { Text(hint) }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
            OutlinedTextField(
                value = j.str("text"), onValueChange = { save("text" to it) }, label = { Text("On your mind") },
                minLines = 4, modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
            )
            Text("Saved as you type.", color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        if (entries.isNotEmpty()) {
            GroupLabel("Recent entries")
            RowGroup(entries.take(7).map { (d, e) ->
                { ListRow(shortDate(d), e.str("text").lineSequence().firstOrNull()?.take(60).orEmpty().ifEmpty { if (e.has("mood")) MOODS[e.optInt("mood")] else "" }, { day = d },
                    leading = { if (e.has("mood")) Canvas(Modifier.size(30.dp)) { face(e.optInt("mood")) } else Box(Modifier.size(30.dp)) }) }
            })
        }
    }
}

/* ---------- Calendar ---------- */

@Composable
private fun CalendarScreen(store: Store, back: () -> Unit) {
    val today = todayKey()
    var editing by remember { mutableStateOf<String?>(null) }   // "" = new, otherwise the id
    val all = store.lifeList("ev:").sortedWith(compareBy({ it.second.str("day") }, { it.second.str("start") }))
    val coming = all.filter { it.second.str("day") >= today }
    val past = all.filter { it.second.str("day") < today }.reversed().take(5)
    Page {
        ScreenHeader("What is coming up", if (coming.isNotEmpty()) plural(coming.size, "event") + " coming up." else "Appointments and plans.", back)
        BigButton("+ Add event") { editing = "" }
        if (coming.isEmpty()) EmptyNote("Nothing planned. Add a dentist visit, a lesson or dinner with a friend.")
        coming.groupBy { it.second.str("day") }.forEach { (d, list) ->
            GroupLabel(when (d) { today -> "Today"; LocalDate.parse(today).plusDays(1).toString() -> "Tomorrow"; else -> longDate(d) })
            RowGroup(list.map { (id, e) -> { ListRow(e.str("title"), "${e.str("start")} to ${e.str("end")}", { editing = id }) { Chevron() } } })
        }
        if (past.isNotEmpty()) {
            GroupLabel("Earlier")
            RowGroup(past.map { (id, e) -> { ListRow(e.str("title"), "${shortDate(e.str("day"))}, ${e.str("start")}", { editing = id }) { Chevron() } } })
        }
    }
    editing?.let { id ->
        val e = store.life("ev:$id") ?: obj("title" to "", "day" to today, "start" to "09:00", "end" to "10:00")
        FormDialog(
            if (id.isEmpty()) "Add event" else "Edit event",
            listOf(Field("title", "What", initial = e.str("title"), max = 60), Field("day", "Day", Kind.DATE, e.str("day")), Field("start", "From", Kind.TIME, e.str("start")), Field("end", "To", Kind.TIME, e.str("end"))),
            if (id.isEmpty()) "Add event" else "Save event", { editing = null },
            validate = { v -> when { v["title"].isNullOrBlank() -> "Give the event a name."; (v["end"] ?: "") <= (v["start"] ?: "") -> "The end time is before the start. Pick a later end time."; else -> null } },
            onDelete = if (id.isEmpty()) null else ({ store.lifePut("ev:$id", null); editing = null }),
        ) { v -> store.lifePut("ev:${id.ifEmpty { newId() }}", obj("title" to v["title"]!!.trim(), "day" to v["day"], "start" to v["start"], "end" to v["end"])); editing = null }
    }
}

/* ---------- My habits ---------- */

@Composable
private fun HabitsScreen(store: Store, back: () -> Unit) {
    val today = todayKey()
    var adding by remember { mutableStateOf(false) }
    val habits = store.lifeList("hab:")
    Page {
        ScreenHeader("My habits", "Things of your own to do every day. Tick them here.", back)
        BigButton("+ Add habit") { adding = true }
        if (habits.isEmpty()) EmptyNote("No habits yet. Try reading 20 pages, or calling family.")
        else RowGroup(habits.map { (id, h) ->
            val done = store.get(today, "rt:hab:$id") == 1f;
            { ListRow(h.str("name"), h.str("at").let { if (it.isEmpty()) "Any time" else "At $it" }, { store.set(today, "rt:hab:$id", if (done) null else 1f) }, done = done, leading = { Tick(done) }) {
                IconButton(onClick = { store.lifePut("hab:$id", null) }) { Icon(Icons.Outlined.Delete, "Remove ${h.str("name")}", tint = Garden.Muted) }
            } }
        })
    }
    if (adding) FormDialog("Add habit", listOf(Field("name", "Habit", max = 28), Field("at", "Time (optional)", Kind.TIME)), "Add habit", { adding = false },
        validate = { if (it["name"].isNullOrBlank()) "Give the habit a name." else null },
    ) { v -> store.lifePut("hab:${newId()}", obj("name" to v["name"]!!.trim(), "at" to v["at"]?.ifEmpty { null })); adding = false }
}

/* ---------- Goals ---------- */

private fun goalPct(g: JSONObject): Float = g.optJSONArray("steps")?.objects()?.let { s -> if (s.isEmpty()) 0f else s.count { it.optBoolean("done") } / s.size.toFloat() }
    ?: (g.optDouble("value", 0.0) / g.optDouble("target", 1.0)).toFloat().coerceIn(0f, 1f)

@Composable
private fun GoalsScreen(store: Store, back: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val goals = store.lifeList("g:").sortedBy { it.second.optLong("at") }
    val reached = goals.count { goalPct(it.second) >= 1f }
    Page {
        ScreenHeader("Where you're headed", if (goals.isEmpty()) "A goal with a number or a few steps is easier to keep." else "${goals.size - reached} active, $reached reached", back)
        BigButton("+ Add a goal") { adding = true }
        if (goals.isEmpty()) EmptyNote("Nothing here yet. Start with one thing you would be glad to have done by spring.")
        goals.forEachIndexed { i, (id, g) ->
            val tone = TONES[g.optInt("tone", i) % TONES.size]
            val p = goalPct(g)
            val steps = g.optJSONArray("steps")?.objects()
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.str("title"), style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.weight(1f))
                    Text("${(p * 100).toInt()}%", style = MaterialTheme.typography.headlineSmall, color = tone)
                }
                if (g.str("why").isNotEmpty()) Text(g.str("why"), color = Garden.Muted, fontSize = 14.sp)
                listOfNotNull(g.str("due").takeIf { it.isNotEmpty() }?.let { "By ${niceDate(it)}" }, g.str("area").takeIf { it.isNotEmpty() }).joinToString(" · ").let { if (it.isNotEmpty()) Text(it, color = Garden.Muted, fontSize = 14.sp) }
                Box(Modifier.padding(vertical = 10.dp)) { Bar(p, tone) }
                if (steps != null) steps.forEachIndexed { k, s ->
                    ListRow(s.str("t"), onClick = {
                        store.lifePut("g:$id", g.with("steps" to JSONArray(steps.mapIndexed { n, x -> if (n == k) x.with("done" to !x.optBoolean("done")) else x })))
                    }, done = s.optBoolean("done"), leading = { Tick(s.optBoolean("done")) })
                } else Row(verticalAlignment = Alignment.CenterVertically) {
                    val value = g.optInt("value"); val target = g.optInt("target")
                    Text("$value of $target ${g.str("unit")}".trim(), color = Garden.Text, modifier = Modifier.weight(1f))
                    IconButton(onClick = { store.lifePut("g:$id", g.with("value" to (value - 1).coerceAtLeast(0))) }, enabled = value > 0) { Icon(Icons.Outlined.Remove, "One less", tint = Garden.Text) }
                    IconButton(onClick = { store.lifePut("g:$id", g.with("value" to value + 1)) }) { Icon(Icons.Outlined.Add, "One more", tint = Garden.Text) }
                }
                TextButton(onClick = { store.lifePut("g:$id", null) }) { Text("Remove goal", color = Garden.Muted) }
            }
        }
    }
    if (adding) FormDialog(
        "Add a goal",
        listOf(Field("title", "Goal, e.g. Read 24 books", max = 70), Field("why", "Why it matters (optional)", max = 90), Field("n", "Target number", Kind.NUMBER), Field("unit", "Counted in, e.g. books", max = 16),
            Field("steps", "Or list the steps, one per line", Kind.LONG, max = 600), Field("due", "Finish by (optional)", Kind.DATE), Field("area", "Life area (optional)", Kind.CHOICE, options = AREAS.map { it to it })),
        "Add goal", { adding = false },
        validate = { v -> when { v["title"].isNullOrBlank() -> "Give the goal a name."; v["steps"].isNullOrBlank() && (v["n"]?.toIntOrNull() ?: 0) <= 0 -> "Give the goal a target number, or list its steps."; else -> null } },
    ) { v ->
        val steps = v["steps"].orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }
        val base = obj("title" to v["title"]!!.trim(), "why" to v["why"]?.trim(), "due" to v["due"], "area" to v["area"], "tone" to goals.size % TONES.size, "at" to System.currentTimeMillis())
        store.lifePut("g:${newId()}", if (steps.isNotEmpty()) base.with("steps" to JSONArray(steps.map { obj("t" to it, "done" to false) })) else base.with("target" to v["n"]!!.toInt(), "value" to 0, "unit" to v["unit"]?.trim()))
        adding = false
    }
}

/* ---------- Library ---------- */

@Composable
private fun LibraryScreen(store: Store, back: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val books = store.lifeList("b:").sortedBy { it.second.optLong("at") }
    val year = LocalDate.now().year.toString()
    val finishedThisYear = books.count { it.second.str("status") == "done" && it.second.str("done").startsWith(year) }
    Page {
        ScreenHeader("Your shelf", "${plural(finishedThisYear, "book")} finished in $year.", back)
        BigButton("+ Add a book") { adding = true }
        listOf(Triple("reading", "Reading now", "Nothing on the go."), Triple("want", "Want to read", "Add the next one you have in mind."), Triple("done", "Finished", "No finished books yet.")).forEach { (status, title, empty) ->
            GroupLabel(title)
            val items = books.filter { it.second.str("status") == status }
            if (items.isEmpty()) EmptyNote(empty) else RowGroup(items.map { (id, b) ->
                { ListRow(b.str("title"), b.str("author")) {
                    when (status) {
                        "want" -> TextButton(onClick = { store.lifePut("b:$id", b.with("status" to "reading")) }) { Text("Start") }
                        "reading" -> TextButton(onClick = { store.lifePut("b:$id", b.with("status" to "done", "done" to todayKey())) }) { Text("Finished") }
                    }
                    IconButton(onClick = { store.lifePut("b:$id", null) }) { Icon(Icons.Outlined.Delete, "Remove ${b.str("title")}", tint = Garden.Muted) }
                } }
            })
        }
    }
    if (adding) FormDialog("Add a book", listOf(Field("title", "Title"), Field("author", "Author (optional)", max = 60), Field("status", "Where is it?", Kind.CHOICE, "reading", listOf("reading" to "Reading now", "want" to "Want to read", "done" to "Finished"))), "Add book", { adding = false },
        validate = { if (it["title"].isNullOrBlank()) "Give the book a title." else null },
    ) { v -> store.lifePut("b:${newId()}", obj("title" to v["title"]!!.trim(), "author" to v["author"]?.trim(), "status" to v["status"], "at" to System.currentTimeMillis(), "done" to if (v["status"] == "done") todayKey() else null)); adding = false }
}

/* ---------- Money ---------- */

@Composable
private fun MoneyScreen(store: Store, back: () -> Unit) {
    var offset by remember { mutableIntStateOf(0) }
    var dialog by remember { mutableStateOf("") }
    val month = YearMonth.now().plusMonths(offset.toLong())
    val rows = store.lifeList("m:").filter { it.second.str("day").startsWith(month.toString()) }.sortedByDescending { it.second.str("day") }
    val inn = rows.filter { it.second.str("kind") == "in" }.sumOf { it.second.optDouble("amount", 0.0) }
    val out = rows.filter { it.second.str("kind") != "in" }.sumOf { it.second.optDouble("amount", 0.0) }
    val budget = store.life("cfg")?.optDouble("budget", 0.0) ?: 0.0
    Page {
        ScreenHeader(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)), "Calm money: what came in, what went out.", back)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { offset-- }) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, "Previous month", tint = Garden.Text) }
            IconButton(onClick = { offset++ }, enabled = offset < 0) { Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "Next month", tint = if (offset < 0) Garden.Text else Garden.Border) }
            Box(Modifier.weight(1f))
            OutlinedButton(onClick = { dialog = "entry" }) { Text("+ Add entry") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(Triple("In", inn, Garden.Text), Triple("Out", out, Garden.Text), Triple("Left", inn - out, if (inn - out < 0) Garden.Apricot else Garden.Leaf)).forEach { (label, v, color) ->
                Panel(Modifier.weight(1f)) { Text(label, color = Garden.Muted, fontSize = 13.sp); Text(euro(v), color = color, style = MaterialTheme.typography.titleMedium, maxLines = 1) }
            }
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Spending limit", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.weight(1f))
                TextButton(onClick = { dialog = "budget" }) { Text(if (budget > 0) "Change" else "Set a limit") }
            }
            if (budget > 0) {
                Box(Modifier.padding(vertical = 8.dp)) { Bar((out / budget).toFloat(), if (out > budget) Garden.Apricot else Garden.Lilac) }
                Text("${euro(out)} of ${euro(budget)} spent. ${if (out > budget) "${euro(out - budget)} over." else "${euro(budget - out)} to go."}", color = Garden.Muted, fontSize = 14.sp)
            } else Text("Set a monthly limit to see how much room is left.", color = Garden.Muted)
        }
        GroupLabel("Entries")
        if (rows.isEmpty()) EmptyNote("Nothing this month. Add what you earned or spent.")
        else RowGroup(rows.map { (id, m) ->
            { ListRow(m.str("label"), shortDate(m.str("day"))) {
                Text((if (m.str("kind") == "in") "+" else "−") + euro(m.optDouble("amount", 0.0)), color = if (m.str("kind") == "in") Garden.Leaf else Garden.Text, fontWeight = FontWeight.Bold)
                IconButton(onClick = { store.lifePut("m:$id", null) }) { Icon(Icons.Outlined.Delete, "Delete ${m.str("label")}", tint = Garden.Muted) }
            } }
        })
    }
    when (dialog) {
        "entry" -> FormDialog("Add entry", listOf(Field("label", "What for, e.g. Groceries", max = 50), Field("amount", "Amount in €", Kind.DECIMAL), Field("kind", "Type", Kind.CHOICE, "out", listOf("out" to "Spent", "in" to "Came in")), Field("day", "Day", Kind.DATE, todayKey())), "Add entry", { dialog = "" },
            validate = { v -> when { v["label"].isNullOrBlank() -> "Say what it was for."; (v["amount"]?.replace(',', '.')?.toDoubleOrNull() ?: 0.0) <= 0.0 -> "Enter an amount above zero."; else -> null } },
        ) { v -> store.lifePut("m:${newId()}", obj("label" to v["label"]!!.trim(), "amount" to v["amount"]!!.replace(',', '.').toDouble(), "kind" to v["kind"], "day" to v["day"])); dialog = "" }
        "budget" -> FormDialog("Spending limit", listOf(Field("b", "Monthly limit in € (empty for none)", Kind.NUMBER, if (budget > 0) budget.toInt().toString() else "")), "Save limit", { dialog = "" }) { v ->
            store.lifePut("cfg", (store.life("cfg") ?: JSONObject()).with("budget" to (v["b"]?.toDoubleOrNull() ?: 0.0))); dialog = ""
        }
    }
}

/* ---------- Vision board ---------- */

@Composable
private fun VisionScreen(store: Store, back: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    val cards = store.lifeList("v:").sortedBy { it.second.optLong("at") }
    Page {
        ScreenHeader("Vision board", "Words for the year you want.", back)
        BigButton("+ Add a card") { adding = true }
        if (cards.isEmpty()) EmptyNote("An empty board. Add a few words for something you want this year.")
        cards.chunked(2).forEachIndexed { r, pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEachIndexed { c, (id, v) ->
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Garden.Surface)) {
                        Box(Modifier.fillMaxWidth().height(6.dp).background(TONES[(r * 2 + c) % TONES.size]))
                        Text(v.str("text"), style = MaterialTheme.typography.headlineSmall, color = Garden.Text, modifier = Modifier.padding(14.dp))
                        IconButton(onClick = { store.lifePut("v:$id", null) }, modifier = Modifier.align(Alignment.End)) { Icon(Icons.Outlined.Delete, "Remove ${v.str("text")}", tint = Garden.Muted) }
                    }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
    }
    if (adding) FormDialog("Add a card", listOf(Field("text", "Words, e.g. A week by the sea", max = 60)), "Add card", { adding = false }, validate = { if (it["text"].isNullOrBlank()) "Add a few words for the card." else null }) { v ->
        store.lifePut("v:${newId()}", obj("text" to v["text"]!!.trim(), "at" to System.currentTimeMillis())); adding = false
    }
}

/* ---------- Notes ---------- */

@Composable
private fun NotesScreen(store: Store, back: () -> Unit) {
    var open by remember { mutableStateOf<String?>(null) }
    val notes = store.lifeList("n:").sortedByDescending { it.second.optLong("at") }
    val current = open?.let { id -> store.life("n:$id")?.let { id to it } }
    if (current != null) {
        val (id, n) = current
        Page {
            ScreenHeader("Note", "Saved as you type.") { open = null }
            OutlinedTextField(value = n.str("title"), onValueChange = { store.lifePut("n:$id", n.with("title" to it.take(80), "at" to System.currentTimeMillis())) }, label = { Text("Title") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = n.str("body"), onValueChange = { store.lifePut("n:$id", n.with("body" to it, "at" to System.currentTimeMillis())) }, label = { Text("Note") }, minLines = 10, modifier = Modifier.fillMaxWidth())
            TextButton(onClick = { store.lifePut("n:$id", null); open = null }) { Text("Delete this note", color = Garden.Apricot) }
        }
    } else Page {
        ScreenHeader("Notes", if (notes.isEmpty()) "A place for loose thoughts." else plural(notes.size, "note"), back)
        BigButton("+ New note") { val id = newId(); store.lifePut("n:$id", obj("title" to "", "body" to "", "at" to System.currentTimeMillis())); open = id }
        if (notes.isEmpty()) EmptyNote("No notes yet.")
        else RowGroup(notes.map { (id, n) -> { ListRow(n.str("title").ifEmpty { "Untitled" }, n.str("body").lineSequence().firstOrNull()?.take(60).orEmpty().ifEmpty { "Empty" }, { open = id }) { Chevron() } } })
    }
}

/* ---------- Sunday reset ---------- */

private val RESET_STEPS = listOf("Look back at last week's calendar", "Check each goal and update the numbers", "Clear out your notes", "Put next week's events in the calendar", "Pick three things that matter", "Tidy your space for ten minutes")

@Composable
private fun ResetScreen(store: Store, back: () -> Unit) {
    val today = LocalDate.now()
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()
    val r = store.life("r:$monday") ?: JSONObject()
    val checks = r.optJSONObject("checks") ?: JSONObject()
    val top = (0..2).map { r.optJSONArray("top")?.optString(it, "") ?: "" }
    val week = (0..6).map { today.minusDays(it.toLong()).toString() }
    val habitsDone = week.sumOf { d -> store.lifeList("hab:").count { store.get(d, "rt:hab:${it.first}") == 1f } }
    val moods = week.mapNotNull { store.life("j:$it")?.takeIf { j -> j.has("mood") }?.optInt("mood") }
    val nextStart = LocalDate.parse(monday).plusDays(7).toString(); val nextEnd = LocalDate.parse(monday).plusDays(14).toString()
    val nextEvents = store.lifeList("ev:").count { it.second.str("day") >= nextStart && it.second.str("day") < nextEnd }
    val done = RESET_STEPS.indices.count { checks.optBoolean(it.toString()) }
    Page {
        ScreenHeader("Sunday reset", "Week of ${LocalDate.parse(monday).format(DateTimeFormatter.ofPattern("d MMMM", Locale.UK))}. $done of ${RESET_STEPS.size} done.", back)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("Habits done, 7 days" to habitsDone.toString(), "Average mood" to (if (moods.isEmpty()) "–" else MOODS[moods.average().toInt()]), "Events next week" to nextEvents.toString()).forEach { (label, v) ->
                Panel(Modifier.weight(1f)) { Text(label, color = Garden.Muted, fontSize = 13.sp); Text(v, style = MaterialTheme.typography.titleMedium, color = Garden.Text) }
            }
        }
        GroupLabel("The reset")
        RowGroup(RESET_STEPS.mapIndexed { i, s ->
            val on = checks.optBoolean(i.toString());
            { ListRow(s, onClick = { store.lifePut("r:$monday", r.with("checks" to checks.with(i.toString() to !on))) }, done = on, leading = { Tick(on) }) }
        })
        Panel {
            Text("Three things that matter", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
            top.forEachIndexed { i, t ->
                OutlinedTextField(value = t, onValueChange = { v -> store.lifePut("r:$monday", r.with("top" to JSONArray(top.toMutableList().also { it[i] = v.take(100) }))) },
                    placeholder = { Text("Next week I will…") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        }
    }
}

/* ---------- Life areas ---------- */

@Composable
private fun AreasScreen(store: Store, back: () -> Unit) {
    val areas = store.life("areas") ?: JSONObject()
    val values = AREAS.map { areas.optInt(it, 5) }
    Page {
        ScreenHeader("Life areas", "Rate each area from 1 to 10. A round wheel rolls best.", back)
        Panel {
            AREAS.forEachIndexed { i, a ->
                Text("$a: ${values[i]} of 10", color = Garden.Text)
                Slider(value = values[i].toFloat(), onValueChange = { store.lifePut("areas", areas.with(a to it.toInt())) }, valueRange = 1f..10f, steps = 8, modifier = Modifier.semantics { contentDescription = a })
            }
        }
        Panel {
            Text("Your wheel", style = MaterialTheme.typography.titleMedium, color = Garden.Text)
            Canvas(Modifier.fillMaxWidth().height(260.dp).clearAndSetSemantics { }) {
                val c = center; val radius = size.minDimension * 0.42f
                fun pt(i: Int, v: Float): Offset { val a = Math.PI * 2 * i / AREAS.size - Math.PI / 2; return Offset(c.x + (cos(a) * radius * v / 10f).toFloat(), c.y + (sin(a) * radius * v / 10f).toFloat()) }
                fun ring(v: (Int) -> Float) = Path().apply { AREAS.indices.forEach { i -> pt(i, v(i)).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }; close() }
                listOf(2.5f, 5f, 7.5f, 10f).forEach { v -> drawPath(ring { v }, Garden.Border, style = Stroke(1.dp.toPx())) }
                AREAS.indices.forEach { drawLine(Garden.Border, c, pt(it, 10f), 1.dp.toPx()) }
                val shape = ring { values[it].toFloat() }
                drawPath(shape, Garden.Lilac.copy(alpha = 0.3f)); drawPath(shape, Garden.Lilac, style = Stroke(2.5.dp.toPx()))
                AREAS.indices.forEach { drawCircle(TONES[it], 4.5.dp.toPx(), pt(it, values[it].toFloat())) }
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
        ScreenHeader("Breathe", "In for 4, out for 6. A few minutes slows your heart rate.", back)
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
