package io.github.idarkdeveloper.mizan.ui

import androidx.compose.ui.semantics.heading
import android.Manifest
import android.app.NotificationManager
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.MADE_UP
import io.github.idarkdeveloper.mizan.data.MISSED
import io.github.idarkdeveloper.mizan.data.PRAYED
import io.github.idarkdeveloper.mizan.data.PRAYERS
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.nextPrayer
import io.github.idarkdeveloper.mizan.data.prayedTheRest
import io.github.idarkdeveloper.mizan.data.prayerCfg
import io.github.idarkdeveloper.mizan.data.prayerCount
import io.github.idarkdeveloper.mizan.data.prayerKept
import io.github.idarkdeveloper.mizan.data.prayerMark
import io.github.idarkdeveloper.mizan.data.prayerName
import io.github.idarkdeveloper.mizan.data.prayerStreak
import io.github.idarkdeveloper.mizan.data.prayerTimes
import io.github.idarkdeveloper.mizan.data.prayersOwed
import io.github.idarkdeveloper.mizan.data.rtClock
import io.github.idarkdeveloper.mizan.data.setPrayerMark
import io.github.idarkdeveloper.mizan.data.tapPrayer
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.tracksPrayers
import io.github.idarkdeveloper.mizan.data.webShort
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/* The daily prayer tracker (plus.js "Daily prayers"): the card on Today and the "Daily prayers" screen. */

private fun days(n: Int) = "$n full ${if (n == 1) "day" else "days"}"

