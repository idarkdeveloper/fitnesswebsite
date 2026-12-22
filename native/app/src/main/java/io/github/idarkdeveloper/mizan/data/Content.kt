package io.github.idarkdeveloper.mizan.data

import android.content.Context
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The nutrients beyond kcal and protein that labels list, in grams. */
val NUT_KEYS = listOf("fat", "sat", "carbs", "sugar", "salt")

internal fun round1(v: Double) = Math.round(v * 10) / 10.0
internal fun round2(v: Double) = Math.round(v * 100) / 100.0

/** The known nutrients of a meal or food, times [q], rounded as the web app stores them; null when none are known. */
fun nutOf(o: JSONObject?, q: Double = 1.0): JSONObject? {
    if (o == null) return null
    val out = JSONObject()
    for (k in NUT_KEYS) { val v = o.optDouble(k); if (!v.isNaN() && !v.isInfinite()) out.put(k, if (k == "salt") round2(v * q) else round1(v * q)) }
    return out.takeIf { it.length() > 0 }
}

/** "2 × Roti", "½ Dürüm flatbread", "1½ …": whole counts use ×, halves read as a fraction. */
fun qtyName(n: Double, name: String): String {
    if (n == 1.0) return name
    if (n % 1.0 == 0.0) return "${n.toInt()} × $name"
    val w = kotlin.math.floor(n).toInt(); val f = n - w
    val frac = if (kotlin.math.abs(f - 0.5) < 0.01) "½" else "%.1f".format(java.util.Locale.UK, f).drop(1)
    return "${if (w == 0) "" else w.toString()}$frac $name"
}

/** One planned meal of a day: its slot ("Breakfast") and the dishes on the plate, with portions. On a shift day it also has a time. */
data class PlannedMeal(val slot: String, val dishes: List<Pair<Dish, Double>>, val at: String? = null, val pack: Boolean = false, val note: String = "") {
    val kcal get() = Math.round(dishes.sumOf { it.first.kcal * it.second }).toInt()
    val protein get() = Math.round(dishes.sumOf { it.first.protein * it.second }).toInt()
    val title get() = dishes.joinToString(" + ") { (d, n) -> qtyName(n, d.name) }

    /** "09:30 · break · last night's dinner · lunchbox" on a shift day, empty otherwise. */
    val whenText get() = at?.let { it + (if (note.isEmpty()) "" else " · $note") + (if (pack) " · lunchbox" else "") }.orEmpty()

    /** What the meal adds up to beyond kcal and protein. */
    fun nutrients(): JSONObject? {
        val sum = DoubleArray(NUT_KEYS.size)
        for ((d, n) in dishes) d.nut?.let { x -> NUT_KEYS.forEachIndexed { i, k -> sum[i] += x.optDouble(k, 0.0) * n } }
        return nutOf(JSONObject().also { o -> NUT_KEYS.forEachIndexed { i, k -> o.put(k, sum[i]) } })
    }
}

data class Dish(
    val id: String, val name: String, val serving: String, val kcal: Int, val protein: Int, val ing: Map<String, Double>,
    val time: Int?, val spices: String, val steps: List<String>, val tip: String,
    val nut: JSONObject? = null, val cut: Map<String, String> = emptyMap(),
)

data class Ingredient(val id: String, val name: String, val section: String, val unit: String)

private val DRINKS = setOf("tea", "chai")

/**
 * The dishes, recipes and weekly meal plans, read from assets/content.json.
 * That file is written by tools/export-native.js from the web app's own data, so both apps show the same plan.
 */
class Content(private val context: Context) {
    private val json by lazy { JSONObject(context.assets.open("content.json").bufferedReader().use { it.readText() }) }

    private val pictures = java.util.concurrent.ConcurrentHashMap<String, android.graphics.Bitmap>()
    private val known: Set<String> by lazy { context.assets.list("img")?.map { it.removeSuffix(".webp") }?.toSet() ?: emptySet() }

    /** Is there a photo for this exercise or step id? */
    fun hasPicture(id: String) = id in known

