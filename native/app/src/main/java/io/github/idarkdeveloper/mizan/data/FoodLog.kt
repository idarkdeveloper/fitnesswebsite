package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * The food log and the daily targets, with the web app's rules and shapes:
 *   meals: { id, day, at, name, kcal, protein?, fat?, sat?, carbs?, sugar?, salt? }   (web state.meals)
 *   foods: id -> { name, kcal, protein?, fat?, ... }                                  (web state.foods, "My foods")
 * A planned meal counts as eaten when a logged food's name starts with "<Slot>:". The tick "rt:meal:<slot>" that the
 * routine, the garden and the widget read is kept in step with that.
 */

val MEAL_SLOTS = listOf("Breakfast", "Lunch", "Dinner", "Snack")

private fun slotOf(name: String): String? = MEAL_SLOTS.firstOrNull { name.startsWith("$it:") }

fun Store.foodOn(day: String): List<JSONObject> = mealLog.filter { it.str("day") == day }

fun Store.planLogged(day: String, slot: String): Boolean = mealLog.any { it.str("day") == day && it.str("name").startsWith("$slot:") }

fun newMealId(): String = "m" + java.util.UUID.randomUUID().toString().replace("-", "").take(12)

/** Log something eaten on [day]; returns its id. */
fun Store.addFood(day: String, name: String, kcal: Double, protein: Double? = null, nut: JSONObject? = null): String {
    val id = newMealId()
    var m = obj("id" to id, "day" to day, "at" to Instant.now().truncatedTo(ChronoUnit.MILLIS).toString(), "name" to name, "kcal" to Math.round(kcal))
    if (protein != null && protein != 0.0) m = m.with("protein" to round1(protein))
    nutOf(nut)?.let { n -> for (k in n.keys()) m.put(k, n.getDouble(k)) }
    changeMealLog(mealLog + m)
    slotOf(name)?.let { set(day, "rt:meal:$it", 1f) }
    return id
}

/** Delete a logged food; returns where it was and what it was, for Undo. */
fun Store.removeFood(id: String): Pair<Int, JSONObject>? {
    val i = mealLog.indexOfFirst { it.str("id") == id }
    if (i < 0) return null
    val m = mealLog[i]
    changeMealLog(mealLog.filterIndexed { j, _ -> j != i })
    gone("meals:$id")
    slotOf(m.str("name"))?.let { if (!planLogged(m.str("day"), it)) set(m.str("day"), "rt:meal:$it", null) }
    return i to m
}

/** Put a deleted food back where it was, under a new id (as the web app does, so a synced delete cannot drop it again). */
fun Store.restoreFood(at: Int, meal: JSONObject) {
    changeMealLog(mealLog.toMutableList().apply { add(minOf(at, size), meal.with("id" to newMealId())) })
    slotOf(meal.str("name"))?.let { set(meal.str("day"), "rt:meal:$it", 1f) }
}

/** Log a planned meal as eaten: "Lunch: <dishes>", with its kcal, protein and nutrients. */
fun Store.logPlanned(day: String, meal: PlannedMeal): String =
    addFood(day, "${meal.slot}: ${meal.title}".take(120), meal.dishes.sumOf { it.first.kcal * it.second }, meal.dishes.sumOf { it.first.protein * it.second }, meal.nutrients())

/** Take a planned meal back: the latest log entry of that slot goes, and its tick with the last one. */
fun Store.unlogPlanned(day: String, slot: String): Pair<Int, JSONObject>? {
    val m = mealLog.lastOrNull { it.str("day") == day && it.str("name").startsWith("$slot:") }
    if (m == null) { set(day, "rt:meal:$slot", null); return null }     // ticked before there was a food log
    return removeFood(m.str("id"))
}

/** "Same as yesterday": copy all of the previous day's food to [day]; returns the new ids. */
fun Store.repeatDay(day: String): List<String> = foodOn(LocalDate.parse(day).minusDays(1).toString()).map { m ->
    addFood(day, m.str("name"), m.optDouble("kcal", 0.0), m.optDouble("protein").takeIf { !it.isNaN() }, m)
}

/* ---------- My foods ---------- */

/** The starter foods, once. [quick] comes from the content file (the web app's QUICK lists). */
fun Store.seedFoods(quick: List<Pair<String, JSONObject>>) {
    if (foodsSeeded) return
    if (lastImport > 0) { markFoodsSeeded(); return }     // "My foods" came from the account: don't add back what was removed there
    for ((id, f) in quick) if (id !in savedFoods) foodPut(id, f)
    markFoodsSeeded()
}

/** Recently logged foods that are not saved and not plan meals: the last 6 different ones. */
fun Store.recentFoods(): List<JSONObject> {
    val saved = savedFoods.values.map { it.str("name").lowercase() }.toSet()
    val planned = Regex("^(breakfast|lunch|snack|dinner):", RegexOption.IGNORE_CASE)
    return mealLog.sortedByDescending { it.str("at") }.filter { !planned.containsMatchIn(it.str("name")) && it.str("name").lowercase() !in saved }
        .distinctBy { it.str("name").lowercase() }.take(6)
}

/* ---------- Targets (Mifflin–St Jeor, adjusted by your own logs) ---------- */

private const val KCAL_PER_KG = 7700.0

data class Targets(val kcal: Int, val protein: Int, val tdee: Double, val formula: Double, val learned: Learned?)

/** What your own logs say you burn: from [days] logged days and [weighIns] weigh-ins. */
data class Learned(val tdee: Double, val eaten: Double, val slope: Double, val days: Int, val weighIns: Int)

