package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.setShift
import io.github.idarkdeveloper.mizan.data.shiftDays
import io.github.idarkdeveloper.mizan.data.shiftForWeek
import io.github.idarkdeveloper.mizan.data.toggleShiftDay

private val DAY_NAMES = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")

/** "Mon–Fri", "Mon, Wed, Fri" or "Every day". [days] are counted from 0 = Sunday. */
internal fun daysText(days: List<Int>): String {
    val order = listOf(1, 2, 3, 4, 5, 6, 0).filter { it in days }
    if (order.size == 7) return "Every day"
    if (order.isEmpty()) return "No work days"
    val idx = order.map { (it + 6) % 7 }
    val run = idx.indices.all { it == 0 || idx[it] == idx[it - 1] + 1 }
    return if (run && order.size > 2) "${DAY_NAMES[order.first()]}–${DAY_NAMES[order.last()]}" else order.joinToString(", ") { DAY_NAMES[it] }
}

/** The shift of one week, and the work days. */
@Composable
internal fun ShiftView(store: Store, content: Content, monday: String, back: () -> Unit) {
    val set = store.hp().optString("shift|$monday")
    val current = set.ifEmpty { store.shiftForWeek(monday) ?: "off" }
    val days = store.shiftDays()
    ScreenHeader("Shift · week of ${shortDate(monday)}", "Times include travel. Meals keep the same food; they get times that fit the shift and the ones you eat at work are marked \"lunchbox\".", back)
    val notes = mapOf(
        "morning" to "Break 09:30–10:00. Breakfast 03:30 at home · lunch in the break · snack 16:45 and dinner 18:30 at home",
        "evening" to "Break 18:30–19:00. Breakfast 09:30 and lunch 12:15 at home · dinner in the break · snack on the way home",
        "off" to "Holiday or a week off: meals at the usual times",
    )
    RowGroup(listOf("morning", "evening", "off").map { id ->
        val on = current == id
        val title = content.shifts[id]?.let { "${it.name}, ${it.hours}" } ?: "No shift";
        { ListRow(title, notes.getValue(id), onClick = { store.setShift(monday, id) }, leading = { Tick(on) }) }
    })
    if (set.isEmpty() && current != "off") Text("Not set for this week: it follows the rotation (the opposite of the week before).", color = Garden.Muted, fontSize = 14.sp)
    GroupLabel("Work days")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        listOf(1, 2, 3, 4, 5, 6, 0).forEach { d ->
            val on = d in days
            Text(
                DAY_NAMES[d].take(2), textAlign = TextAlign.Center, color = if (on) Garden.Ink else Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Garden.Apricot else Garden.Surface)
                    .clickable(role = Role.Checkbox) { store.toggleShiftDay(d) }.semantics { selected = on; contentDescription = DAY_NAMES[d] }.heightIn(min = 48.dp).padding(vertical = 14.dp),
            )
        }
    }
    Text("Days off use the normal plan. Work days apply to every shift week.", color = Garden.Muted, fontSize = 14.sp)
}
