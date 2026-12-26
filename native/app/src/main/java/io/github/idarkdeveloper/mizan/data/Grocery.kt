package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.text.Collator
import java.time.LocalDate
import java.util.Locale

/*
 * The web app's grocery rules (app.js "Meal plan & groceries"): what a week needs, shop amounts and packs, what is left
 * from earlier weeks, stand-ins for what you did not buy, and the changes they make to that week's meals.
 *
 * What you record is the web app's state.grocery, under the same keys and shapes (Store.grocery):
 *   "<monday>|<ingredient>" -> 1 (bought as suggested), or { b?: amount bought, sub?: stand-in or "other", sb?: its amount,
 *                              cn?: name you typed, ck?: kcal and cp?: protein per 100 g / piece / tin }
 */

/** The record of one grocery row, or null. */
fun Store.groceryRecord(monday: String, ing: String): Any? = grocery.opt("$monday|$ing")

/** One row of the grocery list. [covered]: you have enough left from earlier weeks. */
data class GroceryItem(val id: String, val name: String, val qty: String, val packs: String, val need: Double, val have: Double, val covered: Boolean)

data class GroceryWeek(val sections: List<Pair<String, List<GroceryItem>>>, val withTopUps: Boolean) {
    val items get() = sections.flatMap { it.second }
}

/** Marked "Not bought" on a week's list by you, with no stand-in named. */
private fun markedOut(store: Store, monday: String): List<String> = store.grocery.let { all ->
    all.keys().asSequence().filter { it.startsWith("$monday|") }.filter { k -> (all.opt(k) as? JSONObject)?.let { zero(it) && it.str("sub").isEmpty() } == true }
        .map { it.substring(monday.length + 1) }.toList()
}

/**
 * Left unticked: once anything on the week's list is ticked, the rest counts as not bought. Not what is left from
 * earlier weeks, nor what you bought in place of something else.
 */
fun Content.untickedFor(store: Store, monday: String): List<String> {
    val all = store.grocery
    val recs = all.keys().asSequence().filter { it.startsWith("$monday|") }.map { all.opt(it) }.toList()
    if (recs.none { it is JSONObject && ((number(it, "b") ?: 0.0) > 0 || it.str("sub").isNotEmpty()) || it != null && it !is JSONObject }) return emptyList()
    // Working it out needs several weeks of plans, so it is kept until something changes.
    val sig = listOf(all.toString(), store.life("hp").toString(), store.dislikes().toString(), store.breadKind(), store.targets(todayKey()).toString()).joinToString("\n")
    val known = unticked.get().takeIf { it.first == sig } ?: (sig to java.util.concurrent.ConcurrentHashMap<String, List<String>>()).also { unticked.set(it) }
    return known.second.getOrPut(monday) {
        val inPlace = recs.mapNotNull { (it as? JSONObject)?.str("sub") }
        groceryList(store, monday).items.filter { !it.covered && !all.has("$monday|${it.id}") && it.id !in inPlace }.map { it.id }
    }
}

/** What is eaten when: stand-ins in force on a week's list, as { ingredient: what you bought instead }. */
fun Content.subsFor(store: Store, monday: String): Map<String, String>? {
    val out = LinkedHashMap<String, String>()
    val marked = markedOut(store, monday); val notBought = marked + untickedFor(store, monday)
    val replaced = ArrayList<String>()                                 // not in the house either
    val all = store.grocery
    for (k in all.keys()) {
        if (!k.startsWith("$monday|")) continue
        val v = all.opt(k) as? JSONObject ?: continue
        val ing = k.substring(monday.length + 1)
        val sub = v.str("sub")
        if (sub.isEmpty()) continue
        if ((number(v, "b") ?: 0.0) == 0.0) replaced.add(ing)
        if (sub == "other") {                                          // something not on any list, named by you
            val cn = v.str("cn")
            if (cn.isEmpty()) continue
            val id = "x:$monday:$ing"
            registerCustom(id, ing, cn, number(v, "ck"), number(v, "cp"))
            out[ing] = id
        } else out[ing] = sub
    }
    // Not bought (marked, or left unticked) without naming a stand-in: use something of the same kind you're buying that week.
    if (notBought.isNotEmpty()) {
        val tot = weekNeeds(store, monday).first
        for (ing in notBought) {
            if (out[ing] != null) continue
            autoStandIn(ing, tot, notBought + replaced, ing in marked)?.let { out[ing] = it }
        }
    }
    return out.takeIf { it.isNotEmpty() }
}

