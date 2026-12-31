package io.github.idarkdeveloper.mizan.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.idarkdeveloper.mizan.data.Care
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.addCustomProduct
import io.github.idarkdeveloper.mizan.data.addProduct
import io.github.idarkdeveloper.mizan.data.dmBought
import io.github.idarkdeveloper.mizan.data.dmList
import io.github.idarkdeveloper.mizan.data.dmText
import io.github.idarkdeveloper.mizan.data.isLow
import io.github.idarkdeveloper.mizan.data.left
import io.github.idarkdeveloper.mizan.data.onDmByHand
import io.github.idarkdeveloper.mizan.data.packSize
import io.github.idarkdeveloper.mizan.data.perUse
import io.github.idarkdeveloper.mizan.data.stockAdjust
import io.github.idarkdeveloper.mizan.data.stockEmpty
import io.github.idarkdeveloper.mizan.data.stockFraction
import io.github.idarkdeveloper.mizan.data.stockQty
import io.github.idarkdeveloper.mizan.data.stockRefill
import io.github.idarkdeveloper.mizan.data.stockRemove
import io.github.idarkdeveloper.mizan.data.stockStep
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.usesLeft
import java.text.Collator
import java.util.Locale

/*
 * Care → Products: what you own, how much is left and the "dm list" to buy (the web app's productsPanel,
 * stockAddSheet and stockSheet, as screens). The rules are in data/Stock.kt.
 */

private val KINDS = listOf("skin" to "Skin & teeth", "hair" to "Hair & beard", "cleaning" to "Laundry & cleaning")
private val UNITS = listOf("ml", "g", "pcs", "washes", "uses")

private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"

@Composable
internal fun ProductsPanel(store: Store, care: Care, onOpen: (String) -> Unit, onAdd: () -> Unit) {
    val stock = store.stock
    val keys = stock.keys().asSequence().toList()
    if (keys.isEmpty()) {
        Panel {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("What you own", color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Lead)
                Text("Add your products once. Each time you tick a routine done, Mizan takes what it uses off the pack, so you see how much is left and what to buy.",
                    color = Garden.Muted, fontSize = TextSize.Label, textAlign = TextAlign.Center)
                BigButton("Add all ${care.products.size} from your dm orders") {
                    care.products.values.forEach { store.addProduct(it) }
                    Toasts.show("Added ${store.stock.length()} products, all full. Adjust any that are half used.")
                }
                OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Pick products one by one") }
            }
        }
        return
    }
    DmCard(store, care, onOpen)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(plural(keys.size, "product"), color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.weight(1f))
        OutlinedButton(onClick = onAdd, modifier = Modifier.heightIn(min = 48.dp)) { Text("+ Add product") }
    }
    val low = keys.filter { isLow(stock.getJSONObject(it)) }
    if (low.isNotEmpty()) {
        SectionTitle("Running low")
        RowGroup(low.map { k -> { StockRow(store, k) { onOpen(k) } } })
    }
    val order = Collator.getInstance(Locale.UK)
    KINDS.forEach { (kind, title) ->
        val ks = keys.filter { stock.getJSONObject(it).str("kind").ifEmpty { "skin" } == kind }.sortedWith { a, b -> order.compare(stock.getJSONObject(a).str("name"), stock.getJSONObject(b).str("name")) }
        if (ks.isNotEmpty()) {
            SectionTitle(title)
            RowGroup(ks.map { k -> { StockRow(store, k) { onOpen(k) } } })
        }
    }
}

@Composable
private fun StockRow(store: Store, id: String, onOpen: () -> Unit) {
    val it = store.stock.optJSONObject(id) ?: return
    val name = it.str("name"); val unit = it.str("unit"); val uses = usesLeft(it); val low = isLow(it)
    val label = "$name: ${stockQty(it.left, unit)} left" + (if (uses != null) ", about $uses uses" else "") + (if (low) ", running low" else "") + ". Edit"
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) { contentDescription = label }
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(name, color = Garden.Text, fontWeight = FontWeight.Bold)
            Box { Bar(stockFraction(it), if (low) Garden.Warn else Garden.Lilac) }
            // "Low" is said in words too, not only by the colour.
            Text((if (low) "Low · " else "") + "${stockQty(it.left, unit)} of ${stockQty(it.packSize, unit)}" + (if (uses != null) " · about ${plural(uses, "use")} left" else ""),
                color = if (low) Garden.Warn else Garden.Muted, fontSize = TextSize.Label)
        }
        Chevron()
    }
}

