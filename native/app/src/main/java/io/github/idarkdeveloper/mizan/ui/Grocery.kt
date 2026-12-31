package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.GroceryItem
import io.github.idarkdeveloper.mizan.data.GroceryWeek
import io.github.idarkdeveloper.mizan.data.shops
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.clearGrocery
import io.github.idarkdeveloper.mizan.data.fmtAmt
import io.github.idarkdeveloper.mizan.data.fmtQty
import io.github.idarkdeveloper.mizan.data.groceryRecord
import io.github.idarkdeveloper.mizan.data.groceryStatus
import io.github.idarkdeveloper.mizan.data.ingShort
import io.github.idarkdeveloper.mizan.data.keeps
import io.github.idarkdeveloper.mizan.data.otherPreview
import io.github.idarkdeveloper.mizan.data.plainNumber
import io.github.idarkdeveloper.mizan.data.roundQty
import io.github.idarkdeveloper.mizan.data.saveGrocery
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.subsFor
import io.github.idarkdeveloper.mizan.data.swapAmount
import io.github.idarkdeveloper.mizan.data.swapPreview
import io.github.idarkdeveloper.mizan.data.tickGrocery
import io.github.idarkdeveloper.mizan.data.untickedFor
import org.json.JSONObject
import java.time.LocalDate

/** The Grocery tab: what one week needs, by shop section, ticked off as you buy it. A row's name opens [onItem]. */
@Composable
internal fun GroceryList(store: Store, content: Content, monday: String, next: Boolean, week: GroceryWeek, onItem: (String, Double) -> Unit) {
    val all = week.items
    fun done(it: GroceryItem) = it.covered || store.groceryRecord(monday, it.id) != null
    val ticked = all.count { done(it) }
    val subs = content.subsFor(store, monday)
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Ring(if (all.isEmpty()) 0f else ticked / all.size.toFloat(), "$ticked/${all.size}")
            Column(Modifier.weight(1f)) {
                Text("${if (next) "Next week" else "This week"}, one person", color = Garden.Text, fontSize = TextSize.Row, fontWeight = FontWeight.Bold)
                Text("Amounts are suggestions${if (week.withTopUps) ", with your daily top-ups" else ""}. Tick what you buy or already have. Tap a name to note a swap.", color = Garden.Muted, fontSize = TextSize.Label)
            }
        }
        if (ticked > 0) TextButton(onClick = { store.clearGrocery(monday) }) { Text("Clear") }
    }
    store.shops.advice(LocalDate.now()).takeIf { it.isNotEmpty() }?.let { Panel { Text(it, color = Garden.Text) } }
    val left = remember(store.grocery.toString(), monday) { content.untickedFor(store, monday).size }
    if (left > 0) Panel { Text("$left not ticked. ${if (left == 1) "It counts" else "They count"} as not bought, so your meals use other food where they can.", color = Garden.Text) }
    week.sections.forEach { (section, items) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
            Box(Modifier.weight(1f)) { GroupLabel(section) }
            Text("${items.count { done(it) }} / ${items.size}", color = Garden.Muted, fontSize = TextSize.Small)
        }
        RowGroup(items.map { item -> { GroceryRow(store, content, monday, item, subs, onItem) } })
    }
    if (content.pantryNote.isNotEmpty()) Text(content.pantryNote, color = Garden.Muted, fontSize = TextSize.Label)
}

