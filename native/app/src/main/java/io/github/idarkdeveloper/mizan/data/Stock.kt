package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.text.Collator
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * Care products you own and the "dm list", with the web app's rules, shapes and keys (app.js "Care products you own"):
 *   stock     id -> { pid, name, brand, size, unit, perUse, kind, left }   (the web app's state.stock)
 *   careshop  id -> 1 for what you put on the list by hand                 (the web app's state.careshop)
 * Ticking a routine done takes perUse off each product it uses; un-ticking puts it back (see Store.careSet).
 * Entries are replaced, never edited in place.
 */

/** A number the way the web app's JSON writes it: 75, not 75.0. */
private fun num(v: Double): Any = if (v == floor(v) && kotlin.math.abs(v) < 1e15) v.toLong() else v
private fun cents(v: Double) = Math.round(v * 100) / 100.0

val JSONObject.left: Double get() = optDouble("left", 0.0)
val JSONObject.packSize: Double get() = optDouble("size", 0.0)
val JSONObject.perUse: Double get() = optDouble("perUse", 0.0)

/** "120 ml": whole numbers from 10 up, one decimal below that. */
fun stockQty(v: Double, unit: String): String {
    val n = if (v >= 10 || v == floor(v)) String.format(Locale.US, "%,d", Math.round(v))
    else (Math.round(v * 10) / 10.0).let { if (it == floor(it)) it.toLong().toString() else it.toString() }
    return "$n $unit"
}

fun usesLeft(it: JSONObject): Int? = if (it.perUse > 0) floor(it.left / it.perUse + 1e-9).toInt() else null

/** Empty, under 15 % left, or (once opened) fewer than 3 uses left. */
fun isLow(it: JSONObject): Boolean =
    it.left <= 0 || it.left / it.packSize < 0.15 || (it.left < it.packSize && usesLeft(it).let { u -> u != null && u < 3 })

/** How much of the pack is left, 0..1. */
fun stockFraction(it: JSONObject): Float = if (it.packSize > 0) min(1.0, it.left / it.packSize).toFloat() else 0f

/** The − / + step: a twentieth of the pack for liquids and powders, else one. */
fun stockStep(it: JSONObject): Long = if (it.str("unit").let { u -> u == "ml" || u == "g" }) max(1L, Math.round(it.packSize / 20)) else 1L

private val SHORT = Regex("^(Balea( MEN| med| Professional)?|Denkmit|Profissimo|Dontodent|ebelin) ")

/** Take one use off (dir 1) or give it back (dir -1) for each owned product in [ids]; returns the names that just ran low. */
fun Store.useProducts(ids: List<String>, dir: Int): List<String> {
    val low = mutableListOf<String>()
    for (pid in ids) {
        val it = stock.optJSONObject(pid) ?: continue
        val wasLow = isLow(it)
        val next = it.with("left" to num(max(0.0, cents(it.left - dir * it.perUse))))
        stockPut(pid, next)
        if (dir > 0 && !wasLow && isLow(next)) low += next.str("name").replaceFirst(SHORT, "")
    }
    return low
}

private fun entry(p: CareProduct, left: Double = p.size) = obj("pid" to p.id, "name" to p.name, "brand" to p.brand, "size" to num(p.size), "unit" to p.unit,
    "perUse" to num(p.perUse), "kind" to p.kind, "left" to num(left))

/** Add a catalogue product as a full pack, unless you have it already. */
fun Store.addProduct(p: CareProduct) { if (!stock.has(p.id)) stockPut(p.id, entry(p)) }

/** Your own product ("Something else"). Null without a name and a pack size; else its new id. */
fun Store.addCustomProduct(name: String, size: Double?, unit: String, perUse: Double?, kind: String, now: Long = System.currentTimeMillis()): String? {
    val n = name.trim()
    if (n.isEmpty() || size == null || !(size > 0)) return null
    val id = "c-" + now.toString(36)
    stockPut(id, obj("pid" to id, "name" to n, "brand" to "", "size" to num(size), "unit" to unit, "perUse" to num(if (perUse != null && perUse > 0) perUse else 0.0), "kind" to kind, "left" to num(size)))
    return id
}

fun Store.stockAdjust(id: String, delta: Double) {
    val it = stock.optJSONObject(id) ?: return
    stockPut(id, it.with("left" to num(max(0.0, min(it.packSize * 3, cents(it.left + delta))))))
}

fun Store.stockRefill(id: String) { stock.optJSONObject(id)?.let { stockPut(id, it.with("left" to num(it.packSize))) } }
fun Store.stockEmpty(id: String) { stock.optJSONObject(id)?.let { stockPut(id, it.with("left" to 0)) } }
fun Store.stockRemove(id: String) { stockPut(id, null); careshopPut(id, false) }

fun Store.onDmByHand(id: String): Boolean = careshop.opt(id).let { it != null && it != JSONObject.NULL && it != 0 && it != false }

/** One line of the dm list. */
class DmEntry(val id: String, val item: JSONObject, val owned: Boolean, val low: Boolean, val byHand: Boolean)

/** Everything running low plus what you put on the list by hand, by name. */
fun Store.dmList(catalogue: Map<String, CareProduct>): List<DmEntry> {
    val ids = LinkedHashSet<String>()
    stock.keys().forEach { k -> stock.optJSONObject(k)?.let { if (isLow(it)) ids += k } }
    careshop.keys().forEach { if (onDmByHand(it)) ids += it }
    val order = Collator.getInstance(Locale.UK)
    return ids.mapNotNull { k ->
        val own = stock.optJSONObject(k)
        val item = own ?: catalogue[k]?.let { entry(it, 0.0) } ?: return@mapNotNull null
        DmEntry(k, item, own != null, own == null || isLow(own), onDmByHand(k))
    }.sortedWith { a, b -> order.compare(a.item.str("name"), b.item.str("name")) }
}

/** What "Copy list" puts on the clipboard. */
fun Store.dmText(catalogue: Map<String, CareProduct>): String =
    "dm list\n" + dmList(catalogue).joinToString("\n") { "- ${it.item.str("name")} (${stockQty(it.item.packSize, it.item.str("unit"))})" }

/** "Bought": back to a full pack (or added to your products), and off the list. Returns its name. */
fun Store.dmBought(id: String, catalogue: Map<String, CareProduct>): String {
    if (stock.has(id)) stockRefill(id) else catalogue[id]?.let { addProduct(it) }
    careshopPut(id, false)
    return stock.optJSONObject(id)?.str("name")?.ifEmpty { null } ?: catalogue[id]?.name ?: "Product"
}
