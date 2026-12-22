package io.github.idarkdeveloper.mizan.data

import android.content.Context
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** One planned meal of a day: its slot ("Breakfast") and the dishes on the plate, with portions. */
data class PlannedMeal(val slot: String, val dishes: List<Pair<Dish, Double>>) {
    val kcal get() = dishes.sumOf { it.first.kcal * it.second }.toInt()
    val protein get() = dishes.sumOf { it.first.protein * it.second }.toInt()
    val title get() = dishes.joinToString(" + ") { (d, n) -> if (n == 1.0) d.name else "${if (n % 1.0 == 0.0) n.toInt().toString() else n.toString()} × ${d.name}" }
}

data class Dish(
    val id: String, val name: String, val serving: String, val kcal: Int, val protein: Int, val ing: Map<String, Double>,
    val time: Int?, val spices: String, val steps: List<String>, val tip: String,
)

data class Ingredient(val id: String, val name: String, val section: String, val unit: String)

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
                g.optString("routineId"), g.optJSONArray("trainingDays")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: emptyList())
        }
    }

    /** Where the account lives: the Supabase project URL and its public key. */
    val syncUrl: String by lazy { json.optJSONObject("sync")?.optString("url").orEmpty() }
    val syncKey: String by lazy { json.optJSONObject("sync")?.optString("key").orEmpty() }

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
                d.optJSONArray("steps")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList(), d.optString("tip"))
        }
    }

    fun mondayOf(day: String): String = LocalDate.parse(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

    /** The planned meals of [day], in eating order; empty when the plan does not cover that week. */
    fun meals(day: String): List<PlannedMeal> {
        val week = json.getJSONObject("plans").optJSONArray(mondayOf(day)) ?: return emptyList()
        val slots = week.getJSONArray(LocalDate.parse(day).dayOfWeek.value - 1)
        return (0 until slots.length()).map { i ->
            val s = slots.getJSONArray(i); val list = s.getJSONArray(1)
            PlannedMeal(s.getString(0), (0 until list.length()).mapNotNull { k -> list.getJSONArray(k).let { p -> dishes[p.getString(0)]?.let { it to p.getDouble(1) } } })
        }
    }

    /** What the week of [day] needs, summed over every planned dish: ingredient -> amount, grouped by shop section. */
    fun grocery(day: String): List<Pair<String, List<Pair<Ingredient, Double>>>> {
        val monday = LocalDate.parse(mondayOf(day)); val total = mutableMapOf<String, Double>()
        for (i in 0..6) meals(monday.plusDays(i.toLong()).toString()).forEach { m -> m.dishes.forEach { (d, n) -> d.ing.forEach { (id, amt) -> total[id] = (total[id] ?: 0.0) + amt * n } } }
        return sections.mapNotNull { s -> total.mapNotNull { (id, amt) -> ingredients[id]?.takeIf { it.section == s }?.let { it to amt } }.sortedBy { it.first.name }.takeIf { it.isNotEmpty() }?.let { s to it } }
    }

    /** "250 g", "2 tins", "1.5 pieces": an amount in the ingredient's own unit. */
    fun amount(ing: Ingredient, amt: Double): String {
        val n = if (amt % 1.0 == 0.0) amt.toInt().toString() else "%.1f".format(java.util.Locale.UK, amt)
        return when (ing.unit) { "g", "ml" -> "${Math.round(amt)} ${ing.unit}"; "pc" -> Math.ceil(amt).toInt().let { if (it == 1) "1 piece" else "$it pieces" }; "tin" -> "$n ${if (amt == 1.0) "tin" else "tins"}"; else -> "$n ${ing.unit}" }
    }

    /** A recipe step with its {ingredient} placeholders filled in for [portions]. */
    fun step(dish: Dish, text: String, portions: Double = 1.0): String {
        val cook = json.optJSONObject("cook")
        return Regex("\\{(cook:)?(\\w+)\\}").replace(text) { m ->
            val id = m.groupValues[2]
            if (m.groupValues[1].isNotEmpty()) cook?.optString(id)?.ifEmpty { null } ?: "until cooked"      // {cook:chicken}: how long that ingredient takes
            else { val ing = ingredients[id]; val amt = dish.ing[id]
                if (ing == null) id else { val name = ing.name.substringBefore(" (").lowercase(); if (amt == null) name else "${amount(ing, amt * portions)} $name" } }
        }
    }
}

data class GoalPhase(val name: String, val from: Int, val to: Int, val steps: Int, val strength: String, val cardio: List<String>, val focus: String)

data class GoalPlan(val start: String, val weeks: Int, val goalKg: Float, val recovery: Int, val targets: List<Float>, val phases: List<GoalPhase>, val routineId: String, val trainingDays: List<Int>) {
    /** Week number for [day]: 0 before the start, weeks + 1 after the end. */
    fun weekOf(day: String): Int = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(day)).let { if (it < 0) 0 else minOf(weeks + 1, (it / 7).toInt() + 1) }
    fun phase(week: Int): GoalPhase? = phases.firstOrNull { week in it.from..it.to }
    fun target(week: Int): Float = targets[(week - 1).coerceIn(0, targets.size - 1)]
}

/** The fixed times of a day in the routine, and the key each one is ticked under ("<day>|rt:<key>" = 1). */
val MEAL_TIMES = mapOf("Breakfast" to "08:00", "Lunch" to "13:00", "Snack" to "16:30", "Dinner" to "19:30")
