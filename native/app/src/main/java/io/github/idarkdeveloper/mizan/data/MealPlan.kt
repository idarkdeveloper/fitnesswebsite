package io.github.idarkdeveloper.mizan.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/*
 * The web app's week plan generator (mealplan.js: weekPlan, setDislikes, setBread) and its stand-ins (GROUPS, SWAP,
 * dishWith, registerCustom), ported line for line. The pools and tables come from content.json ("gen"), written by
 * tools/export-native.js from mealplan.js, so the phone and the web app plan the same week. MealParityTest compares both.
 */

/** The plan settings, under the web app's names in hprofile: "dislikes" (ingredients and whole dishes: "cabbage,tea,dish:lemonrice") and "bread" ("roti" or "durum"). */
fun Store.dislikes(): List<String> = hp().str("dislikes").split(',').filter { it.isNotEmpty() }
fun Store.breadKind(): String = if (hp().str("bread") == "durum") "durum" else "roti"

fun Store.toggleDislike(ing: String) {
    val cur = dislikes()
    hpSet("dislikes" to (if (ing in cur) cur - ing else cur + ing).joinToString(","))
}

fun Store.changeBread(kind: String) = hpSet("bread" to kind)

private val DRINKS = setOf("chai", "tea")
/** Sides and basics are not dishes to rule out: bread has its own setting, tea is under Drinks, the rest goes with almost everything. */
private val BASICS = setOf("SABZI", "roti", "durum", "bread", "rice", "salad", "raita", "curd", "boiled2", "fruit", "chai", "tea")

/** One dish and its servings. */
typealias Item = Pair<String, Double>

/** A meal option of the pools. [p] is its main protein, used to keep the week varied; [v] the plan version that added it. */
class MealOption(val p: String, val v: Int, val items: List<Item>)

/** What an ingredient can stand in with: short name in dish names, kcal and protein per unit, and one serving's amount. */
class SwapInfo(val short: String, val kcal: Double, val protein: Double, val portion: Double)

private fun items(a: JSONArray): List<Item> = (0 until a.length()).map { i -> a.getJSONArray(i).let { it.getString(0) to it.getDouble(1) } }

/** One thing the search in "Foods you don't eat" can find. [id] is how it is kept in "dislikes"; [always]: in almost every meal, so it can't be left out. */
class LeaveOut(val id: String, val name: String, val text: String, val always: Boolean) { val dish get() = id.startsWith("dish:") }

