package io.github.idarkdeveloper.mizan.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.with
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
private fun MealPage(content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
}

/** The Meal tab: the week's plan day by day, each meal's recipes, and the grocery list for the week. */
@Composable
fun MealsScreen(store: Store, content: Content) {
    val today = todayKey()
    var day by rememberSaveable { mutableStateOf(today) }
    var inner by rememberSaveable { mutableStateOf<String?>(null) }     // null, "grocery" or a meal slot
    BackHandler(enabled = inner != null) { inner = null }
    val meals = content.meals(day)

    when (val v = inner) {
        "grocery" -> GroceryScreen(store, content, day) { inner = null }
        null -> MealPage {
            val eaten = meals.filter { isDone(store, day, "meal:${it.slot}") }
            ScreenHeader("Meals", if (meals.isEmpty()) "No plan for this week yet." else "${eaten.sumOf { it.kcal }} of ${meals.sumOf { it.kcal }} kcal eaten · ${eaten.sumOf { it.protein }} g protein")
            val monday = LocalDate.parse(content.mondayOf(day))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (0..6).forEach { i ->
                    val d = monday.plusDays(i.toLong()); val k = d.toString(); val on = k == day
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) Garden.Apricot else Garden.Surface)
                            .clickable(role = Role.Tab) { day = k }.semantics { selected = on; contentDescription = d.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK) + " " + d.dayOfMonth }
                            .heightIn(min = 56.dp).padding(vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(d.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.UK), color = if (on) Garden.Ink else Garden.Muted, fontSize = 13.sp)
                        Text(d.dayOfMonth.toString(), color = if (on) Garden.Ink else Garden.Text, fontWeight = if (k == today) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
            if (meals.isEmpty()) EmptyNote("The meal plan does not cover this week. Update the app to get new weeks.")
            else {
                Box { Bar(if (meals.isEmpty()) 0f else eaten.size / meals.size.toFloat(), Garden.Leaf) }
                RowGroup(meals.map { m ->
                    val on = isDone(store, day, "meal:${m.slot}");
                    {
                        ListRow(m.slot, m.title, done = on, onClick = { inner = m.slot },
                            leading = { Box(Modifier.clickable(role = Role.Checkbox) { store.set(day, "rt:meal:${m.slot}", if (on) null else 1f) }.semantics { contentDescription = if (on) "Mark ${m.slot} not eaten" else "Mark ${m.slot} eaten" }.padding(8.dp)) { Tick(on) } },
                        ) { Text("${m.kcal} kcal", color = Garden.Muted, fontSize = 14.sp); Chevron() }
                    }
                })
                OutlinedButton(onClick = { inner = "grocery" }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Grocery list for this week") }
            }
        }
        else -> meals.firstOrNull { it.slot == v }?.let { m ->
            MealPage {
                ScreenHeader(m.slot, "${m.kcal} kcal · ${m.protein} g protein") { inner = null }
                m.dishes.forEach { (dish, portions) ->
                    Panel {
                        Text(dish.name, style = MaterialTheme.typography.headlineSmall, color = Garden.Text)
                        Text(listOfNotNull(dish.serving.takeIf { it.isNotEmpty() }, "${dish.kcal} kcal", "${dish.protein} g protein", dish.time?.let { "$it min" }).joinToString(" · "), color = Garden.Muted, fontSize = 14.sp)
                        if (dish.ing.isNotEmpty()) {
                            Text("You need", color = Garden.Lilac, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                            dish.ing.forEach { (id, amt) -> content.ingredients[id]?.let { Text("${content.amount(it, amt * portions)}  ${it.name}", color = Garden.Text) } }
                            if (dish.spices.isNotEmpty()) Text("Spices: ${dish.spices}", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
                        }
                        if (dish.steps.isNotEmpty()) {
                            Text("How to make it", color = Garden.Lilac, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 12.dp))
                            dish.steps.forEachIndexed { i, s -> Text("${i + 1}. ${content.step(dish, s, portions)}", color = Garden.Text, modifier = Modifier.padding(top = 6.dp)) }
                        }
                        if (dish.tip.isNotEmpty()) Text("Tip: ${dish.tip}", color = Garden.Muted, fontSize = 14.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
        } ?: run { inner = null }
    }
}

@Composable
private fun GroceryScreen(store: Store, content: Content, day: String, back: () -> Unit) {
    val monday = content.mondayOf(day)
    val got = store.life("gro:$monday") ?: JSONObject()
    val list = content.grocery(day)
    val all = list.sumOf { it.second.size }; val have = list.sumOf { s -> s.second.count { got.optBoolean(it.first.id) } }
    MealPage {
        ScreenHeader("Grocery list", "Week of ${shortDate(monday)}. $have of $all in the basket.", back)
        Box { Bar(if (all == 0) 0f else have / all.toFloat(), Garden.Leaf) }
        list.forEach { (section, items) ->
            GroupLabel(section)
            RowGroup(items.map { (ing, amt) ->
                val on = got.optBoolean(ing.id);
                { ListRow(ing.name, content.amount(ing, amt), done = on, onClick = { store.lifePut("gro:$monday", got.with(ing.id to if (on) null else true)) }, leading = { Tick(on) }) }
            })
        }
        if (content.pantryNote.isNotEmpty()) Text(content.pantryNote, color = Garden.Muted, fontSize = 14.sp)
    }
}

@Suppress("unused") private val keepColor = Color.Unspecified