@Composable
private fun GroceryRow(store: Store, content: Content, monday: String, item: GroceryItem, subs: Map<String, String>?, onItem: (String, Double) -> Unit) {
    val v = store.groceryRecord(monday, item.id)
    val done = v != null || item.covered
    var status = content.groceryStatus(store, item.id, monday)
    val swapped = subs?.get(item.id)
    if (v is JSONObject && v.optDouble("b") == 0.0 && v.str("sub").isEmpty() && swapped != null) status += " · meals use ${content.ingShort(swapped).lowercase()} instead"
    val had = if (item.have > 0) "${if (item.covered) "Already have it: " else ""}${content.fmtAmt(item.id, item.have)} left from earlier weeks" else ""
    val locked = item.covered && v == null
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clickable(enabled = !locked) { store.tickGrocery(monday, item.id, v == null) }.semantics {
                role = Role.Checkbox; toggleableState = ToggleableState(done); contentDescription = if (locked) "Already have ${item.name}" else "Bought ${item.name}"
                if (locked) disabled()
            },
            contentAlignment = Alignment.Center,
        ) { Tick(done) }
        Column(
            Modifier.weight(1f).clickable(onClickLabel = "Note what you bought", role = Role.Button) { onItem(item.id, item.need) }
                .heightIn(min = 56.dp).padding(horizontal = 8.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text(item.name, color = if (done) Garden.Muted else Garden.Text, fontSize = TextSize.Body, textDecoration = if (done) TextDecoration.LineThrough else null)
            if (had.isNotEmpty()) Text(had, color = Garden.Lilac, fontSize = TextSize.Small)
            if (status.isNotEmpty()) Text(status, color = if (v is JSONObject && v.str("sub").isNotEmpty()) Garden.Lilac else Garden.Muted, fontSize = TextSize.Small)
        }
        Column(horizontalAlignment = Alignment.End, modifier = Modifier.heightIn(min = 24.dp)) {
            Text(item.qty, color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Note)
            if (item.packs.isNotEmpty()) Text(item.packs, color = Garden.Muted, fontSize = TextSize.Tiny, textAlign = TextAlign.End)
        }
    }
}

private fun typed(v: Any?): String = (v as? Number)?.let { plainNumber(it.toDouble()) }.orEmpty()
private fun unitWord(unit: String, ing: String) = when (unit) { "pc" -> if (ing == "eggs") "eggs" else if (ing == "bread") "slices" else "pieces"; "tin" -> "tins"; else -> unit }