/** Today: the five prayers to tick, once prayer times are set up or you have marked one this week. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrayerCard(store: Store, content: Content, day: String, onOpen: () -> Unit,
                        now: () -> LocalTime = { LocalTime.now() }, zone: ZoneId = ZoneId.systemDefault()) {
    if (!store.tracksPrayers(day)) return
    var time by remember { mutableStateOf(now()) }
    LaunchedEffect(Unit) { while (true) { time = now(); delay(30_000) } }
    val t = store.prayerTimes(content, day, zone)
    Panel(label = "Prayers") {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(onClickLabel = "Daily prayers", role = Role.Button, onClick = onOpen).heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Sym.Prayer, contentDescription = null, tint = Garden.Lilac)
                Text("Prayers", color = Garden.Text, style = MaterialTheme.typography.titleMedium)
            }
            Text(store.nextPrayer(content, day, time.hour * 60 + time.minute, zone), color = Garden.Muted, fontSize = TextSize.Label)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            PRAYERS.forEach { p ->
                val v = store.prayerMark(day, p); val on = prayerKept(v); val name = prayerName(content, day, p); val at = t?.let { rtClock(it.getValue(p) % 1440) }
                val tap = { if (!on) Feel.done(); store.tapPrayer(day, p, PRAYED) }
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = tap).clearAndSetSemantics {
                        contentDescription = name + (at?.let { ", $it" } ?: "") + if (on) ": prayed, tap to undo" else if (v == MISSED) ": missed, tap to mark prayed" else ": mark prayed"
                        role = Role.Button; selected = on; onClick { tap(); true }
                    }.padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Box(Modifier.popOnChange(on, on).size(40.dp).clip(CircleShape).background(if (on) Garden.Leaf else Color.Transparent)
                        .border(2.dp, if (on) Garden.Leaf else Garden.Muted, CircleShape), contentAlignment = Alignment.Center) {
                        if (on) Icon(Sym.Check, contentDescription = null, tint = Garden.SuccessInk)
                        else if (v == MISSED) Icon(Sym.Minus, contentDescription = null, tint = Garden.Text)
                    }
                    BasicText(name, style = LocalTextStyle.current.copy(color = Garden.Text, fontWeight = FontWeight.Bold, lineHeight = 16.sp), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(7.sp, 12.sp, 0.5.sp))
                    if (at != null) Text(at, color = Garden.Muted, fontSize = TextSize.Tiny, lineHeight = 16.sp, maxLines = 1)
                }
            }
        }
    }
}

/** The "Daily prayers" screen (the web app's #/prayers). The caller provides the scrolling page. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrayersScreen(store: Store, content: Content, back: () -> Unit, today: String = todayKey(), zone: ZoneId = ZoneId.systemDefault()) {
    var city by rememberSaveable { mutableStateOf(false) }
    if (city) {
        BackHandler { city = false }
        PrayerView(store, content) { city = false }
        return
    }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var month by rememberSaveable { mutableIntStateOf(0) }            // months back from this one
    val day = picked ?: today
    val t = store.prayerTimes(content, day, zone)
    val run = store.prayerStreak(today)

    ScreenHeader("Daily prayers",
        "${store.prayerCount(today)} of 5 today. " + if (run > 0) "${days(run)} in a row." else "Mark all five to start a run of full days.", back, "Prayers")

    Panel {
        Text(if (day == today) "Today" else LocalDate.parse(day).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)), color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() })
        PRAYERS.forEach { p ->
            val v = store.prayerMark(day, p); val name = prayerName(content, day, p)
            Line(name, t?.let { rtClock(it.getValue(p) % 1440) }) {
                listOf(PRAYED to if (v == MADE_UP) "Made up" else "Prayed", MISSED to "Missed").forEach { (mark, label) ->
                    val on = if (mark == PRAYED) prayerKept(v) else v == MISSED
                    FilterChip(selected = on, onClick = { if (mark == PRAYED && !on) Feel.done(); store.tapPrayer(day, p, mark) }, label = { Text(label) },
                        // Prayed is filled; Missed stays an outline, so the two never look alike.
                        colors = if (mark == MISSED) FilterChipDefaults.filterChipColors(selectedContainerColor = Color.Transparent, selectedLabelColor = Garden.Text)
                            else FilterChipDefaults.filterChipColors(selectedContainerColor = Garden.Leaf, selectedLabelColor = Garden.SuccessInk),
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = on, selectedBorderColor = if (mark == MISSED) Garden.Text else Color.Transparent, selectedBorderWidth = 1.5.dp),
                        modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "$name: ${label.lowercase()}" })
                }
            }
        }
        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (day < today && PRAYERS.any { store.prayerMark(day, it) == null }) Quiet("Mark the rest prayed") { store.prayedTheRest(day) }
            if (day != today) Quiet("Back to today") { picked = null; month = 0 }
            Quiet(if (t != null) "Change city or method" else "Choose city for the times") { city = true }
        }
    }

    PrayerAlerts(store) { city = true }

    Panel {
        val first = LocalDate.parse(today).withDayOfMonth(1).plusMonths(month.toLong())
        val all = (0 until first.lengthOfMonth()).map { first.plusDays(it.toLong()).toString() }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month-- }, modifier = Modifier.size(48.dp)) { Icon(Sym.Back, "Month before", tint = Garden.Text) }
            Text(first.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)), color = Garden.Text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() }.weight(1f))
            IconButton(onClick = { month++ }, enabled = month < 0, modifier = Modifier.size(48.dp)) { Icon(Sym.Next, "Month after", tint = if (month < 0) Garden.Text else Garden.Border) }
        }
        Text("${days(all.count { store.prayerCount(it) == 5 })}. Tap a day to change it.", color = Garden.Muted, fontSize = TextSize.Label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
        Row(Modifier.clearAndSetSemantics { }) { listOf("M", "T", "W", "T", "F", "S", "S").forEach { Text(it, color = Garden.Muted, fontSize = TextSize.Tiny, textAlign = TextAlign.Center, modifier = Modifier.weight(1f)) } }
        // Monday first, with empty places before the 1st and after the last day
        (List<String?>(first.dayOfWeek.value - 1) { null } + all).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (week + List(7 - week.size) { null }).forEach { k ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { if (k != null) MonthDay(store, k, k == day, k > today) { picked = k } }
                }
            }
        }
    }

    val owed = store.prayersOwed(); val total = owed.values.sumOf { it.size }
    Panel {
        Row(Modifier.semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically) {
            Text("Prayers to make up", color = Garden.Text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { heading() }.weight(1f))
            Text("$total", color = Garden.Text, style = MaterialTheme.typography.headlineMedium)
        }
        Text((if (total > 0) "Counted from the prayers marked missed, oldest first." else "Nothing owed.") + " A prayer you leave unmarked is not counted.",
            color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 4.dp))
        content.prayer.names.forEach { (p, name) ->
            val missed = owed[p].orEmpty()
            if (missed.isNotEmpty()) Line(name, "${missed.size} to make up") {
                OutlinedButton(onClick = { store.setPrayerMark(missed.first(), p, MADE_UP); Toasts.show("$name of ${webShort(missed.first())} made up") },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "I made up one $name" }) { Text("Made one up") }
            }
        }
    }
}

/** The switch for a notification at each prayer time, and what Android still needs for it. */
@Composable
private fun PrayerAlerts(store: Store, onCity: () -> Unit) {
    val context = LocalContext.current
    var look by remember { mutableIntStateOf(0) }                    // look again after the question and on coming back from Android's settings
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { look++ }
    LifecycleResumeEffect(Unit) { look++; onPauseOrDispose { } }
    val allowed = remember(look) { context.getSystemService(NotificationManager::class.java).areNotificationsEnabled() }
    val exact = remember(look) { Reminders.exactAllowed(context) }
    val on = store.prayerAlerts; val placed = store.prayerCfg()?.has("lat") == true
    // also when the city or method was just changed
    LaunchedEffect(on, store.prayerCfg()?.toString()) { Reminders.schedule(context, store) }
    fun turn(to: Boolean) {
        store.changePrayerAlerts(to)
        if (!to) { Reminders.clearPrayer(context); return }
        if (Build.VERSION.SDK_INT >= 33 && !allowed) ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        if (!placed) onCity()
    }
    Panel {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Switch, onValueChange = ::turn), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Prayer time notifications", color = Garden.Text, style = MaterialTheme.typography.titleMedium)
                Text(when {
                    !on -> "Get a notification when each prayer begins."
                    !placed -> "Choose your city first, so Mizan knows the times."
                    !allowed -> "Notifications are turned off for Mizan."
                    !exact -> "On. Android may deliver them a few minutes late."
                    else -> "On, at the start of each prayer. Not for one you have already marked as prayed."
                }, color = Garden.Muted, fontSize = TextSize.Label)
            }
            Switch(checked = on, onCheckedChange = null)
        }
        if (on && !placed) Quiet("Choose city", onCity)
        else if (on && !allowed) Quiet("Allow notifications") {
            runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
        } else if (on && !exact) Quiet("Deliver on time") { Reminders.askExact(context) }
    }
}

