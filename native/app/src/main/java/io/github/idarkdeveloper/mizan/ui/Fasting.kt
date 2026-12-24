package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.FastTimes
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.countdown
import io.github.idarkdeveloper.mizan.data.fastMark
import io.github.idarkdeveloper.mizan.data.fastSpan
import io.github.idarkdeveloper.mizan.data.fastTimes
import io.github.idarkdeveloper.mizan.data.fastsOwed
import io.github.idarkdeveloper.mizan.data.inRamadan
import io.github.idarkdeveloper.mizan.data.isFast
import io.github.idarkdeveloper.mizan.data.makeUpDays
import io.github.idarkdeveloper.mizan.data.prayerCfg
import io.github.idarkdeveloper.mizan.data.ramadan
import io.github.idarkdeveloper.mizan.data.ramadanCfg
import io.github.idarkdeveloper.mizan.data.ramadanDayNo
import io.github.idarkdeveloper.mizan.data.ramadanOn
import io.github.idarkdeveloper.mizan.data.ramadanShift
import io.github.idarkdeveloper.mizan.data.rtClock
import io.github.idarkdeveloper.mizan.data.setFast
import io.github.idarkdeveloper.mizan.data.setRamadan
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.todayKey
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/* The screens of plus.js's Ramadan and fasting: the card on Today and the "Ramadan and fasting" screen. */

private val FAST_WORD = mapOf(1 to "Fasted", 2 to "Not fasted", 3 to "Make-up fast")
private val SHIFT_CHOICES = listOf(-1 to "A day earlier", 0 to "As calculated", 1 to "A day later")

private fun dateInFull(day: String) = LocalDate.parse(day).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK))
/** "Mon 8 Feb", as the web app's fmtShort. */
private fun dayText(day: String) = LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.US))

/** "Suhoor until" and "Iftar at", side by side. */
@Composable
private fun Times(t: FastTimes) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        listOf("Suhoor until" to t.fajr, "Iftar at" to t.maghrib).forEach { (label, min) ->
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) {}) {
                Text(label, color = Garden.Muted, fontSize = 14.sp)
                Text(rtClock(min), color = Garden.Text, style = MaterialTheme.typography.headlineMedium)
            }
        }
    }
}

