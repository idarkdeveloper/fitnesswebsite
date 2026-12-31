package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.idarkdeveloper.mizan.data.CameraScan
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.HalalRules
import io.github.idarkdeveloper.mizan.data.Lookup
import io.github.idarkdeveloper.mizan.data.MEAL_SLOTS
import io.github.idarkdeveloper.mizan.data.NUT_KEYS
import io.github.idarkdeveloper.mizan.data.Product
import io.github.idarkdeveloper.mizan.data.ScanResultCode
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.addFood
import io.github.idarkdeveloper.mizan.data.dayTotals
import io.github.idarkdeveloper.mizan.data.lookupBarcode
import io.github.idarkdeveloper.mizan.data.newId
import io.github.idarkdeveloper.mizan.data.nutOf
import io.github.idarkdeveloper.mizan.data.planLogged
import io.github.idarkdeveloper.mizan.data.recentFoods
import io.github.idarkdeveloper.mizan.data.removeFood
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.with
import io.github.idarkdeveloper.mizan.data.obj
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Add something to the log and offer to take it back. */
private fun logFood(store: Store, day: String, name: String, kcal: Double, protein: Double?, nut: JSONObject?) {
    val id = store.addFood(day, name, kcal, protein, nut)
    Toasts.show("Added $name · ${thousands(kcal)} kcal") { store.removeFood(id) }
}

private fun protein(f: JSONObject): Double? = f.optDouble("protein").takeIf { !it.isNaN() && it != 0.0 }

internal fun parseNum(v: String): Double? = v.trim().replace(',', '.').toDoubleOrNull()?.takeIf { !it.isNaN() && !it.isInfinite() }

private fun plain(v: Double): String = Math.round(v * 100).let { if (it % 100 == 0L) (it / 100).toString() else (it / 100.0).toString() }

@Composable
internal fun Input(value: String, label: String, number: Boolean = false, modifier: Modifier = Modifier.fillMaxWidth(), onChange: (String) -> Unit) {
    OutlinedTextField(value, { onChange(it.take(60)) }, modifier, label = { Text(label) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Decimal else KeyboardType.Text))
}