@Composable
private fun Quiet(text: String, onClick: () -> Unit) = OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(text) }

/** A prayer with a small line below it, and what you can do on the right (below it when the text is large). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Line(name: String, sub: String?, actions: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.semantics(mergeDescendants = true) {}) {
            Text(name, color = Garden.Text, fontWeight = FontWeight.Bold)
            if (sub != null) Text(sub, color = Garden.Muted, fontSize = TextSize.Label)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { actions() }
    }
    HorizontalDivider(color = Garden.Border)
}

/** A day of the month: a check when all five are done, otherwise its number and "3/5" once something is marked. */
@Composable
private fun MonthDay(store: Store, day: String, picked: Boolean, future: Boolean, onClick: () -> Unit) {
    val n = store.prayerCount(day); val missed = PRAYERS.count { store.prayerMark(day, it) == MISSED }; val full = n == 5
    val shape = RoundedCornerShape(12.dp)
    Column(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).alpha(if (future) 0.45f else 1f).clip(shape).background(if (full) Garden.Leaf else Garden.Surface2)
            .border(BorderStroke(if (picked) 2.dp else 1.dp, if (picked) Garden.Apricot else Garden.Border), shape)
            .clickable(enabled = !future, role = Role.Button, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = "${webShort(day)}: " + if (n + missed == 0) "not marked" else "$n of 5 prayed" + if (missed > 0) ", $missed missed" else ""
                role = Role.Button; selected = picked
                if (future) disabled() else onClick { onClick(); true }
            },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        if (full) Icon(Sym.Check, contentDescription = null, tint = Garden.SuccessInk)
        else {
            Text("${LocalDate.parse(day).dayOfMonth}", color = Garden.Text, fontSize = TextSize.Note, lineHeight = 18.sp)
            if (n + missed > 0) Text("$n/5", color = Garden.Muted, fontSize = TextSize.Tiny, lineHeight = 14.sp)
        }
    }
}