/** Weigh-ins between two days, oldest first. Stored as floats; read back through their text so 112.7 stays 112.7. */
private fun Store.weights(from: String, to: String): List<Pair<String, Double>> = series("weight", from, to).map { it.first to it.second.toString().toDouble() }

fun Store.learnedBurn(day: String): Learned? {
    val d = LocalDate.parse(day); val start = d.minusDays(21); val end = d.minusDays(1)
    val intake = mealLog.filter { it.str("day") >= start.toString() && it.str("day") <= end.toString() }
        .groupBy { it.str("day") }.values.map { l -> l.sumOf { it.optDouble("kcal", 0.0) } }.filter { it >= 800 }
    val w = weights(start.toString(), end.toString())
    if (intake.size < 10 || w.size < 6) return null
    val t = w.map { ChronoUnit.DAYS.between(start, LocalDate.parse(it.first)).toDouble() }
    if (t.last() - t.first() < 10) return null
    val mt = t.average(); val mw = w.map { it.second }.average()
    val slope = t.indices.sumOf { (t[it] - mt) * (w[it].second - mw) } / t.sumOf { (it - mt) * (it - mt) }    // kg per day
    val eaten = intake.average()
    return Learned(eaten - slope * KCAL_PER_KG, eaten, slope, intake.size, w.size)
}

/** The daily calorie and protein target, or null until sex, age, height and a weight are known. */
fun Store.targets(day: String): Targets? {
    val p = hp()
    val from = LocalDate.parse(day).minusDays(6).toString()
    val weight = weights(from, day).map { it.second }.takeIf { it.isNotEmpty() }?.average() ?: weights("0000", day).lastOrNull()?.second
    val sex = p.str("sex"); val age = p.optDouble("age", 0.0); val height = p.optDouble("height", 0.0)
    if (sex.isEmpty() || age == 0.0 || height == 0.0 || weight == null || weight == 0.0) return null
    val female = sex == "female"
    val bmr = 10 * weight + 6.25 * height - 5 * age + (if (female) -161 else 5)
    val formula = bmr * (p.optDouble("activity", 0.0).takeIf { it > 0 } ?: 1.375)
    val learned = if (p.has("adaptive") && !p.optBoolean("adaptive")) null else learnedBurn(day)
    val measured = learned?.tdee?.coerceIn(formula * 0.75, formula * 1.25)
    val tdee = if (measured == null) formula else if (learned.days >= 14) measured else (formula + measured) / 2
    val goal = goalWeight?.toString()?.toDouble()
    val losing = goal != null && goal < weight - 0.2
    val rate = if (losing) p.optDouble("rate", 0.0).takeIf { it > 0 } ?: 0.5 else 0.0
    val floor = if (female) 1200.0 else 1500.0
    val raw = tdee - (rate * KCAL_PER_KG) / 7
    return Targets((Math.round(maxOf(floor, raw) / 10) * 10).toInt(), Math.round(1.6 * (goal ?: weight)).toInt(), tdee, formula, learned)
}

/* ---------- What a day adds up to ---------- */

/** Totals of a day's food. [missing] items have no fat, carbs or salt details. */
data class DayTotals(val kcal: Double, val protein: Double, val nut: Map<String, Double>, val count: Int, val missing: Int) {
    fun of(key: String): Double = if (key == "protein") protein else nut[key] ?: 0.0
}

fun Store.dayTotals(day: String): DayTotals {
    val meals = foodOn(day)
    val nut = NUT_KEYS.associateWith { 0.0 }.toMutableMap()
    var missing = 0
    for (m in meals) {
        val n = nutOf(m)
        if (n == null) { missing++; continue }
        for (k in NUT_KEYS) nut[k] = nut.getValue(k) + n.optDouble(k, 0.0)
    }
    return DayTotals(meals.sumOf { it.optDouble("kcal", 0.0) }, meals.sumOf { it.optDouble("protein", 0.0) }, nut, meals.size, missing)
}

/** Daily reference amounts: the EU label values for 2,000 kcal, scaled to your calorie target; salt stays 6 g. */
fun nutReference(t: Targets?): Map<String, Int> {
    val f = (t?.kcal ?: 2000) / 2000.0
    fun r(v: Int) = Math.round(v * f).toInt()
    return mapOf("protein" to (t?.protein ?: 50), "fat" to r(70), "sat" to r(20), "carbs" to r(260), "sugar" to r(90), "salt" to 6)
}

/** Protein-first extras that bring a planned day up to your targets (the web app's topUps). */
fun topUps(meals: List<PlannedMeal>, t: Targets?, dishes: Map<String, Dish>): List<Pair<Dish, Double>> {
    if (t == null) return emptyList()
    var gap = (t.kcal - meals.sumOf { m -> m.dishes.sumOf { it.first.kcal * it.second } }).toDouble()
    var pgap = (t.protein - meals.sumOf { m -> m.dishes.sumOf { it.first.protein * it.second } }).toDouble()
    val out = mutableListOf<Pair<Dish, Double>>()
    fun add(id: String, n: Double) { val d = dishes[id] ?: return; out += d to n; gap -= d.kcal * n; pgap -= d.protein * n }
    if (pgap >= 25 && gap >= 250) add("tikka", 1.0)
    if (pgap >= 8 && gap >= 150) add("boiled2", 1.0)
    if (pgap >= 4 && gap >= 90) add("curd", 1.0)
    val roti = minOf(3.0, kotlin.math.floor(gap / 110))
    if (roti > 0) add("roti", roti)
    return out
}