/** A small pill to tap: a saved food, a dish, a choice. */
@Composable
internal fun Chip(text: String, on: Boolean = false, role: Role = Role.Button, onClick: () -> Unit) {
    Text(
        text, color = if (on) Garden.Ink else Garden.Text, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (on) Garden.Apricot else Garden.Surface).border(BorderStroke(1.dp, Garden.Border), RoundedCornerShape(14.dp))
            .clickable(role = role, onClick = onClick).semantics { selected = on }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 13.dp),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Chips(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/**
 * "Add food": search, my foods, recipe dishes, recent, today's plan, rough guesses and "Other food" with label values.
 * [scanned] is a product just looked up by barcode: it fills in "Other food" per 100 g.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AddFoodScreen(store: Store, content: Content, day: String, scanned: Product?, back: () -> Unit, onBarcode: () -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var pick by rememberSaveable { mutableStateOf<String?>(null) }     // "f:<saved id>" or "d:<dish id>"
    var qty by rememberSaveable { mutableStateOf(1.0) }
    var editing by rememberSaveable { mutableStateOf(false) }

    val t = store.targets(day); val eaten = store.dayTotals(day).kcal
    ScreenHeader("Add food", "to ${onDay(day)}" + (t?.let { " · ${thousands(maxOf(0.0, it.kcal - eaten))} kcal left" } ?: ""), back)
    Input(search, "Search foods and dishes: pizza, kulcha, dal…") { search = it }
    OutlinedButton(onClick = onBarcode, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Look up a barcode") }

    // Every word must match, in any order.
    val words = search.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
    fun hit(name: String) = words.all { it in name.lowercase() }
    val saved = store.savedFoods.entries.map { it.key to it.value }.sortedBy { it.second.str("name").lowercase() }

    fun dishFood(id: String): JSONObject? = content.dishes[id]?.let { d ->
        obj("name" to "${d.name} (${d.serving})", "kcal" to d.kcal, "protein" to d.protein).also { o -> d.nut?.let { n -> for (k in n.keys()) o.put(k, n.getDouble(k)) } }
    }
    val food = pick?.let { p -> if (p.startsWith("d:")) dishFood(p.drop(2)) else store.savedFoods[p.drop(2)] }
    fun choose(key: String) { pick = key; qty = 1.0; editing = false }

    // the panel sits above the lists: bring it into view when something further down is picked
    val panel = remember { BringIntoViewRequester() }
    LaunchedEffect(pick) { if (pick != null) panel.bringIntoView() }

    if (food != null) Panel(Modifier.bringIntoViewRequester(panel)) {
        val kcal = food.optDouble("kcal", 0.0)
        Text(food.str("name"), color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Lead)
        Text("${thousands(kcal)} kcal" + (protein(food)?.let { " · ${thousands(it)} g protein" } ?: "") + nutLine(food) + " each", color = Garden.Muted, fontSize = TextSize.Label)
        if (editing) {
            val id = pick!!.drop(2)
            var name by remember(id) { mutableStateOf(food.str("name")) }
            var k by remember(id) { mutableStateOf(plain(kcal)) }
            var p by remember(id) { mutableStateOf(protein(food)?.let { plain(it) } ?: "") }
            var error by remember(id) { mutableStateOf("") }
            Input(name, "Name") { name = it }
            Input(k, "kcal", true) { k = it }
            Input(p, "Protein (g)", true) { p = it }
            if (error.isNotEmpty()) Text(error, color = Garden.Warn)
            BigButton("Save values") {
                val kv = parseNum(k); val pv = parseNum(p)
                if (name.isBlank() || kv == null || kv < 0 || kv > 5000 || (pv != null && (pv < 0 || pv > 500))) error = "Check the name, kcal (0–5,000) and protein (0–500 g)"
                else {
                    val next = (nutOf(food) ?: JSONObject()).with("name" to name.trim(), "kcal" to Math.round(kv), "protein" to pv?.takeIf { it != 0.0 })   // keeps fat, carbs …
                    store.foodPut(id, next); editing = false
                }
            }
            TextButton(onClick = { store.foodPut(id, null); pick = null; editing = false }) { Text("Remove from my foods", color = Garden.Danger) }
        } else {
            Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = { qty = maxOf(0.5, qty - 0.5) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Fewer servings" }) { Text("−") }
                Text("× ${plain(qty)}", color = Garden.Text, fontWeight = FontWeight.Bold)
                OutlinedButton(onClick = { qty = minOf(10.0, qty + 0.5) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "More servings" }) { Text("+") }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text("${thousands(kcal * qty)} kcal", color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Lead)
                    protein(food)?.let { Text("${thousands(it * qty)} g protein", color = Garden.Muted, fontSize = TextSize.Label) }
                }
            }
            BigButton("Add to ${onDay(day)}") {
                logFood(store, day, if (qty == 1.0) food.str("name") else "${plain(qty)} × ${food.str("name")}", kcal * qty, protein(food)?.let { it * qty }, nutOf(food, qty))
                back()
            }
            if (pick!!.startsWith("f:")) TextButton(onClick = { editing = true }) { Text("Edit values") }
        }
    }

    var shown = 0
    val mine = saved.filter { hit(it.second.str("name")) }; shown += mine.size
    if (words.isEmpty() || mine.isNotEmpty()) {
        GroupLabel("My foods · tap, choose servings, add")
        if (saved.isEmpty()) Text("No saved foods yet. Add one under \"Other food\".", color = Garden.Muted)
        Chips { mine.forEach { (id, f) -> Chip("${f.str("name")} · ${thousands(f.optDouble("kcal", 0.0))}", pick == "f:$id") { choose("f:$id") } } }
    }
    if (words.isNotEmpty()) {
        val dishes = content.dishes.values.filter { hit("${it.name} ${it.id} ${it.serving}") }.sortedBy { it.name }; shown += dishes.size
        if (dishes.isNotEmpty()) {
            GroupLabel("Dishes from the recipes")
            Chips { dishes.forEach { d -> Chip("${d.name} · ${d.kcal}", pick == "d:${d.id}") { choose("d:${d.id}") } } }
        }
    }
    val recent = store.recentFoods().filter { hit(it.str("name")) }; shown += recent.size
    if (recent.isNotEmpty()) {
        GroupLabel("Recent")
        Chips { recent.forEach { m -> Chip("${m.str("name")} · ${thousands(m.optDouble("kcal", 0.0))}") { logFood(store, day, m.str("name"), m.optDouble("kcal", 0.0), protein(m), nutOf(m)); back() } } }
    }
    val planned = io.github.idarkdeveloper.mizan.data.shownMeals(store, content, day).filter { !store.planLogged(day, it.meal.slot) && hit("${it.name} ${it.meal.title}") }; shown += planned.size
    if (planned.isNotEmpty()) {
        GroupLabel("From ${if (day == io.github.idarkdeveloper.mizan.data.todayKey()) "today's" else "this day's"} plan")
        RowGroup(planned.map { (m, name) ->
            {
                ListRow(name, "${m.title} · ${thousands(m.kcal)} kcal · ${thousands(m.protein)} g") {
                    OutlinedButton(onClick = { toggleMeal(store, content, day, m.slot); back() }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = "Log ${name.lowercase()} from the plan" }) { Text("+") }
                }
            }
        })
    }
    if (words.isNotEmpty() && shown == 0) Text("Nothing found. Add it under \"Other food\" below, with the values from the label.", color = Garden.Muted)

    GroupLabel("Eating out, or not sure?")
    Chips { listOf("Small" to 400, "Normal" to 700, "Big" to 1000).forEach { (n, k) -> Chip("$n · ${thousands(k)} kcal") { logFood(store, day, "$n meal", k.toDouble(), null, null); back() } } }

    OtherFood(store, day, scanned, back)
    Text("Rough is fine. A rough number logged every day beats an exact one logged sometimes.", color = Garden.Muted, fontSize = TextSize.Label)
}

/** "Other food": a name and the values from the label, per serving or per 100 g. */
@Composable
private fun OtherFood(store: Store, day: String, scanned: Product?, back: () -> Unit) {
    var open by rememberSaveable { mutableStateOf(scanned != null) }
    var name by rememberSaveable { mutableStateOf(scanned?.name ?: "") }
    var slot by rememberSaveable { mutableStateOf("") }               // "" = not chosen, "-" = no meal
    var per100 by rememberSaveable { mutableStateOf(scanned != null) }
    var grams by rememberSaveable { mutableStateOf(scanned?.let { plain(it.grams) } ?: "") }
    var kcal by rememberSaveable { mutableStateOf(scanned?.let { Math.round(it.kcal).toString() } ?: "") }
    var prot by rememberSaveable { mutableStateOf(scanned?.protein?.let { plain(it) } ?: "") }
    val label = remember { NUT_KEYS.associateWith { k -> mutableStateOf(scanned?.nut?.optDouble(k)?.takeIf { !it.isNaN() }?.let { plain(it) } ?: "") } }
    var save by rememberSaveable { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }

    RowGroup(listOf({ ListRow("Other food", "name · kcal · label nutrients", onClick = { open = !open }) { Text(if (open) "Hide" else "Open", color = Garden.Apricot) } }))
    if (!open) return
    Panel {
        scanned?.halal?.let { h ->
            val warn = h.level == "not" || h.level == "check"
            Text("${h.title} · ${h.text.removePrefix("Not halal: ")}", color = if (warn) Garden.Apricot else Garden.Leaf, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
        }
        Input(name, "Food") { name = it }
        Text("Add it as", color = Garden.Muted, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        Chips {
            MEAL_SLOTS.forEach { s -> Chip(if (store.planLogged(day, s)) "$s (already logged)" else s, slot == s, Role.RadioButton) { slot = s } }
            Chip("Just a food, no meal", slot == "-", Role.RadioButton) { slot = "-" }
        }
        Text("Label values are", color = Garden.Muted, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
        Chips { Chip("per serving", !per100, Role.RadioButton) { per100 = false }; Chip("per 100 g", per100, Role.RadioButton) { per100 = true } }
        if (per100) Input(grams, "You ate (g)", true) { grams = it }
        Input(kcal, "Calories (kcal)", true) { kcal = it }
        Input(prot, "Protein · Eiweiß (g)", true) { prot = it }
        Text("Optional, from the nutrition label (Nährwerte):", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(top = 10.dp))
        listOf("fat" to "Fat · Fett", "sat" to "of which saturates", "carbs" to "Carbs · Kohlenhydrate", "sugar" to "of which sugar · Zucker", "salt" to "Salt · Salz").forEach { (k, l) ->
            val s = label.getValue(k)
            Input(s.value, "$l (g)", true) { s.value = it }
        }
        Row(Modifier.clickable(role = Role.Checkbox) { save = !save }.semantics(mergeDescendants = true) { selected = save }.heightIn(min = 48.dp).padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tick(save); Text("Save to my foods", color = Garden.Text)
        }
        if (error.isNotEmpty()) Text(error, color = Garden.Warn)
        BigButton("Add to ${onDay(day)}") {
            val n = name.trim(); val k = parseNum(kcal); val p = parseNum(prot)
            val per = JSONObject(); for (key in NUT_KEYS) parseNum(label.getValue(key).value)?.let { per.put(key, it) }
            val g = parseNum(grams)
            fun v(key: String) = per.optDouble(key).takeIf { !it.isNaN() }
            error = when {
                n.isEmpty() -> "Name the food"
                k == null || k < 0 || k > 5000 -> "Enter calories between 0 and 5,000"
                p != null && (p < 0 || p > 500) -> "Protein should be between 0 and 500 g"
                slot.isEmpty() -> "Choose breakfast, lunch, dinner or snack"
                NUT_KEYS.any { key -> v(key)?.let { it < 0 || it > 1000 } == true } -> "Nutrient values should be between 0 and 1,000 g"
                v("sat") != null && v("fat") != null && v("sat")!! > v("fat")!! -> "Saturates are part of fat, so they can't be more than fat"
                v("sugar") != null && v("carbs") != null && v("sugar")!! > v("carbs")!! -> "Sugar is part of carbs, so it can't be more than carbs"
                per100 && (g == null || g <= 0 || g > 5000) -> "Enter how many grams you ate"
                else -> ""
            }
            if (error.isEmpty()) {
                val q = if (per100) g!! / 100 else 1.0
                val eaten = (if (slot in MEAL_SLOTS) "$slot: " else "") + if (per100) "$n (${thousands(g!!)} g)" else n     // "Lunch: …" also ticks that meal in the plan
                if (save) {
                    val saveName = if (per100) "$n (100 g)" else n                       // one serving of the saved food = what the label column says
                    if (store.savedFoods.values.none { it.str("name").equals(saveName, ignoreCase = true) })
                        store.foodPut("f" + newId(), (nutOf(per) ?: JSONObject()).with("name" to saveName, "kcal" to Math.round(k!!), "protein" to p?.takeIf { it != 0.0 }))
                }
                logFood(store, day, eaten, k!! * q, p?.takeIf { it != 0.0 }?.let { it * q }, nutOf(per, q))
                back()
            }
        }
    }
}

/** Look a product up by the numbers under its barcode. */
@Composable
internal fun BarcodeScreen(content: Content, back: () -> Unit, onFound: (Product) -> Unit) {
    var code by rememberSaveable { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    ScreenHeader("Barcode", "Scan the barcode with the camera, or type the numbers printed under it.", back)
    fun lookUp() {
        busy = true; message = "Looking it up…"
        scope.launch {
            when (val r = lookupBarcode(code, HalalRules(content.halal))) {
                is Lookup.Found -> { message = ""; onFound(r.product) }
                is Lookup.Problem -> message = r.message
            }
            busy = false
        }
    }
    CameraScanButton(!busy, onMessage = { message = it }) { code = it; lookUp() }
    OutlinedTextField(code, { code = it.filter { c -> c.isDigit() }.take(14); message = "" }, Modifier.fillMaxWidth(), label = { Text("Barcode number (EAN)") }, placeholder = { Text("e.g. 4001724819905") },
        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
    Button(enabled = !busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = ::lookUp) { Text("Look up", fontWeight = FontWeight.Bold) }
    if (message.isNotEmpty()) Text(message, color = Garden.Text)
    Text("Product data comes from Open Food Facts, a free, open database; check it against the label. Only the barcode number is sent.", color = Garden.Muted, fontSize = TextSize.Label)
}

/** "Scan with the camera": Google's scanner screen; [onMessage] says why when there is no number. */
@Composable
private fun CameraScanButton(enabled: Boolean, onMessage: (String) -> Unit, onCode: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    OutlinedButton(enabled = enabled, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp), onClick = {
        onMessage("")
        CameraScan.scanner.scan(context) { result ->
            when (result) {
                is ScanResultCode.Code -> onCode(result.code.filter { it.isDigit() }.take(14))
                ScanResultCode.Cancelled -> onMessage("No barcode scanned. You can type the numbers under it instead.")
                ScanResultCode.Unavailable -> onMessage("The camera scanner isn't available right now. It needs Google Play services and may still be downloading. Type the numbers under the barcode instead.")
            }
        }
    }) { Text("Scan with the camera") }
}