/** Text to search in or for, as plain() in mealplan.js: lower case, no accents, single spaces. */
internal fun plainText(s: String): String = java.text.Normalizer.normalize(s.lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
    .replace(Regex("[\\u0300-\\u036f]"), "").replace("ß", "ss").replace(Regex("[^a-z0-9]+"), " ").trim()

class MealPlanner(gen: JSONObject, private val dishIng: (String) -> Set<String>) {
    val pools: List<Pair<String, List<MealOption>>> = gen.getJSONArray("pools").let { a ->
        (0 until a.length()).map { i ->
            val e = a.getJSONArray(i); val l = e.getJSONArray(1)
            e.getString(0) to (0 until l.length()).map { k ->
                val o = l.getJSONObject(k)
                val v = if (o.has("v5")) 5 else if (o.has("v3")) 3 else if (o.has("v2")) 2 else 1
                MealOption(o.optString("p"), v, items(o.getJSONArray("items")))
            }
        }
    }
    private fun strings(a: JSONArray) = (0 until a.length()).map { a.getString(it) }
    private val season: List<List<String>> = gen.getJSONArray("season").let { a -> (0 until a.length()).map { strings(a.getJSONArray(it)) } }
    private val from: List<String> = strings(gen.getJSONArray("from"))          // V2_FROM, V3_FROM, V4_FROM, V5_FROM
    private val max: List<Map<String, Int>> = gen.getJSONArray("max").objects().map { o -> o.keys().asSequence().associateWith { o.getInt(it) } }
    private val winter: List<Int> = gen.getJSONArray("winter").let { a -> (0 until a.length()).map { a.getInt(it) } }   // months, January = 0
    private val sat = gen.getInt("sat")
    private val nihari = gen.getJSONObject("nihari").let { MealOption(it.getString("p"), 1, items(it.getJSONArray("items"))) }

    /** Ingredients that can stand in for each other, in the web app's order. */
    val groups: List<Pair<String, List<String>>> = gen.getJSONArray("groups").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { g -> g.getString(0) to strings(g.getJSONArray(1)) } } }
    val swap: Map<String, SwapInfo> = gen.getJSONObject("swap").let { o -> o.keys().asSequence().associateWith { id -> o.getJSONArray(id).let { SwapInfo(it.getString(0), it.getDouble(1), it.getDouble(2), it.getDouble(3)) } } }
    val role: Map<String, String> = gen.getJSONObject("role").let { o -> o.keys().asSequence().associateWith { o.getString(it) } }
    val nutRows: Map<String, DoubleArray> = gen.getJSONObject("nutRows").let { o -> o.keys().asSequence().associateWith { id -> o.getJSONArray(id).let { r -> DoubleArray(4) { r.getDouble(it) } } } }

    /** Ingredients you could buy instead of [ing] (same group). */
    fun altsFor(ing: String): List<String> = groups.firstOrNull { ing in it.second }?.second?.filter { it != ing }.orEmpty()

    private val leaveOut: List<LeaveOut> = gen.getJSONArray("leaveOut").let { a -> (0 until a.length()).map { i -> a.getJSONArray(i).let { LeaveOut(it.getString(0), it.getString(1), it.getString(2), it.getInt(3) == 1) } } }
    fun leaveOutName(id: String): String = leaveOut.firstOrNull { it.id == id }?.name ?: id.removePrefix("dish:")

    /** What matches the typed words (findLeaveOut in mealplan.js). */
    fun findLeaveOut(typed: String): List<LeaveOut> {
        val q = plainText(typed); val words = q.split(' ').filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        return leaveOut.filter { x -> words.all { w -> " $w" in " ${x.text}" || (w.length > 3 && w in x.text) } }.sortedBy { if (plainText(it.name).startsWith(q)) 0 else 1 }
    }

    /** Meals for which nothing is left with these choices: there the plan has to use something you left out. */
    fun nothingLeft(dislikes: List<String>, bread: String): List<String> {
        fun bad(dish: String) = "dish:$dish" in dislikes || dishIng(dish).let { ing -> dislikes.any { it in ing } }
        return listOf("Breakfast", "Lunch", "Snack", "Dinner").filter { slot -> pools.first { it.first == slot }.second.none { o -> trim(o.items, dislikes, bread == "durum").none { bad(it.first) } } }
    }

    /** Leave a disliked drink off, and put dürüm for roti when that is the bread. */
    private fun trim(list: List<Item>, dislikes: List<String>, durum: Boolean): List<Item> {
        val t = list.filter { !(it.first in DRINKS && dishIng(it.first).let { ing -> dislikes.any { d -> d in ing } }) }.ifEmpty { list }
        return if (durum) t.map { if (it.first == "roti") "durum" to it.second / 2 else it } else t
    }

    /** The dishes of the plans, for "Foods you don't eat": each dish once, by [name]. */
    fun dishGroups(name: (String) -> String): List<Pair<String, List<String>>> {
        val seen = BASICS.toMutableSet()
        fun of(vararg slots: String) = slots.flatMap { s -> pools.first { it.first == s }.second.flatMap { o -> o.items.map { it.first } } }
        fun take(ids: List<String>) = ids.filter { seen.add(it) }.sortedBy(name)
        return listOf("Lunch and dinner" to of("Lunch", "Dinner"), "Breakfast" to of("Breakfast") + "nihari", "Snacks" to of("Snack"), "Vegetable sides" to season.flatten()).map { (title, ids) -> title to take(ids) }
    }

    private val cache = java.util.concurrent.ConcurrentHashMap<String, List<List<Pair<String, List<Item>>>>>()

    /** The 7-day plan (Monday first) of the week starting on [monday]: per day Breakfast, Lunch, Snack, Dinner with their dishes. */
    fun weekPlan(monday: String, dislikes: List<String>, bread: String): List<List<Pair<String, List<Item>>>> {
        val disliked = dislikes.sorted()
        return cache.getOrPut("$monday|${disliked.joinToString(",")}|$bread") { generate(monday, disliked, bread == "durum") }
    }

    private fun generate(monday: String, dislikes: List<String>, durum: Boolean): List<List<Pair<String, List<Item>>>> {
        fun disliked(dish: String) = dishIng(dish).let { ing -> dislikes.any { it in ing } }
        fun dishOff(dish: String) = "dish:$dish" in dislikes
        fun trim(list: List<Item>) = trim(list, dislikes, durum)
        val r = Rng("pulsefit|$monday")
        val v2 = monday >= from[0]; val v3 = monday >= from[1]; val v5 = monday >= from[3]
        val limit = if (v3) max[2] else if (v2) max[1] else max[0]
        val used = HashMap<String, Int>()
        val start = LocalDate.parse(monday)
        val niharDay = monday >= from[2] && (start.plusDays(sat.toLong()).monthValue - 1) in winter && !disliked("nihari")
        val days = List(7) { HashMap<String, MealOption>() }; val orders = HashMap<String, List<MealOption>>()
        for (slot in listOf("Lunch", "Dinner", "Breakfast", "Snack")) {       // lunch and dinner first: they carry the protein limits
            val avail = pools.first { it.first == slot }.second.filter { (v2 || it.v != 2) && (v3 || it.v != 3) && (v5 || it.v != 5) }
            val liked = avail.filter { o -> trim(o.items).none { disliked(it.first) } }
            val order = shuffle(liked.ifEmpty { avail }, r); orders[slot] = order
            val taken = HashSet<MealOption>()
            for (i in 0..6) {
                if (taken.size >= order.size) taken.clear()                    // small pools repeat only after every option was used
                fun ok(o: MealOption, strict: Boolean): Boolean {
                    if (o in taken) return false
                    if (!strict) return true
                    if (o.p.isNotEmpty() && limit[o.p] != null && (used[o.p] ?: 0) >= limit.getValue(o.p)) return false
                    val other = if (slot == "Lunch") days[i]["Dinner"] else if (slot == "Dinner") days[i]["Lunch"] else null
                    if (o.p.isNotEmpty() && other != null && other.p == o.p) return false          // not the same protein twice a day
                    val prev = if (i > 0) days[i - 1][slot] else null
                    if (o.p.isNotEmpty() && prev != null && prev.p == o.p && o.p != "egg") return false      // nor two days running
                    return true
                }
                val pick = if (slot == "Breakfast" && i == sat && niharDay) nihari
                else order.firstOrNull { ok(it, true) } ?: order.first { ok(it, false) }
                taken.add(pick); days[i][slot] = pick
                if (pick.p.isNotEmpty()) used[pick.p] = (used[pick.p] ?: 0) + 1
            }
        }
        // A dish you don't want: change only the meals that have it, so the rest of a week you've shopped for stays.
        fun off(o: MealOption) = trim(o.items).any { dishOff(it.first) }
        for (slot in listOf("Lunch", "Dinner", "Breakfast", "Snack")) for (i in 0..6) {
            val old = days[i].getValue(slot)
            if (!off(old)) continue
            val can = orders.getValue(slot).filter { !off(it) }.ifEmpty { null } ?: continue
            if (old.p.isNotEmpty()) used[old.p] = used.getValue(old.p) - 1
            fun inWeek(o: MealOption) = days.any { it[slot] === o }
            val other = if (slot == "Lunch") days[i]["Dinner"] else if (slot == "Dinner") days[i]["Lunch"] else null
            val near = listOfNotNull(days.getOrNull(i - 1)?.get(slot), days.getOrNull(i + 1)?.get(slot))
            fun fits(o: MealOption) = !inWeek(o) && (o.p.isEmpty() || (!(limit[o.p] != null && (used[o.p] ?: 0) >= limit.getValue(o.p)) && other?.p != o.p && !(o.p != "egg" && near.any { it.p == o.p })))
            val pick = can.firstOrNull(::fits) ?: can.firstOrNull { !inWeek(it) } ?: can[i % can.size]
            days[i][slot] = pick
            if (pick.p.isNotEmpty()) used[pick.p] = (used[pick.p] ?: 0) + 1
        }
        val offset = kotlin.math.floor(r.next() * 4).toInt()
        return days.mapIndexed { i, day ->
            val month = start.plusDays(i.toLong()).monthValue - 1
            val veg = season[month].filter { !disliked(it) }.ifEmpty { listOf("sabzi") }
            var n = 0
            fun side(): String {
                val k = i + offset + n++; val id = veg[k % veg.size]; val can = veg.filter { !dishOff(it) }
                return if (dishOff(id) && can.isNotEmpty()) can[k % can.size] else id
            }
            listOf("Breakfast", "Lunch", "Snack", "Dinner").map { slot ->
                slot to trim(day.getValue(slot).items).map { (id, s) -> (if (id == "SABZI") side() else id) to s }
            }
        }
    }

    /** The small seeded random generator of mealplan.js (same 32-bit steps). */
    private class Rng(seed: String) {
        private var h: Int = seed.fold(-2128831035) { acc, c -> (acc xor c.code) * 16777619 }
        fun next(): Double {
            h += 0x6D2B79F5
            var t = (h xor (h ushr 15)) * (1 or h)
            t = (t + (t xor (t ushr 7)) * (61 or t)) xor t
            return (t xor (t ushr 14)).toUInt().toDouble() / 4294967296.0
        }
    }

    private fun <T> shuffle(list: List<T>, r: Rng): List<T> {
        val a = list.toMutableList()
        for (i in a.size - 1 downTo 1) { val j = kotlin.math.floor(r.next() * (i + 1)).toInt(); val t = a[i]; a[i] = a[j]; a[j] = t }
        return a
    }
}
