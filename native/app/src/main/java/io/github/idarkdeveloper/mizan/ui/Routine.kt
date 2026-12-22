package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.MEAL_TIMES
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.workedOut
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.planLogged
import io.github.idarkdeveloper.mizan.data.todayKey

/** One line of the day. [key] is what it is ticked under; null means it cannot be ticked (a calendar event). */
internal data class RoutineItem(val time: String, val title: String, val sub: String, val key: String?)

/** Some care routines have a part of the day, not a clock time. This is where they sit in the day's order. */
internal fun clock(at: String): String = when (at) { "Morning" -> "07:30"; "Midday" -> "12:30"; "Afternoon" -> "15:30"; "Evening" -> "20:00"; "Bedtime" -> "23:30"; else -> at }

/** The log key a tick is saved under. Care ticks use "care:<id>" like the web app (so imported ticks show); the rest use "rt:<key>". */
internal fun tickKey(key: String): String = if (key.startsWith("care:")) key else "rt:$key"

/** The day in order: wake up, the planned meals, your calendar events, your own habits, wind down. */
internal fun routine(store: Store, content: Content, day: String): List<RoutineItem> {
    val items = mutableListOf(RoutineItem("07:00", "Wake up", "A big glass of water, open the curtains", "wake"))
    content.meals(day, store).forEach { m -> items += RoutineItem(m.at ?: MEAL_TIMES[m.slot] ?: "12:00", m.slot, "${m.title} · ${m.kcal} kcal" + (if (m.note.isEmpty()) "" else " · ${m.note}") + (if (m.pack) " · lunchbox" else ""), "meal:${m.slot}") }
    val training = content.training(store)
    if (training.session(day).isNotEmpty()) items += RoutineItem("18:00", "Workout", training.session(day).joinToString(", ") { it.name }, "workout")
    content.care(store).forDay(day).forEach { c -> items += RoutineItem(c.at, c.title, c.sub, "care:${c.id}") }
    store.lifeList("ev:").filter { it.second.str("day") == day }.forEach { (_, e) -> items += RoutineItem(e.str("start"), e.str("title"), "Until ${e.str("end")} · from your calendar", null) }
    store.lifeList("hab:").forEachIndexed { i, (id, h) -> items += RoutineItem(h.str("at").ifEmpty { "%02d:%02d".format(10 + i / 3, (i % 3) * 20) }, h.str("name"), "Your habit", "hab:$id") }
    items += RoutineItem("22:30", "Wind down", "Screens off, lights low", "wind")
    return items.sortedBy { clock(it.time).let { t -> if (t < "02:00") "24$t" else t } }
}

internal fun isDone(store: Store, day: String, key: String) = store.get(day, tickKey(key)) == 1f || (key == "workout" && store.workedOut(day)) ||
    (key.startsWith("meal:") && store.planLogged(day, key.removePrefix("meal:")))

/** How much of the day is ticked: (done, total). */
internal fun myDay(store: Store, content: Content, day: String): Pair<Int, Int> =
    routine(store, content, day).filter { it.key != null }.let { list -> list.count { isDone(store, day, it.key!!) } to list.size }

@Composable
fun RoutineScreen(store: Store, content: Content) {
    val day = todayKey()
    val items = routine(store, content, day)
    val (done, total) = myDay(store, content, day)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        ScreenHeader("Your day", "${longDate(day)}. $done of $total done.")
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("My day", style = MaterialTheme.typography.titleMedium, color = Garden.Text, modifier = Modifier.weight(1f))
                Text("${if (total == 0) 0 else done * 100 / total}%", style = MaterialTheme.typography.headlineSmall, color = Garden.Apricot)
            }
            Column(Modifier.padding(top = 10.dp)) { Bar(if (total == 0) 0f else done / total.toFloat(), Garden.Apricot) }
        }
        RowGroup(items.map { item ->
            val on = item.key != null && isDone(store, day, item.key);
            {
                ListRow(
                    item.title, item.sub, done = on,
                    onClick = item.key?.let { k -> { if (k.startsWith("meal:")) toggleMeal(store, content, day, k.removePrefix("meal:")) else store.set(day, tickKey(k), if (on) null else 1f) } },
                    leading = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(item.time, color = Garden.Lilac, fontFamily = FontFamily.Serif, fontSize = 16.sp, modifier = Modifier.width(48.dp))
                            if (item.key != null) Tick(on)
                        }
                    },
                )
            }
        })
    }
}