private fun number(o: JSONObject, key: String): Double? = (o.opt(key) as? Number)?.toDouble()
private fun zero(o: JSONObject): Boolean = number(o, "b") == 0.0

/** For an ingredient you didn't buy: the first of its kind that the week's list has and you didn't skip. */
private fun Content.autoStandIn(ing: String, tot: Map<String, Double>, skipped: List<String>, pickUp: Boolean): String? {
    fun rank(a: String) = listOf("mixedveg", "chicken", "eggs").indexOf(a).let { if (it < 0) 9 else it }
    val alts = planner.altsFor(ing).filter { tot[it].let { t -> t != null && t != 0.0 } && it !in skipped }.sortedBy { rank(it) }
    if (alts.isNotEmpty()) return alts[0]
    return if (!pickUp) null else listOf("mixedveg", "eggs").firstOrNull { it in planner.altsFor(ing) && it !in skipped }
}

/** Not bought (marked, or left unticked) and without a stand-in (semolina, oats: nothing of their kind to swap in). */
fun Content.blockedFor(store: Store, monday: String): List<String> {
    val subs = subsFor(store, monday).orEmpty()
    return (markedOut(store, monday) + untickedFor(store, monday)).filter { subs[it] == null }
}

private val EGG_DISH = Regex("omelette|boiled egg", RegexOption.IGNORE_CASE)

/**
 * A meal that needs an ingredient you didn't buy is replaced by another option for the same slot that you can cook. With
 * no such option it stays, and its day says what it still needs ([stillNeeds]).
 */
internal fun Content.swapBlocked(items: List<Item>, store: Store, monday: String, blocked: List<String>, subs: Map<String, String>?): List<Item> {
    fun needs(id: String) = dishes[id]?.ing?.keys.orEmpty()
    fun alone(id: String) = subs?.get("eggs") != null && "eggs" in needs(id) && EGG_DISH.containsMatchIn(dishes.getValue(id).name)   // an omelette with chicken for eggs is not a dish
    fun out(id: String) = alone(id) || needs(id).any { it in blocked }
    if (items.none { out(it.first) }) return items
    // Tea or chai you can't make doesn't cost the rest of the meal.
    val tot = weekNeeds(store, monday).first
    fun lacks(ing: String) = (tot[ing] ?: 0.0) == 0.0
    fun dry(l: List<Item>) = l.filterNot { (id, _) -> (id == "tea" || id == "chai") && (out(id) || needs(id).any(::lacks)) }.ifEmpty { l }
    val mine = dry(items)
    val hit = mine.firstOrNull { out(it.first) }?.first ?: return mine
    val slot = planner.pools.firstOrNull { (_, l) -> l.any { o -> o.items.any { it.first == hit } } } ?: return mine
    val shopped = untickedFor(store, monday).isNotEmpty()
    fun missing(l: List<Item>) = l.sumOf { (id, _) -> needs(id).count(::lacks) }
    return slot.second.map { dry(it.items) }.filter { l -> l.all { dishes[it.first] != null } && l.none { out(it.first) } && (!shopped || missing(l) == 0) }
        .sortedBy { missing(it) }.firstOrNull() ?: mine
}

/** What a day's meals still need although you didn't buy it, for a line under them. */
fun Content.stillNeeds(store: Store, monday: String, meals: List<PlannedMeal>): List<String> {
    val need = meals.flatMap { m -> m.dishes.flatMap { (d, _) -> dishes[d.id]?.ing?.keys.orEmpty() } }.toSet()
    return blockedFor(store, monday).filter { it in need }
}

/** The dishes as they are cooked that week, without those that need something you didn't buy: for "to reach your target, add". */
fun Content.canCook(store: Store, monday: String): Map<String, Dish> {
    val blocked = blockedFor(store, monday)
    return dishesFor(monday, store).filterKeys { id -> dishes.getValue(id).ing.keys.none { it in blocked } }
}

/** What a week's plan uses (plus daily top-ups when targets are set): ingredient -> amount, and whether top-ups are in. */
fun Content.weekNeeds(store: Store, monday: String): Pair<Map<String, Double>, Boolean> {
    val tot = LinkedHashMap<String, Double>()
    var withTopUps = false
    fun add(d: Dish, n: Double) = d.ing.forEach { (ing, amt) -> tot[ing] = (tot[ing] ?: 0.0) + amt * n }
    val target = store.targets(todayKey())                                 // today's target applies to the whole week
    val start = LocalDate.parse(monday)
    for (i in 0..6) {
        val meals = meals(start.plusDays(i.toLong()).toString(), store, raw = true)
        meals.forEach { m -> m.dishes.forEach { (d, n) -> add(d, n) } }
        val ups = topUps(meals, target, dishes)
        if (ups.isNotEmpty()) { withTopUps = true; ups.forEach { (d, n) -> add(d, n) } }
    }
    return tot to withTopUps
}

