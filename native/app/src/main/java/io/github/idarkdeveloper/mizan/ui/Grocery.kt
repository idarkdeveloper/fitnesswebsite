package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Ingredient
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.with
import org.json.JSONObject

/** The Grocery tab: what one week needs, ticked off as you buy it. Ticks are kept in the planner map under "gro:<monday>". */
@Composable
internal fun GroceryList(store: Store, content: Content, monday: String, next: Boolean, list: List<Pair<String, List<Pair<Ingredient, Double>>>>) {
    val got = store.life("gro:$monday") ?: JSONObject()
    val all = list.sumOf { it.second.size }; val have = list.sumOf { s -> s.second.count { got.optBoolean(it.first.id) } }
    Panel {
        Text("${if (next) "Next week" else "This week"}, one person", color = Garden.Text, fontSize = 17.sp)
        Text("$have of $all in the basket. Amounts are suggestions. Tap an item to tick it off.", color = Garden.Muted, fontSize = 14.sp)
        Box { Bar(if (all == 0) 0f else have / all.toFloat(), Garden.Leaf) }
        if (have > 0) TextButton(onClick = { store.lifePut("gro:$monday", null) }) { Text("Clear") }
    }
    list.forEach { (section, items) ->
        GroupLabel("$section · ${items.count { got.optBoolean(it.first.id) }} / ${items.size}")
        RowGroup(items.map { (ing, amt) ->
            val on = got.optBoolean(ing.id);
            { ListRow(ing.name, content.amount(ing, amt), done = on, onClick = { store.lifePut("gro:$monday", got.with(ing.id to if (on) null else true)) }, leading = { Tick(on) }) }
        })
    }
    if (content.pantryNote.isNotEmpty()) Text(content.pantryNote, color = Garden.Muted, fontSize = 14.sp)
}
