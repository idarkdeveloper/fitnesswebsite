package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Care
import io.github.idarkdeveloper.mizan.data.CareRoutine
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.careMask
import io.github.idarkdeveloper.mizan.data.careTimes
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.setShift
import io.github.idarkdeveloper.mizan.data.shiftForWeek
import io.github.idarkdeveloper.mizan.data.shiftOn
import io.github.idarkdeveloper.mizan.data.todayKey

private val SHIFT_CHOICES = listOf("morning" to "Early shift", "evening" to "Late shift", "off" to "Days off")
private val CARE_TABS = listOf("skin" to "Skin", "teeth" to "Teeth", "hair" to "Hair", "cleaning" to "Home", "products" to "Products")

/**
 * The Care tab: Skin, Teeth, Hair and Home routines (today's first, then the other days) and the products you own.
 * A routine opens with its steps and note; the products screens are in Stock.kt.
 */
@Composable
fun CareScreen(store: Store, content: Content) {
    val care = content.care(store)
    val day = todayKey()
    var tab by rememberSaveable { mutableStateOf("skin") }
    var inner by rememberSaveable { mutableStateOf<String?>(null) }      // null, "routine|<id>", "item|<product>" or "add"

    inner?.let { v ->
        BackHandler { inner = null }
        val back = { inner = null }
        MealPage {
            val arg = v.substringAfter('|', "")
            when {
                v == "add" -> AddProductView(store, care, back)
                v.startsWith("item|") -> if (store.stock.has(arg)) ProductView(store, care, arg, back) else inner = null
                else -> care.routine(arg)?.let { CareRoutineView(store, content, it, day, back) } ?: run { inner = null }
            }
        }
        return
    }

    val times = careTimes(store, content, day)
    val todays = times.keys.mapNotNull { care.routine(it) }
    val shift = store.shiftOn(day)?.let { content.shifts[it] }
    MealPage {
        ScreenHeader("Care", shift?.let { "${it.name} today · timed around it" } ?: "Your routines, timed around your shifts")
        CareTabs(tab) { tab = it }
        if (tab == "products") {
            ProductsPanel(store, care, onOpen = { inner = "item|$it" }, onAdd = { inner = "add" })
        } else {
            val now = todays.filter { it.timelineKind == tab }
            val other = care.ofKind(tab).filter { r -> todays.none { it.id == r.id } }.sortedBy { care.rank(it) }
            val name = CARE_TABS.first { it.first == tab }.second
            SectionTitle("Today", if (now.isEmpty()) "" else "${now.count { isDone(store, day, "care:${it.id}") }} of ${now.size} done")
            if (now.isEmpty()) EmptyNote("Nothing for ${name.lowercase()} today." + if (tab == "cleaning") " Laundry and cleaning are on the weekend." else "")
            else RowGroup(now.map { r -> { CareRow(store, content, day, r, times) { inner = "routine|${r.id}" } } })
            if (other.isNotEmpty()) {
                SectionTitle("Other days")
                RowGroup(other.map { r -> { CareRow(store, content, day, r, null) { inner = "routine|${r.id}" } } })
            }
            ThisWeek(store, day)
        }
    }
}

/** The five tabs. Longer words get more room, so "Products" stays on one line. */
@Composable
private fun CareTabs(tab: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Garden.Surface2).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        CARE_TABS.forEach { (id, name) ->
            val on = id == tab
            Text(
                name, maxLines = 1, textAlign = TextAlign.Center, fontSize = TextSize.Label, color = if (on) Garden.Ink else Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(name.length.coerceAtLeast(5).toFloat()).clip(RoundedCornerShape(13.dp)).background(if (on) Garden.Apricot else Garden.Surface2)
                    .clickable(role = Role.Tab) { onPick(id) }.semantics { selected = on }.heightIn(min = 48.dp).padding(vertical = 14.dp),
            )
        }
    }
}