/** Only things that keep a week or more carry over: grains, tins, frozen, pantry, Asia shop, eggs, potatoes, onions, lamb leg pieces. */
fun Content.keeps(ing: String): Boolean = ingredient(ing)?.let { it.section in keepSections || ing in keepItems } == true

/** What is left after the week starting [monday]: what you had going in, plus what you bought, minus what the plan used. */
fun Content.leftoverAfter(store: Store, monday: String, depth: Int = 0): Map<String, Double> {
    if (depth >= carryWeeks) return emptyMap()
    val carry = leftoverAfter(store, LocalDate.parse(monday).minusDays(7).toString(), depth + 1)
    val recs = store.grocery.keys().asSequence().filter { it.startsWith("$monday|") }.map { it.split('|')[1] }.toList()
    val ings = (carry.keys + recs).distinct().filter { keeps(it) }
    if (ings.isEmpty()) return emptyMap()
    val tot = weekNeeds(store, monday).first
    val out = LinkedHashMap<String, Double>()
    for (ing in ings) {
        val c = carry[ing] ?: 0.0
        val n = tot[ing]?.takeIf { it != 0.0 }?.let { roundQty(ing, it) } ?: 0.0
        val v = store.groceryRecord(monday, ing)
        val bought = if (v is Number && v.toDouble() == 1.0) maxOf(0.0, n - c) else (v as? JSONObject)?.let { number(it, "b") } ?: 0.0   // ticked = bought what the list said
        val left = c + bought - n
        if (left > 0.001) out[ing] = left
    }
    return out
}

/** The week's shopping list from the plan, grouped by shop section, with what's left from earlier weeks taken off. */
fun Content.groceryList(store: Store, monday: String): GroceryWeek {
    val (tot, withTopUps) = weekNeeds(store, monday)
    val have = leftoverAfter(store, LocalDate.parse(monday).minusDays(7).toString())
    val byName = Collator.getInstance(Locale.UK)
    val list = sections.mapNotNull { s ->
        tot.keys.filter { ingredients[it]?.section == s }.sortedWith { a, b -> byName.compare(ingredients.getValue(a).name, ingredients.getValue(b).name) }.map { ing ->
            val full = roundQty(ing, tot.getValue(ing)); val h = minOf(have[ing] ?: 0.0, full); val rest = maxOf(0.0, tot.getValue(ing) - h)
            val (qty, packs) = if (rest > 0.001) fmtQty(ing, rest) else "Have it" to ""
            GroceryItem(ing, ingredients.getValue(ing).name, qty, packs, if (rest > 0.001) roundQty(ing, rest) else 0.0, h, rest <= 0.001)
        }.takeIf { it.isNotEmpty() }?.let { s to it }
    }
    return GroceryWeek(list, withTopUps)
}

/** A suggested amount rounded for shopping: whole pieces and tins, otherwise up to the next 50 g / 50 ml. */
fun Content.roundQty(ing: String, v: Double): Double {
    val unit = ingredient(ing)?.unit
    return if (unit == "pc" || unit == "tin") kotlin.math.ceil(v - 0.001) else kotlin.math.ceil(v / 50 - 0.001) * 50
}

/** A number as JavaScript prints it: 3, not 3.0. */
fun plainNumber(v: Double): String = if (v == Math.rint(v) && kotlin.math.abs(v) < 1e15) v.toLong().toString() else v.toString()

/** "1.5 kg" style text for an amount of an ingredient. */
fun Content.fmtAmt(ing: String, v: Double): String {
    val unit = ingredient(ing)?.unit
    val n = Math.round(v * 10) / 10.0; val s = plainNumber(n)
    if (unit == "tin") return "$s ${if (n == 1.0) "tin" else "tins"}"
    if (unit == "pc") return when (ing) { "eggs" -> "$s ${if (n == 1.0) "egg" else "eggs"}"; "bread" -> "$s ${if (n == 1.0) "slice" else "slices"}"; else -> s }
    val big = plainNumber(Math.round(v / 100) / 10.0)
    if (unit == "ml") return if (v >= 1000) "$big L" else "${Math.round(v)} ml"
    return if (v >= 1000) "$big kg" else "${Math.round(v)} g"
}