/**
 * Today: the fast's times on a fasting day, "Not fasting today" after you said so, or a heads-up in the two weeks
 * before Ramadan while it is not set up. Nothing otherwise. [now] places the countdown; it follows the clock.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FastCard(store: Store, content: Content, day: String, onFasting: () -> Unit, onCity: () -> Unit,
                      now: () -> LocalTime = { LocalTime.now() }, zone: ZoneId = ZoneId.systemDefault()) {
    var time by remember { mutableStateOf(now()) }
    LaunchedEffect(Unit) { while (true) { time = now(); delay(30_000) } }
    fun mark(v: Int) = store.setFast(day, if (store.fastMark(day) == v) null else v)
    val v = store.fastMark(day)
    if (store.isFast(day)) {
        val t = store.fastTimes(content, day, zone)
        val head = if (v == 3) "Make-up fast" else if (store.inRamadan(day)) "Ramadan, day ${store.ramadanDayNo(day)}" else "Fasting"
        Panel(label = "Fasting") {
            if (t == null) {
                Text(head, color = Garden.Text, fontWeight = FontWeight.Bold)
                Text("Pick your city to see when suhoor ends and iftar starts.", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(vertical = 4.dp))
                OutlinedButton(onClick = onCity, modifier = Modifier.heightIn(min = 48.dp)) { Text("Choose city") }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Ramadan and fasting", role = Role.Button, onClick = onFasting).heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Outlined.DarkMode, contentDescription = null, tint = Garden.Lilac)
                        Text(head, color = Garden.Text, style = MaterialTheme.typography.titleMedium)
                    }
                    Text(t.countdown(time.hour * 60 + time.minute), color = Garden.Muted, fontSize = 14.sp)
                }
                Times(t)
                if (v != 3) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1 to "I fasted", 2 to "I can't fast today").forEach { (n, label) ->
                        FilterChip(selected = v == n, onClick = { mark(n) }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp),
                            leadingIcon = if (v == n) ({ Icon(Icons.Outlined.Check, contentDescription = null, Modifier.size(16.dp)) }) else null)
                    }
                }
            }
        }
        return
    }
    if (v == 2) {
        Panel(label = null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Not fasting today", color = Garden.Text, fontWeight = FontWeight.Bold)
                    Text("Your day is back to normal times.", color = Garden.Muted, fontSize = 14.sp)
                }
                OutlinedButton(onClick = { mark(2) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Undo") }
            }
        }
        return
    }
    val n = ChronoUnit.DAYS.between(LocalDate.parse(day), LocalDate.parse(store.ramadan(day).start))
    if (store.ramadanCfg() == null && n in 0..14) {
        val starts = if (n == 0L) "today" else if (n == 1L) "tomorrow" else "in $n days"
        Banner(Icons.Outlined.DarkMode, "Ramadan starts $starts. Mizan can move your meals, water and workouts to suhoor and iftar.") {
            OutlinedButton(onClick = onFasting, modifier = Modifier.heightIn(min = 48.dp)) { Text("Set up") }
        }
    }
}

/** The "Ramadan and fasting" screen (the web app's #/fasting). The caller provides the scrolling page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FastingScreen(store: Store, content: Content, back: () -> Unit, today: String = todayKey(), zone: ZoneId = ZoneId.systemDefault()) {
    var city by rememberSaveable { mutableStateOf(false) }
    if (city) {
        BackHandler { city = false }
        PrayerView(store, content) { city = false }
        return
    }
    val on = store.ramadanOn(); val r = store.ramadan(today); val cfg = store.prayerCfg()?.takeIf { it.has("lat") }
    val now = today >= r.start && today <= r.end
    val start = LocalDate.parse(r.start)
    val days = (0 until r.days).map { start.plusDays(it.toLong()).toString() }
    val kept = days.count { store.fastMark(it) == 1 }

    ScreenHeader("Ramadan and fasting",
        if (now) "Day ${store.ramadanDayNo(today)} of ${r.days}. $kept ${if (kept == 1) "fast" else "fasts"} kept so far." else "Next Ramadan: ${dateInFull(r.start)}.",
        back, "Fasting")

    Panel {
        fun toggle() {
            store.setRamadan("on" to !on)
            Toasts.show(if (!on) "Ramadan mode is on" else "Ramadan mode is off")
        }
        Row(Modifier.fillMaxWidth().toggleable(value = on, role = Role.Switch) { toggle() }.semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Ramadan mode", color = Garden.Text, fontWeight = FontWeight.Bold)
                Text("Moves meals to suhoor and iftar, keeps workouts light and stops water reminders while you fast.", color = Garden.Muted, fontSize = 14.sp)
            }
            Switch(checked = on, onCheckedChange = null)
        }
        Text("${dateInFull(r.start)} to ${dateInFull(r.end)}, ${r.days} days, by the calculated calendar.", color = Garden.Text, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        Text("Your mosque decides by the moon. Move the dates if it announced something else.", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        val shift = store.ramadanShift()
        FlowRow(Modifier.padding(top = 4.dp).semantics { contentDescription = "Start of Ramadan" }, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SHIFT_CHOICES.forEach { (n, label) ->
                FilterChip(selected = shift == n, onClick = { store.setRamadan("shift" to n) }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp),
                    leadingIcon = if (shift == n) ({ Icon(Icons.Outlined.Check, contentDescription = null, Modifier.size(16.dp)) }) else null)
            }
        }
    }

    Panel {
        Text(if (now) "Today" else "First day", color = Garden.Text, style = MaterialTheme.typography.titleMedium)
        val t = cfg?.let { content.prayer.times(LocalDate.parse(if (now) today else r.start), it, zone) }
        if (t != null) {
            val times = FastTimes(t.getValue("fajr"), t.getValue("maghrib"))
            Times(times)
            Text("${cfg.str("place").ifEmpty { "Your place" }} · ${fastSpan(times.maghrib - times.fajr)} of fasting. Compare with your mosque's timetable: many stop a few minutes before Fajr.",
                color = Garden.Muted, fontSize = 14.sp)
        } else Text("Pick your city first. The times come from your prayer settings.", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        OutlinedButton(onClick = { city = true }, modifier = Modifier.padding(top = 8.dp).heightIn(min = 48.dp)) { Text(if (t != null) "Change city or method" else "Choose city") }
    }

    Panel {
        Text("Your fasts", color = Garden.Text, style = MaterialTheme.typography.titleMedium)
        Text("Tap a day: fasted, not fasted, clear.", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            days.forEachIndexed { i, k ->
                val v = store.fastMark(k)
                DayCell(i + 1, v, isToday = k == today, future = k > today, "Day ${i + 1}, ${dayText(k)}: ${FAST_WORD[v] ?: "not marked"}") {
                    store.setFast(k, if (v == null) 1 else if (v == 2) null else 2)
                }
            }
        }
    }

    val owed = store.fastsOwed(today)
    Panel {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Text("Days to make up", color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("$owed", color = Garden.Text, style = MaterialTheme.typography.headlineMedium)
        }
        Text((if (owed > 0) "Counted from the days marked not fasted." else "Nothing owed.") +
            " Fasting on another day, like a Monday or Thursday? Add it here and that day's plan moves too.", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(today to "Today", LocalDate.parse(today).plusDays(1).toString() to "Tomorrow").forEach { (k, word) ->
                if (!(now && k <= r.end)) {
                    val added = store.fastMark(k) == 3
                    OutlinedButton(onClick = {
                        store.setFast(k, if (added) null else 3)
                        Toasts.show(if (added) "Fast removed" else "Fast added. Routine follows it.")
                    }, modifier = Modifier.heightIn(min = 48.dp).semantics { selected = added }) {
                        if (added) Icon(Icons.Outlined.Check, contentDescription = null, Modifier.padding(end = 6.dp).size(16.dp))
                        Text(if (added) "Fasting ${word.lowercase()}" else "Fast ${word.lowercase()}")
                    }
                }
            }
        }
        val made = store.makeUpDays()
        if (made.isNotEmpty()) Text("Done or planned: ${made.take(6).joinToString(", ", transform = ::dayText)}" + if (made.size > 6) " and ${made.size - 6} more" else "",
            color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 8.dp))
    }
    Text("Ill, travelling, pregnant, or on medicine such as for diabetes? Ask your doctor before fasting, and break the fast if you feel faint. Your calorie goal stays the same; eat it between iftar and suhoor.",
        color = Garden.Muted, fontSize = 14.sp)
}

/** One day of the month: its number, a check when fasted, a minus when not. Today has a ring. */
@Composable
private fun DayCell(n: Int, mark: Int?, isToday: Boolean, future: Boolean, label: String, onClick: () -> Unit) {
    val ok = mark == 1 || mark == 3
    Box(
        Modifier.size(48.dp).alpha(if (future) 0.45f else 1f).clip(CircleShape).background(if (ok) Garden.Leaf else Garden.Surface2)
            .border(BorderStroke(if (isToday) 2.dp else 1.dp, if (isToday) Garden.Apricot else Garden.Border), CircleShape)
            .clickable(enabled = !future, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = label; role = Role.Button
                if (future) disabled() else onClick { onClick(); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        when {
            ok -> Icon(Icons.Outlined.Check, contentDescription = null, tint = Garden.SuccessInk)
            mark == 2 -> Icon(Icons.Outlined.Remove, contentDescription = null, tint = Garden.Text)
            else -> Text("$n", color = Garden.Text, fontSize = 15.sp)
        }
    }
}