/** Everything running low plus what you put on it by hand; ticking one means you bought it. */
@Composable
private fun DmCard(store: Store, care: Care, onOpen: (String) -> Unit) {
    val list = store.dmList(care.products)
    val clipboard = LocalClipboardManager.current
    Surface(shape = RoundedCornerShape(22.dp), color = Garden.Surface, border = BorderStroke(1.dp, Garden.Border), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(start = 6.dp, end = 12.dp, top = 8.dp, bottom = 12.dp)) {
            Row(Modifier.padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("dm list" + if (list.isEmpty()) "" else " · ${list.size}", color = Garden.Text, fontWeight = FontWeight.Bold, fontSize = TextSize.Lead, modifier = Modifier.weight(1f).heightIn(min = 32.dp))
                if (list.isNotEmpty()) TextButton(onClick = { clipboard.setText(AnnotatedString(store.dmText(care.products))); Toasts.show("dm list copied") }) { Text("Copy list") }
            }
            list.forEach { e ->
                val unit = e.item.str("unit")
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(false, { Toasts.show("${store.dmBought(e.id, care.products)}: full pack") },
                        modifier = Modifier.semantics { contentDescription = "Bought ${e.item.str("name")}: refill to a full pack" })
                    // An item you don't own yet has no page to open.
                    Column(Modifier.weight(1f).then(if (e.owned) Modifier.clickable(role = Role.Button) { onOpen(e.id) } else Modifier).heightIn(min = 48.dp).padding(vertical = 6.dp, horizontal = 4.dp)) {
                        Text(e.item.str("name"), color = Garden.Text)
                        Text((if (e.owned) "${stockQty(e.item.left, unit)} left" else "not in your products yet") + if (e.byHand && !e.low) " · added by you" else "",
                            color = if (e.low) Garden.Warn else Garden.Muted, fontSize = TextSize.Label)
                    }
                    Text(stockQty(e.item.packSize, unit), color = Garden.Muted, fontSize = TextSize.Label)
                }
            }
            Text(if (list.isEmpty()) "Nothing to buy. Products that run low show up here by themselves; you can also add one from its page."
                else "Tick what you bought: it goes back to a full pack in your products.", color = Garden.Muted, fontSize = TextSize.Label, modifier = Modifier.padding(start = 10.dp, top = 6.dp))
        }
    }
}