/** One grocery item: what you bought, or what you bought instead (that week's meals then switch to it). */
@Composable
internal fun GroceryItemView(store: Store, content: Content, monday: String, ing: String, need: Double, back: () -> Unit) {
    val item = content.ingredient(ing) ?: run { back(); return }
    val v = store.groceryRecord(monday, ing)
    val rec = v as? JSONObject ?: if (v != null) JSONObject().put("b", need) else JSONObject()
    var amount by rememberSaveable { mutableStateOf(typed(rec.opt("b"))) }
    var sub by rememberSaveable { mutableStateOf(rec.str("sub").ifEmpty { null }) }
    var error by remember { mutableStateOf("") }
    val (qty, packs) = if (need > 0) content.fmtQty(ing, need) else "Already have it" to ""

    ScreenHeader(content.ingShort(ing), "${item.name} · ${item.section}", back)
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Suggested for the week", color = Garden.Text, modifier = Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.End) {
                Text(qty, color = Garden.Text, fontWeight = FontWeight.Bold)
                if (packs.isNotEmpty()) Text(packs, color = Garden.Muted, fontSize = TextSize.Small)
            }
        }
    }
    Input(amount, "What you bought (${unitWord(item.unit, ing)})", true) { amount = it }
    Text(if (content.keeps(ing)) "Bought more than this? What you don't use this week comes off next week's list." else "Fresh food: anything extra isn't carried to next week's list.", color = Garden.Muted, fontSize = TextSize.Label)
    Chips {
        Chip("As suggested") { amount = plainNumber(need) }
        Chip("Not available") { amount = "0" }
        item.pack?.takeIf { item.unit != "pc" }?.let { (size, label) ->
            val n = maxOf(1L, Math.round(need / size))
            Chip("$n × $label") { amount = plainNumber(size * n) }
        }
    }
    Text("Bought something else instead?", color = Garden.Lilac, fontWeight = FontWeight.Bold)
    Text("Pick it and that week's meals switch to it.", color = Garden.Muted, fontSize = TextSize.Label)
    Chips {
        (content.planner.altsFor(ing) + "other").forEach { a ->
            Chip(if (a == "other") "Other…" else content.ingShort(a), sub == a, Role.RadioButton) { sub = if (sub == a) null else a }
        }
    }

    // What you type for the stand-in: kept per chosen chip, starting from what is saved or a matching amount.
    val s = sub
    val saved = rec.takeIf { s != null && it.str("sub") == s }
    val standInUnit = if (s == null || s == "other") item.unit else content.ingredient(s)?.unit ?: item.unit
    var subAmount by rememberSaveable(s) { mutableStateOf(typed(saved?.opt("sb")).ifEmpty { if (s == null) "" else if (s == "other") plainNumber(need) else plainNumber(content.roundQty(s, content.swapAmount(ing, s, need))) }) }
    var name by rememberSaveable(s) { mutableStateOf(saved?.str("cn").orEmpty()) }
    var kcal by rememberSaveable(s) { mutableStateOf(typed(saved?.opt("ck"))) }
    var protein by rememberSaveable(s) { mutableStateOf(typed(saved?.opt("cp"))) }
    fun meals(list: List<String>) = "Your meals that week:\n" + list.joinToString("\n") { "• $it" }
    if (s != null && s != "other") {
        Input(subAmount, "How much ${content.ingShort(s).lowercase()} (${if (standInUnit == "pc") "pieces" else if (standInUnit == "tin") "tins" else standInUnit})", true) { subAmount = it }
        val preview = content.swapPreview(store, monday, ing, s)
        if (preview.isEmpty()) Text("Your meals use it in place of ${content.ingShort(ing).lowercase()}.", color = Garden.Muted, fontSize = TextSize.Label)
        else Panel { Text(meals(preview), color = Garden.Text, fontSize = TextSize.Note) }
    }
    if (s == "other") {
        val per = when (item.unit) { "g" -> "100 g"; "ml" -> "100 ml"; "tin" -> "tin"; else -> "piece" }
        val sw = content.planner.swap[ing]
        fun base(x: Double?) = x?.let { plainNumber(Math.round(if (item.unit == "g" || item.unit == "ml") it * 100 else it).toDouble()) }
        Input(name, "What did you buy?", false) { name = it.take(30) }
        Text("e.g. Lamb chops, Methi, Halloumi", color = Garden.Muted, fontSize = TextSize.Small)
        Input(subAmount, "Amount (${if (item.unit == "pc") "pieces" else if (item.unit == "tin") "tins" else item.unit})", true) { subAmount = it }
        Input(kcal, "kcal / $per" + base(sw?.kcal)?.let { " (now $it)" }.orEmpty(), true) { kcal = it }
        Input(protein, "Protein g / $per" + base(sw?.protein)?.let { " (now $it)" }.orEmpty(), true) { protein = it }
        Text("Leave kcal and protein empty to keep the ${content.ingShort(ing).lowercase()} values. The packet's nutrition label has them per 100 g.", color = Garden.Muted, fontSize = TextSize.Label)
        val preview = if (name.isBlank()) null else content.otherPreview(store, monday, ing, name)
        Panel {
            Text(when {
                preview == null -> "Meals that use ${content.ingShort(ing).lowercase()} that week will use what you bought, renamed to match."
                preview.isEmpty() -> "No planned dish uses it that week."
                else -> meals(preview)
            }, color = Garden.Text, fontSize = TextSize.Note)
        }
    }
    if (error.isNotEmpty()) Text(error, color = Garden.Warn, fontWeight = FontWeight.Bold)
    BigButton("Save") {
        val a = parseNum(amount); val sa = if (s != null) parseNum(subAmount) else null
        val clean = name.trim().replace(Regex("\\s+"), " ")
        val k = parseNum(kcal); val p = parseNum(protein)
        error = when {
            (a != null && (a < 0 || a > 100000)) || (sa != null && (sa < 0 || sa > 100000)) -> "Check the amounts"
            s == "other" && clean.isEmpty() -> "Type what you bought"
            s == "other" && ((k != null && (k < 0 || k > 2000)) || (p != null && (p < 0 || p > 100))) -> "Check kcal (0–2,000) and protein (0–100 g)"
            else -> ""
        }
        if (error.isEmpty()) {
            store.saveGrocery(monday, ing, a, s, sa, clean.takeIf { s == "other" }, k.takeIf { s == "other" }, p.takeIf { s == "other" })
            Toasts.show(if (s != null) "Meals that week now use ${(if (s == "other") clean else content.ingShort(s)).lowercase()}" else "Saved")
            back()
        }
    }
    if (v != null) TextButton(onClick = { store.tickGrocery(monday, ing, false); Toasts.show("Cleared"); back() }) { Text("Clear this item", color = Garden.Danger) }
}