/** A heading inside a Care page, with a quiet count at the end. */
@Composable
internal fun SectionTitle(title: String, end: String = "") {
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Lead, modifier = Modifier.weight(1f).semantics { heading() })
        if (end.isNotEmpty()) Text(end, color = Garden.Muted, fontSize = TextSize.Label)
    }
}

/** One routine in a list: today's can be ticked here, the others only opened. */
@Composable
private fun CareRow(store: Store, content: Content, day: String, r: CareRoutine, times: Map<String, String>?, onOpen: () -> Unit) {
    val today = times != null; val on = today && isDone(store, day, "care:${r.id}")
    Row(Modifier.fillMaxWidth().padding(start = if (today) 6.dp else 16.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (today) Box(
            Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Checkbox) { tickCare(store, content, day, r.id, if (on) 0 else r.full) }
                .semantics(mergeDescendants = true) { contentDescription = "${r.title}, ${if (on) "done" else "not done"}" },
            contentAlignment = Alignment.Center,
        ) { Tick(on) }
        Row(Modifier.weight(1f).clickable(role = Role.Button, onClick = onOpen).heightIn(min = 56.dp).padding(start = if (today) 6.dp else 0.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(r.whenText(times.orEmpty()), color = Garden.Lilac, fontFamily = Garden.Display, fontSize = TextSize.Label)
                Text(r.title, color = if (on) Garden.Muted else Garden.Text, fontSize = TextSize.Row, fontWeight = FontWeight.Bold)
                if (r.sub.isNotEmpty()) Text(r.sub, color = Garden.Muted, fontSize = TextSize.Label)
            }
            Chevron()
        }
    }
}

/** The web app's routine sheet as an inner screen: the steps as a tick list, the note, and Done / Mark as not done. */
@Composable
internal fun CareRoutineView(store: Store, content: Content, r: CareRoutine, day: String, onBack: () -> Unit) {
    val mask = store.careMask(day, r.id, r.steps.size)
    val done = isDone(store, day, "care:${r.id}")
    ScreenHeader(r.title, "${r.whenText(careTimes(store, content, day))} · ${r.sub}", onBack)
    RowGroup(r.steps.mapIndexed { i, (name, how) ->
        {
            val on = mask and (1 shl i) != 0
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Checkbox) { tickCare(store, content, day, r.id, mask xor (1 shl i)) }
                    .semantics(mergeDescendants = true) { stateDescription = if (on) "done" else "not done" }.heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Tick(on)
                Column {
                    Text(name, color = Garden.Text, fontWeight = FontWeight.Bold)
                    if (how.isNotEmpty()) Text(how, color = Garden.Muted, fontSize = TextSize.Label)
                }
            }
        }
    })
    if (r.note.isNotEmpty()) Text(r.note, color = Garden.Text, fontSize = TextSize.Note, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Garden.Surface2).padding(14.dp))
    if (done) OutlinedButton(onClick = { tickCare(store, content, day, r.id, 0); onBack() }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("Mark as not done") }
    else BigButton("Done") { tickCare(store, content, day, r.id, r.full); onBack() }
}

/** Set this week's shift without leaving the tab. */
@Composable
private fun ThisWeek(store: Store, day: String) {
    Panel {
        val monday = mondayOfDay(day)
        val shift = store.shiftForWeek(monday) ?: "off"
        Text("This week", color = Garden.Muted, fontSize = TextSize.Small)
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SHIFT_CHOICES.forEach { (id, name) ->
                val on = shift == id
                Text(
                    name, textAlign = TextAlign.Center, color = if (on) Garden.Ink else Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = TextSize.Label,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Garden.Apricot else Garden.Surface2)
                        .clickable(role = Role.RadioButton) { store.setShift(monday, id) }.semantics { selected = on }.heightIn(min = 48.dp).padding(vertical = 14.dp, horizontal = 4.dp),
                )
            }
        }
        Text("Weeks you don't set alternate morning and evening. Work days are set on the Meal tab.", color = Garden.Muted, fontSize = TextSize.Small, modifier = Modifier.padding(top = 8.dp))
    }
}