    /** The photo for an exercise or step, scaled down for the screen; null when there is none. Call off the main thread. */
    fun picture(id: String): android.graphics.Bitmap? {
        if (id !in known) return null
        return pictures[id] ?: runCatching {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.assets.open("img/$id.webp").use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
            var sample = 1; while (bounds.outWidth / (sample * 2) >= 480) sample *= 2
            context.assets.open("img/$id.webp").use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }) }
        }.getOrNull()?.also { pictures[id] = it }
    }

    /** Exercise ladders and routines; needs the [store] for your progress. */
    fun training(store: Store): Training = cached ?: Training(store, json).also { cached = it }
    private var cached: Training? = null

    /** Care routines; needs the [store] for your shift. */
    fun care(store: Store): Care = cachedCare ?: Care(store, json).also { cachedCare = it }
    private var cachedCare: Care? = null

    /** The 14-week plan: weekly weight targets and phases. Week numbers start at 1; 0 means it has not started. */
    val plan: GoalPlan? by lazy {
        json.optJSONObject("goalPlan")?.let { g ->
            GoalPlan(g.getString("start"), g.getInt("weeks"), g.getDouble("goalKg").toFloat(), g.optInt("recovery"),
                g.getJSONArray("targets").let { a -> (0 until a.length()).map { a.getDouble(it).toFloat() } },
                g.getJSONArray("phases").objects().map { ph -> GoalPhase(ph.getString("name"), ph.getInt("from"), ph.getInt("to"), ph.getInt("steps"), ph.optString("strength"), ph.optJSONArray("cardio")?.let { c -> (0 until c.length()).map { c.getString(it) } } ?: emptyList(), ph.optString("focus")) },
                g.optString("routineId"), g.optJSONArray("trainingDays")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList(), g.optDouble("startKg", 0.0).toFloat())
        }
    }

    /** The Daily log's body fields (app.js COMP, COMP_MORE, MEASURES) with their hints. */
    val body: BodyFields by lazy { BodyFields.from(json.getJSONObject("body")) }

    /** Help & FAQ and Privacy & terms: (heading, text) pairs. */
    val faq: List<Pair<String, String>> by lazy { pairs(json.getJSONObject("help").getJSONArray("faq")) }
    val privacy: List<Pair<String, String>> by lazy { pairs(json.getJSONObject("help").getJSONArray("privacy")) }
    private fun pairs(a: org.json.JSONArray) = (0 until a.length()).map { a.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } }

    /** Where the account lives: the Supabase project URL and its public key. */
    val syncUrl: String by lazy { json.optJSONObject("sync")?.optString("url").orEmpty() }
    val syncKey: String by lazy { json.optJSONObject("sync")?.optString("key").orEmpty() }

    /** The starter "My foods", with their nutrients. */
    val quickFoods: List<Pair<String, JSONObject>> by lazy { json.getJSONArray("quickFoods").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { f -> f.getString(0) to f.getJSONObject(1) } } } }
    val activity: List<Pair<Double, String>> by lazy { choices("activity") }
    val rates: List<Pair<Double, String>> by lazy { choices("rates") }
    private fun choices(key: String) = json.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONArray(it).let { c -> c.getDouble(0) to c.getString(1) } } }
    val halal: JSONObject by lazy { json.getJSONObject("halal") }

    val sections: List<String> by lazy { json.getJSONArray("sections").let { a -> (0 until a.length()).map { a.getString(it) } } }
    val pantryNote: String by lazy { json.optString("pantryNote") }

    val ingredients: Map<String, Ingredient> by lazy {
        val o = json.getJSONObject("ing")
        o.keys().asSequence().associateWith { id -> o.getJSONObject(id).let { Ingredient(id, it.getString("name"), it.getString("section"), it.getString("unit")) } }
    }

    val dishes: Map<String, Dish> by lazy {
        val o = json.getJSONObject("dishes")
        o.keys().asSequence().associateWith { id ->
            val d = o.getJSONObject(id); val ing = d.getJSONObject("ing")
            Dish(id, d.getString("name"), d.optString("serving"), d.optInt("kcal"), d.optInt("protein"),
                ing.keys().asSequence().associateWith { ing.getDouble(it) },
                if (d.has("time")) d.optInt("time") else null, d.optString("spices"),
                d.optJSONArray("steps")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(), d.optString("tip"),
                d.optJSONObject("nut"), d.optJSONObject("cut")?.let { c -> c.keys().asSequence().associateWith { c.getString(it) } } ?: emptyMap())
        }
    }

    fun mondayOf(day: String): String = LocalDate.parse(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

    /** Prayer calculation methods and cities, from the web app's prayer.js. */
    val prayer: PrayerData by lazy { PrayerData(json.getJSONObject("prayer")) }

    val shifts: Map<String, ShiftInfo> by lazy { ShiftInfo.read(json.getJSONObject("shifts")) }

    /** The generated plan of one day: slot -> (dish id, portions), before any shift changes. */
    private fun plan(day: String): List<Pair<String, List<Pair<String, Double>>>>? {
        val week = json.getJSONObject("plans").optJSONArray(mondayOf(day)) ?: return null
        val slots = week.getJSONArray(LocalDate.parse(day).dayOfWeek.value - 1)
        return (0 until slots.length()).map { i ->
            val s = slots.getJSONArray(i); val list = s.getJSONArray(1)
            s.getString(0) to (0 until list.length()).map { k -> list.getJSONArray(k).let { p -> p.getString(0) to p.getDouble(1) } }
        }
    }

    /** What is eaten at dinner on [day]: on an evening shift that is the lunch dish (cooked once, packed for the break). */
    private fun dinnerItems(store: Store, day: String): List<Pair<String, Double>>? =
        plan(day)?.firstOrNull { it.first == if (store.shiftOn(day) == "evening") "Lunch" else "Dinner" }?.second

    /**
     * The planned meals of [day], in eating order; empty when the plan does not cover that week. The same changes
     * for shift days as the web app (dayInfo): an evening shift eats lunch's dish again at dinner and drops tea from
     * the snack, a morning shift takes last night's dinner for lunch, and the meals are timed around the shift.
     */
    fun meals(day: String, store: Store): List<PlannedMeal> {
        val base = plan(day) ?: return emptyList()
        val shift = store.shiftOn(day)
        var meals = base.map { (slot, items) ->
            slot to when {
                shift == "evening" && slot == "Dinner" -> dinnerItems(store, day) ?: items
                shift == "morning" && slot == "Lunch" -> dinnerItems(store, LocalDate.parse(day).minusDays(1).toString()) ?: items
                shift == "evening" && slot == "Snack" && items.any { it.first !in DRINKS } -> items.filter { it.first !in DRINKS }
                else -> items
            }
        }.map { (slot, items) -> PlannedMeal(slot, items.mapNotNull { (id, n) -> dishes[id]?.let { it to n } }) }
        shifts[shift]?.let { s ->
            meals = s.order.mapNotNull { slot -> meals.firstOrNull { it.slot == slot } }
                .map { m -> s.at[m.slot]?.let { m.copy(at = it.at, pack = it.pack, note = it.note) } ?: m }
        }
        return meals
    }

    /** What the week of [day] needs, summed over every planned dish (and [extra] ones): ingredient -> amount, grouped by shop section. */
    fun grocery(day: String, store: Store, extra: (List<PlannedMeal>) -> List<Pair<Dish, Double>> = { emptyList() }): List<Pair<String, List<Pair<Ingredient, Double>>>> {
        val monday = LocalDate.parse(mondayOf(day)); val total = mutableMapOf<String, Double>()
        for (i in 0..6) {
            val meals = meals(monday.plusDays(i.toLong()).toString(), store)
            (meals.flatMap { it.dishes } + extra(meals)).forEach { (d, n) -> d.ing.forEach { (id, amt) -> total[id] = (total[id] ?: 0.0) + amt * n } }
        }
        return sections.mapNotNull { s -> total.mapNotNull { (id, amt) -> ingredients[id]?.takeIf { it.section == s }?.let { it to amt } }.sortedBy { it.first.name }.takeIf { it.isNotEmpty() }?.let { s to it } }
    }

    /** "250 g", "2 tins", "1.5 pieces": an amount in the ingredient's own unit. */
    fun amount(ing: Ingredient, amt: Double): String {
        val n = if (amt % 1.0 == 0.0) amt.toInt().toString() else "%.1f".format(java.util.Locale.UK, amt)
        return when (ing.unit) { "g", "ml" -> "${Math.round(amt)} ${ing.unit}"; "pc" -> Math.ceil(amt).toInt().let { if (it == 1) "1 piece" else "$it pieces" }; "tin" -> "$n ${if (amt == 1.0) "tin" else "tins"}"; else -> "$n ${ing.unit}" }
    }

    /** The short, friendly name a recipe uses for an ingredient ("chickpeas", "yoghurt"). */
    fun recipeName(id: String): String = json.optJSONObject("recipeNames")?.optString(id)?.ifEmpty { null }
        ?: (ingredients[id]?.name ?: id).replace(Regex("\\s*\\(.*\\)\\s*$"), "").lowercase().removePrefix("frozen ").removeSuffix(", tin")

    /** An amount on a recipe's ingredient line: "130 g", "½ tin", "¼ lemon", "3 eggs". */
    fun recipeAmount(id: String, v: Double): String {
        val unit = ingredients[id]?.unit ?: ""
        if (unit == "g" || unit == "ml") return "${maxOf(5L, Math.round(v / 5) * 5)} $unit"
        val whole = kotlin.math.floor(v + 1e-6).toInt(); val rest = v - whole
        val frac = if (rest < 0.08) "" else listOf(0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾").minBy { kotlin.math.abs(it.first - rest) }.second
        val num = ((if (whole == 0) "" else whole.toString()) + frac).ifEmpty { "1" }
        if (unit == "tin") return "$num tin"
        val noun = when (id) { "eggs" -> if (v > 1) "eggs" else "egg"; "bread" -> if (v > 1) "slices" else "slice"; "lemon" -> "lemon"; "cucumber" -> "cucumber"; "fruit" -> ""; "wraps" -> if (v > 1) "wraps" else "wrap"; "buns" -> if (v > 1) "rolls" else "roll"; else -> null }
        return if (noun.isNullOrEmpty()) num else "$num $noun"
    }

    /** How to cut an ingredient for this dish: the dish's own instruction, else the usual one; empty when there is none. */
    fun cut(dish: Dish, id: String): String = dish.cut[id] ?: json.optJSONObject("cut")?.optString(id).orEmpty()

    /** A recipe step with its {ingredient} and {cook:ingredient} placeholders filled in, as the web app words them. */
    fun step(text: String): String {
        val cook = json.optJSONObject("cook")
        return Regex("\\{(cook:)?(\\w+)\\}").replace(text) { m ->
            val id = m.groupValues[2]
            if (m.groupValues[1].isNotEmpty()) cook?.optString(id)?.ifEmpty { null } ?: "until cooked"      // {cook:chicken}: how long that ingredient takes
            else if (id in ingredients) recipeName(id) else m.value
        }
    }
}

data class GoalPhase(val name: String, val from: Int, val to: Int, val steps: Int, val strength: String, val cardio: List<String>, val focus: String)

data class GoalPlan(val start: String, val weeks: Int, val goalKg: Float, val recovery: Int, val targets: List<Float>, val phases: List<GoalPhase>, val routineId: String, val trainingDays: List<Int>, val startKg: Float = 0f) {
    /** Week number for [day]: 0 before the start, weeks + 1 after the end. */
    fun weekOf(day: String): Int = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(day)).let { if (it < 0) 0 else minOf(weeks + 1, (it / 7).toInt() + 1) }
    fun phase(week: Int): GoalPhase? = phases.firstOrNull { week in it.from..it.to }
    fun target(week: Int): Float = targets[(week - 1).coerceIn(0, targets.size - 1)]
}

/** The fixed times of a day in the routine, and the key each one is ticked under ("<day>|rt:<key>" = 1). */
val MEAL_TIMES = mapOf("Breakfast" to "08:00", "Lunch" to "13:00", "Snack" to "16:30", "Dinner" to "19:30")