/** Suggested quantity plus how many shop packs that is: "1.5 kg" to "4 × 400 g pack". */
fun Content.fmtQty(ing: String, v: Double): Pair<String, String> {
    val pack = ingredient(ing)?.pack
    val packs = if (pack != null && v > pack.first * 1.05) "${kotlin.math.ceil(v / pack.first - 0.05).toInt()} × ${pack.second}" else ""
    return fmtAmt(ing, roundQty(ing, v)) to packs
}

/** An ingredient's name without the German word in brackets. */
fun Content.ingShort(ing: String): String = (ingredient(ing)?.name ?: ing).replace(Regex("\\s*\\(.*\\)\\s*$"), "")

/** The note under a grocery row: what you bought, or what you got instead. */
fun Content.groceryStatus(store: Store, ing: String, monday: String): String {
    val v = store.groceryRecord(monday, ing) as? JSONObject ?: return ""
    val parts = ArrayList<String>()
    val b = number(v, "b"); val sub = v.str("sub")
    if (b == 0.0 && sub.isEmpty()) parts.add(if (ing in blockedFor(store, monday)) "Not bought: the plan uses another dish" else "Not bought")
    else if (b != null && b > 0) parts.add("Bought ${fmtAmt(ing, b)}")
    if (sub.isNotEmpty()) {
        val other = sub == "other"
        val sb = number(v, "sb")?.takeIf { it != 0.0 }
        parts.add("${if (b != null && b > 0) "+" else "Instead:"} ${if (other) v.str("cn").ifEmpty { "something else" } else ingShort(sub)}${sb?.let { " " + fmtAmt(if (other) ing else sub, it) }.orEmpty()}")
    }
    return parts.joinToString(" ")
}

/** Which planned dishes get another name if [sub] stands in for [ing] that week: "Palak paneer → Saag paneer". */
fun Content.swapPreview(store: Store, monday: String, ing: String, sub: String): List<String> {
    val out = LinkedHashSet<String>()
    val with = LinkedHashMap(subsFor(store, monday).orEmpty()).apply { put(ing, sub) }
    for (day in weekPlan(monday, store)) for ((_, items) in day) for ((id, _) in items) {
        val d = dishes[id] ?: continue
        if (ing !in d.ing) continue
        val a = d.name; val b = dishWith(id, with)!!.name
        if (a != b) out.add("$a → $b")
    }
    return out.toList()
}

/** The same for "Other…", where you named what you bought. */
fun Content.otherPreview(store: Store, monday: String, ing: String, name: String): List<String> {
    val id = "x:preview:$ing"
    registerCustom(id, ing, name.trim(), null, null)
    return swapPreview(store, monday, ing, id)
}

/** How much of [to] matches [amount] of [from] (same number of servings). */
fun Content.swapAmount(from: String, to: String, amount: Double): Double {
    val a = swapInfo(from); val b = swapInfo(to)
    return if (a != null && b != null) amount / a.portion * b.portion else amount
}

/* ---------- Recording ---------- */

private const val PRUNE_WEEKS = 4

/** Tick or untick a row (the web app's checkbox: 1, or nothing). */
fun Store.tickGrocery(monday: String, ing: String, on: Boolean) = groceryPut("$monday|$ing", if (on) 1 else null)

/** Save what the item sheet says. [amount] is what you bought (null = not filled in); [sub] a stand-in id or "other". */
fun Store.saveGrocery(monday: String, ing: String, amount: Double?, sub: String?, subAmount: Double?, name: String? = null, kcal: Double? = null, protein: Double? = null) {
    // A few past weeks stay, for leftovers; older records are dropped.
    val keep = LocalDate.parse(mondayOfDay(todayKey())).minusDays(7L * PRUNE_WEEKS).toString()
    // Quietly: tidying up is not a removal of yours, so the account keeps them.
    quietly { grocery.keys().asSequence().filter { it.substringBefore('|') < keep }.toList().forEach { groceryPut(it, null) } }
    val key = "$monday|$ing"
    if (amount == null && sub == null) { groceryPut(key, null); return }
    fun num(d: Double) = jsonNumber(d.toFloat())
    val v = JSONObject()
    if (amount != null) v.put("b", num(amount)) else v.put("b", 0)
    if (sub != null) {
        v.put("sub", sub)
        if (sub == "other") { if (name != null) v.put("cn", name); if (kcal != null) v.put("ck", num(kcal)); if (protein != null) v.put("cp", num(protein)) }
        if (subAmount != null) v.put("sb", num(subAmount))
    }
    groceryPut(key, v)
}

/** Clear every tick and note of one week. */
fun Store.clearGrocery(monday: String) = grocery.keys().asSequence().filter { it.startsWith("$monday|") }.toList().forEach { groceryPut(it, null) }
