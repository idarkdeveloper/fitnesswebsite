package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Care
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.careSet
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.setShift
import io.github.idarkdeveloper.mizan.data.shiftForWeek
import io.github.idarkdeveloper.mizan.data.todayKey

private val SHIFT_CHOICES = listOf("morning" to "Morning shift", "evening" to "Evening shift", "off" to "Days off")

/** The Care tab: today's skin, teeth, hair and home routines for your shift, each with its steps and products. */
@Composable
fun CareScreen(store: Store, care: Care) {
    val day = todayKey()
    val routines = care.forDay(day)
    val done = routines.count { isDone(store, day, "care:${it.id}") }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Care", "$done of ${routines.size} routines done today.")
        Box { Bar(if (routines.isEmpty()) 0f else done / routines.size.toFloat(), Garden.Lilac) }
        Panel {
            val monday = mondayOfDay(day)
            val shift = store.shiftForWeek(monday) ?: "off"
            Text("This week", color = Garden.Muted, fontSize = 13.sp)
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                SHIFT_CHOICES.forEach { (id, name) ->
                    val on = shift == id
                    Text(
                        name, textAlign = TextAlign.Center, color = if (on) Garden.Ink else Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, fontSize = 14.sp,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Garden.Apricot else Garden.Surface2)
                            .clickable(role = Role.RadioButton) { store.setShift(monday, id) }.semantics { selected = on }.heightIn(min = 48.dp).padding(vertical = 14.dp, horizontal = 4.dp),
                    )
                }
            }
            Text("Weeks you don't set alternate morning and evening. Work days are set on the Meal tab.", color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
        }
        routines.forEach { r ->
            val on = isDone(store, day, "care:${r.id}")
            Panel {
                // Ticking the routine ticks all its steps, as on the web.
                Row(
                    Modifier.clickable(role = Role.Checkbox) { store.careSet(day, r.id, if (on) 0 else (1 shl r.steps.size) - 1, r.steps.size) }.semantics(mergeDescendants = true) { contentDescription = "${r.title}, ${if (on) "done" else "not done"}" }.heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Tick(on)
                    Column(Modifier.weight(1f)) {
                        Text(r.title, style = MaterialTheme.typography.titleMedium, color = if (on) Garden.Muted else Garden.Text)
                        if (r.sub.isNotEmpty()) Text(r.sub, color = Garden.Muted, fontSize = 14.sp)
                    }
                    Text(r.at, color = Garden.Lilac, fontFamily = FontFamily.Serif, fontSize = 16.sp)
                }
                r.steps.forEachIndexed { i, (name, how) ->
                    Text("${i + 1}. $name", color = Garden.Text, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 10.dp))
                    if (how.isNotEmpty()) Text(how, color = Garden.Muted, fontSize = 14.sp)
                }
                if (r.products.isNotEmpty()) Text("You use: ${r.products.joinToString(", ")}", color = Garden.Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 10.dp))
            }
        }
    }
}