/** One product: how much is left, − and +, a new pack, the dm list, empty, remove. */
@Composable
internal fun ProductView(store: Store, care: Care, id: String, onBack: () -> Unit) {
    val it = store.stock.optJSONObject(id) ?: return
    val name = it.str("name"); val unit = it.str("unit"); val step = stockStep(it); val uses = usesLeft(it)
    ScreenHeader(name, "${it.str("brand").ifEmpty { "Your product" }} · pack ${stockQty(it.packSize, unit)} · about ${stockQty(it.perUse, unit)} each use", onBack)
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { store.stockAdjust(id, -step.toDouble()) }, modifier = Modifier.size(64.dp).semantics { contentDescription = "${stockQty(step.toDouble(), unit)} less" },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("−", fontSize = 26.sp) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stockQty(it.left, unit), color = Garden.Text, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("left" + if (uses != null) " · about $uses uses" else "", color = Garden.Muted, fontSize = TextSize.Label)
            }
            OutlinedButton(onClick = { store.stockAdjust(id, step.toDouble()) }, modifier = Modifier.size(64.dp).semantics { contentDescription = "${stockQty(step.toDouble(), unit)} more" },
                contentPadding = androidx.compose.foundation.layout.PaddingValues(0.dp)) { Text("+", fontSize = 26.sp) }
        }
    }
    val routines = care.usedIn(it.str("pid"))
    Text(if (routines.isEmpty()) "Not in a routine: change the amount here when you use it."
        else "Used in: ${routines.joinToString(", ")}. Ticking one done takes about ${stockQty(it.perUse, unit)} off.", color = Garden.Muted, fontSize = TextSize.Label)
    BigButton("New pack (full again)") { store.stockRefill(id); Toasts.show("$name: full again"); onBack() }
    if (isLow(it)) Text("Running low: it is on your dm list.", color = Garden.Warn, fontSize = TextSize.Label, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    else OutlinedButton(onClick = {
        val on = !store.onDmByHand(id)
        store.careshopPut(id, on)
        Toasts.show(if (on) "On your dm list" else "Taken off the dm list")
    }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(if (store.onDmByHand(id)) "Take off the dm list" else "Put on the dm list") }
    OutlinedButton(onClick = { store.stockEmpty(id); onBack() }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Mark as empty") }
    TextButton(onClick = { 
        val listed = store.onDmByHand(id)
        onBack(); store.stockRemove(id)
        Toasts.show("$name removed") { store.stockPut(id, it); if (listed) store.careshopPut(id, true) }
     }, modifier = Modifier.heightIn(min = 48.dp)) { Text("I don't use this any more", color = Garden.Danger) }
}

/** "Add a product": quick pick from the catalogue, or your own under "Something else". */
@Composable
internal fun AddProductView(store: Store, care: Care, onBack: () -> Unit) {
    var search by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var size by rememberSaveable { mutableStateOf("") }
    var per by rememberSaveable { mutableStateOf("") }
    var unit by rememberSaveable { mutableIntStateOf(0) }
    var kind by rememberSaveable { mutableIntStateOf(0) }
    ScreenHeader("Add a product", "Quick pick from your dm orders, or add your own below.", onBack)
    val free = care.products.values.filter { !store.stock.has(it.id) }
    if (free.isEmpty()) Text("You have added every product from your orders.", color = Garden.Muted, fontSize = TextSize.Label)
    else {
        OutlinedTextField(search, { search = it }, label = { Text("Search products") }, placeholder = { Text("Search: shampoo, Balea, WC…") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        val q = search.trim().lowercase()
        val hits = free.filter { q.isEmpty() || "${it.name} ${it.brand}".lowercase().contains(q) }
        KINDS.forEach { (k, title) ->
            val ps = hits.filter { it.kind == k }
            if (ps.isNotEmpty()) {
                GroupLabel(title)
                RowGroup(ps.map { p ->
                    { ListRow("+ ${p.name} · ${stockQty(p.size, p.unit)}", onClick = { store.addProduct(p); Toasts.show("${p.name} added") }) }
                })
            }
        }
    }
    SectionTitle("Something else")
    OutlinedTextField(name, { name = it }, label = { Text("Name") }, placeholder = { Text("e.g. Nivea Men Shaving Gel") }, singleLine = true, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val decimal = KeyboardOptions(keyboardType = KeyboardType.Decimal)
        OutlinedTextField(size, { size = it }, label = { Text("Pack size") }, placeholder = { Text("200") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
        OutlinedTextField(per, { per = it }, label = { Text("Used each time") }, placeholder = { Text("2") }, singleLine = true, keyboardOptions = decimal, modifier = Modifier.weight(1f))
    }
    GroupLabel("Unit")
    SlidingSegmented(UNITS, unit, Role.RadioButton) { unit = it }
    GroupLabel("Section")
    SlidingSegmented(KINDS.map { it.second }, kind, Role.RadioButton) { kind = it }
    fun number(s: String) = s.trim().replace(',', '.').toDoubleOrNull()
    BigButton("Add product") {
        if (store.addCustomProduct(name, number(size), UNITS[unit], number(per), KINDS[kind].first) == null) Toasts.show("Add a name and the pack size")
        else { Toasts.show("${name.trim()} added"); onBack() }
    }
}
