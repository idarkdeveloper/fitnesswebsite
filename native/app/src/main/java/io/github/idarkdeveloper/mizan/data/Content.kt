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
    val whenText get() = whenAt(at)
    fun whenAt(time: String?) = time?.let { it + (if (note.isEmpty()) "" else " · $note") + (if (pack) " · lunchbox" else "") }.orEmpty()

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

/** [pack]: the shop pack as (size in the unit, label), for "2 × 400 g pack" hints. */
data class Ingredient(val id: String, val name: String, val section: String, val unit: String, val pack: Pair<Double, String>? = null)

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

    /** The stick figure and colour of an exercise (the web app's POSES and CAT_HUE); null for a single step or an unknown id. */
    fun art(id: String): ExerciseArt? = arts[id]
    private val arts: Map<String, ExerciseArt> by lazy {
        val all = json.getJSONObject("art")
        all.keys().asSequence().associateWith { id ->
            val a = all.getJSONObject(id)
            fun floats(x: org.json.JSONArray) = List(x.length()) { x.getDouble(it).toFloat() }
            fun rows(key: String) = a.optJSONArray(key)?.let { r -> List(r.length()) { floats(r.getJSONArray(it)) } }.orEmpty()
            ExerciseArt(a.getInt("hue").toFloat(), floats(a.getJSONArray("head")), rows("lines"), rows("db"), a.optJSONArray("bar")?.let { floats(it) }, a.optString("path"),
                a.has("ground"), a.has("bars"), a.has("pole"), a.has("bench"))
        }
    }

    /** Exercise ladders and routines; needs the [store] for your progress. */
    fun training(store: Store): Training = cached ?: Training(store, json).also { cached = it }
    private var cached: Training? = null

    /** Care routines; needs the [store] for your shift. */
    fun care(store: Store): Care = cachedCare ?: Care(store, json).also { cachedCare = it }
    private var cachedCare: Care? = null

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
        o.keys().asSequence().associateWith { id -> o.getJSONObject(id).let { i -> Ingredient(id, i.getString("name"), i.getString("section"), i.getString("unit"), i.optJSONArray("pack")?.let { p -> p.getDouble(0) to p.getString(1) }) } }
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

    /** Where you can say you are: assets/places.txt. Takes a moment the first time, so ask off the main thread. */
    val places: List<Place> by lazy { parsePlaces(context.assets.open("places.txt").bufferedReader().use { it.readText() }) }

    /** Prayer calculation methods, from the web app's prayer.js. */
    val prayer: PrayerData by lazy { PrayerData(json.getJSONObject("prayer")) }

    val shifts: Map<String, ShiftInfo> by lazy { ShiftInfo.read(json.getJSONObject("shifts")) }

    /** The web app's plan generator, with its pools and stand-in tables. */
    val planner: MealPlanner by lazy { MealPlanner(json.getJSONObject("gen")) { dishes[it]?.ing?.keys.orEmpty() } }

    /** The week plan for your settings (foods you don't eat, bread choice), before shifts and stand-ins. */
    fun weekPlan(monday: String, store: Store) = planner.weekPlan(monday, store.dislikes(), store.breadKind())

    private val keep by lazy { json.getJSONObject("keep") }
    val keepSections: Set<String> by lazy { keep.getJSONArray("sections").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }
    val keepItems: Set<String> by lazy { keep.getJSONArray("items").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } }
    val carryWeeks: Int by lazy { keep.getInt("weeks") }

    /* Things you bought that are on no list ("Other…"), registered under "x:<week>:<ingredient>" as the web app does. */
    private val customIng = java.util.concurrent.ConcurrentHashMap<String, Ingredient>()
    private val customSwap = java.util.concurrent.ConcurrentHashMap<String, SwapInfo>()

    /** The last answers of [untickedFor], and what they were worked out from. */
    internal val unticked = java.util.concurrent.atomic.AtomicReference("" to java.util.concurrent.ConcurrentHashMap<String, List<String>>())

    fun ingredient(id: String): Ingredient? = ingredients[id] ?: customIng[id]
    fun swapInfo(id: String): SwapInfo? = planner.swap[id] ?: customSwap[id]

    /** Register something of your own standing in for [base]; kcal and protein per 100 g (or per piece / tin), else the original's. */
    fun registerCustom(id: String, base: String, name: String, kcal: Double?, protein: Double?) {
        val b = ingredients[base] ?: return
        customIng[id] = Ingredient(id, name, b.section, b.unit)
        fun perUnit(v: Double?) = v?.let { if (b.unit == "g" || b.unit == "ml") it / 100 else it }
        val sw = planner.swap[base]
        val short = if (name.length > 18) name.take(18).trim() else name
        customSwap[id] = SwapInfo(short.replaceFirstChar { it.uppercaseChar() }, perUnit(kcal) ?: sw?.kcal ?: 0.0, perUnit(protein) ?: sw?.protein ?: 0.0, sw?.portion ?: 1.0)
    }

    /** A dish with stand-ins applied (subs = ingredient -> stand-in): new name, kcal, protein, nutrients and ingredients. */
    fun dishWith(id: String, subs: Map<String, String>?): Dish? {
        val d = dishes[id] ?: return null
        if (subs == null) return d
        val hit = d.ing.keys.filter { subs[it] != null && subs[it] != it }
        if (hit.isEmpty()) return d
        var kcal = d.kcal.toDouble(); var protein = d.protein.toDouble()
        val ings = LinkedHashMap(d.ing)
        for (ing in hit) {
            val to = subs.getValue(ing); val a = ings.getValue(ing); val b = swapAmount(ing, to, a)
            val from = swapInfo(ing); val into = swapInfo(to)
            if (from != null && into != null) { kcal += b * into.kcal - a * from.kcal; protein += b * into.protein - a * from.protein }
            ings.remove(ing); ings[to] = (ings[to] ?: 0.0) + b
        }
        var name = d.name
        val template = planner.role[id]
        name = if (template != null) Regex("\\{(\\w+)\\}").replace(template) { m ->
            val ing = m.groupValues[1]; val w = swapInfo(subs[ing] ?: ing)?.short ?: ing
            if (m.range.first == 0) w else w.lowercase()                   // capital only at the start of the name
        } else "$name (with ${hit.joinToString(", ") { swapInfo(subs.getValue(it))?.short?.lowercase() ?: subs.getValue(it) }})"
        var serving = d.serving
        if (serving.any { it.isDigit() } && hit.any { serving.contains(plainNumber(d.ing.getValue(it))) }) serving = "1 portion"
        val k = maxOf(0, (Math.round(kcal / 5) * 5).toInt()); val p = maxOf(0, Math.round(protein).toInt())
        val ratio = if (d.kcal != 0) k.toDouble() / d.kcal else 1.0
        return d.copy(name = name, serving = serving, kcal = k, protein = p, ing = ings, nut = planner.nutRows[id]?.let { nutFrom(k, p, it[0] * ratio, it[1] * ratio, it[2], it[3]) })
    }

    /** Full label nutrients from kcal, protein and an estimate of fat, saturates, sugar and salt (the web app's nutFrom). */
    private fun nutFrom(kcal: Int, protein: Int, fat: Double, sat: Double, sugar: Double, salt: Double): JSONObject {
        val carbs = round1(maxOf(0.0, (kcal - 4 * protein - 9 * fat) / 4))
        return JSONObject().put("fat", fat).put("sat", minOf(sat, fat)).put("carbs", carbs).put("sugar", minOf(sugar, carbs)).put("salt", salt)
    }

    /** The dishes as they are cooked in the week of [day], with that week's stand-ins. */
    fun dishesFor(day: String, store: Store): Map<String, Dish> {
        val subs = subsFor(store, mondayOf(day)) ?: return dishes
        return dishes.keys.associateWith { dishWith(it, subs)!! }
    }

    /** What is eaten at dinner on [day]: on an evening shift that is the lunch dish (cooked once, packed for the break). */
    private fun dinnerItems(store: Store, day: String): List<Item> {
        val slot = if (store.shiftOn(day) == "evening") "Lunch" else "Dinner"
        return weekPlan(mondayOf(day), store)[LocalDate.parse(day).dayOfWeek.value - 1].first { it.first == slot }.second
    }

    /**
     * The planned meals of [day], in eating order, with the same changes as the web app (dayInfo): an evening shift eats
     * lunch's dish again at dinner and drops tea from the snack, a morning shift takes last night's dinner for lunch, the
     * meals are timed around the shift, and what you noted on the grocery list changes the dishes. [raw] leaves that
     * last part out: the plan as generated, which is what the grocery list is built from.
     */
    fun meals(day: String, store: Store, raw: Boolean = false): List<PlannedMeal> {
        val monday = mondayOf(day)
        val subs = if (raw) null else subsFor(store, monday)
        val shift = store.shiftOn(day)
        val base = weekPlan(monday, store)[LocalDate.parse(day).dayOfWeek.value - 1].map { (slot, items) ->
            slot to when {
                shift == "evening" && slot == "Dinner" -> dinnerItems(store, day)
                shift == "morning" && slot == "Lunch" -> dinnerItems(store, LocalDate.parse(day).minusDays(1).toString())
                shift == "evening" && slot == "Snack" && items.any { it.first !in DRINKS } -> items.filter { it.first !in DRINKS }
                else -> items
            }
        }
        val blocked = if (raw) emptyList() else blockedFor(store, monday)
        var meals = base.map { (slot, items) -> PlannedMeal(slot, swapBlocked(items, store, monday, blocked, subs).mapNotNull { (id, n) -> dishWith(id, subs)?.let { it to n } }) }
        shifts[shift]?.let { s ->
            meals = s.order.mapNotNull { slot -> meals.firstOrNull { it.slot == slot } }
                .map { m -> s.at[m.slot]?.let { m.copy(at = it.at, pack = it.pack, note = it.note) } ?: m }
        }
        return meals
    }

    /** Dishes that cook the same way with a different protein: a swapped dish borrows the matching one's method. */
    val recipeStyles: List<Map<String, String>> by lazy { json.getJSONArray("recipeStyles").objects().map { o -> o.keys().asSequence().associateWith { o.getString(it) } } }

    /** The short, friendly name a recipe uses for an ingredient ("chickpeas", "yoghurt"). */
    fun recipeName(id: String): String = json.optJSONObject("recipeNames")?.optString(id)?.ifEmpty { null }
        ?: (ingredient(id)?.name ?: id).replace(Regex("\\s*\\(.*\\)\\s*$"), "").lowercase().removePrefix("frozen ").removeSuffix(", tin")

    /** An amount on a recipe's ingredient line: "130 g", "½ tin", "¼ lemon", "3 eggs". */
    fun recipeAmount(id: String, v: Double): String {
        val unit = ingredient(id)?.unit ?: ""
        if (unit == "g" || unit == "ml") return "${maxOf(5L, Math.round(v / 5) * 5)} $unit"
        val whole = kotlin.math.floor(v + 1e-6).toInt(); val rest = v - whole
        val frac = if (rest < 0.08) "" else listOf(0.25 to "¼", 1.0 / 3 to "⅓", 0.5 to "½", 2.0 / 3 to "⅔", 0.75 to "¾").minBy { kotlin.math.abs(it.first - rest) }.second
        val num = ((if (whole == 0) "" else whole.toString()) + frac).ifEmpty { "1" }
        if (unit == "tin") return "$num tin"
        val noun = when (id) { "eggs" -> if (v > 1) "eggs" else "egg"; "bread" -> if (v > 1) "slices" else "slice"; "lemon" -> "lemon"; "cucumber" -> "cucumber"; "fruit" -> ""; "wraps" -> if (v > 1) "wraps" else "wrap"; "buns" -> if (v > 1) "rolls" else "roll"; else -> null }
        return if (noun.isNullOrEmpty()) num else "$num $noun"
    }

    /**
     * The recipe of dish [id] for [portions] servings, with stand-ins applied (the web app's recipeSheet): a swapped
     * protein borrows the method of the dish built around it, and anything that method leaves out is added as a step.
     */
    fun recipe(id: String, portions: Double, subs: Map<String, String>?): Recipe? {
        val base = dishes[id] ?: return null
        val s = subs.orEmpty()
        val dish = dishWith(id, subs)!!
        val swapped = base.ing.keys.filter { s[it] != null }
        var rid = id
        for (i in swapped) for (st in recipeStyles) if (id in st.values) st[s[i]]?.let { rid = it }
        val r = dishes[rid]?.takeIf { it.steps.isNotEmpty() } ?: base
        if (r.steps.isEmpty()) return null
        val steps = r.steps.map { step(it, s) }.toMutableList()
        if (rid != id) {                                                  // borrowed method: mention anything it leaves out
            val said = r.steps.flatMap { t -> Regex("\\{(?:cook:)?(\\w+)\\}").findAll(t).map { it.groupValues[1] }.toList() }.map { s[it] ?: it }.toSet()
            val left = dish.ing.keys.filter { it != "oil" && it !in said }
            if ("curd" in left) steps.add("Off the heat, stir in the yoghurt so it doesn't split.")
            val rest = left.filter { it != "curd" }
            if (rest.isNotEmpty()) steps.add("Add the ${rest.joinToString(" and ") { recipeName(it) }} along with the onions.")
        }
        val cuts = json.optJSONObject("cut")
        val lines = dish.ing.map { (ing, v) ->
            val cut = (if (s[ing] == null) r.cut[ing] else null) ?: cuts?.optString(s[ing] ?: ing).orEmpty()
            RecipeLine(recipeAmount(ing, v * portions), ingredient(ing)?.name ?: ing, cut)
        }
        return Recipe(dish, swapped.map { "${recipeName(s.getValue(it))} instead of ${recipeName(it)}" }, lines, r.spices, steps, r.time, step(r.tip, s))
    }

    /** A recipe step with its {ingredient} and {cook:ingredient} placeholders filled in, as the web app words them. */
    fun step(text: String, subs: Map<String, String> = emptyMap()): String {
        val cook = json.optJSONObject("cook")
        return Regex("\\{(cook:)?(\\w+)\\}").replace(text) { m ->
            val id = m.groupValues[2]
            if (m.groupValues[1].isNotEmpty()) cook?.optString(subs[id] ?: id)?.ifEmpty { null } ?: "until cooked"      // {cook:chicken}: how long that ingredient takes
            else if (ingredient(id) != null) recipeName(subs[id] ?: id) else m.value
        }
    }
}

/** One line of a recipe's ingredients. */
data class RecipeLine(val amount: String, val name: String, val cut: String)

/** A recipe as shown: [swaps] are "turkey mince instead of chicken" notes, [time] in minutes. */
data class Recipe(val dish: Dish, val swaps: List<String>, val lines: List<RecipeLine>, val spices: String, val steps: List<String>, val time: Int?, val tip: String)

/** A figure on a 160 x 100 canvas: [lines] are x,y pairs, [weights] dumbbells; the flags are what it stands, hangs or lies on. */
data class ExerciseArt(
    val hue: Float, val head: List<Float>, val lines: List<List<Float>>, val weights: List<List<Float>>, val bar: List<Float>?, val path: String,
    val ground: Boolean, val bars: Boolean, val pole: Boolean, val bench: Boolean,
)

data class GoalPhase(val name: String, val from: Int, val to: Int, val steps: Int, val strength: String, val cardio: List<String>, val focus: String)

/** Your own weight plan: weekly targets and phases. Week numbers start at 1; [trainingDays] counts Sunday as 0. */
data class GoalPlan(val start: String, val weeks: Int, val goalKg: Float, val recovery: Int, val targets: List<Float>, val phases: List<GoalPhase>, val trainingDays: List<Int>, val startKg: Float,
    /** Words for when the plan ends, when the goal is reached, and what to eat. */ val by: String, val later: String, val food: String) {
    /** Week number for [day]: 0 before the start, weeks + 1 after the end. */
    fun weekOf(day: String): Int = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(start), LocalDate.parse(day)).let { if (it < 0) 0 else minOf(weeks + 1, (it / 7).toInt() + 1) }
    fun phase(week: Int): GoalPhase? = phases.firstOrNull { week in it.from..it.to }
    fun target(week: Int): Float = targets[(week - 1).coerceIn(0, targets.size - 1)]
}

/** The plan kept in your own data (life "goalplan"), as goalPlan() in app.js reads it; null when there is none. The app only reads it. */
fun Store.goalPlan(): GoalPlan? = life("goalplan")?.let { g ->
    runCatching {
        fun ints(o: JSONObject, key: String) = o.optJSONArray(key)?.let { a -> (0 until a.length()).map { a.getInt(it) } }.orEmpty()
        LocalDate.parse(g.getString("start"))
        val targets = g.getJSONArray("targets").let { a -> (0 until a.length()).map { a.getDouble(it).toFloat() } }
        val phases = g.getJSONArray("phases").objects().map { ph -> GoalPhase(ph.getString("name"), ph.getInt("from"), ph.getInt("to"), ph.getInt("steps"), ph.str("strength"),
            ph.optJSONArray("cardio")?.let { a -> (0 until a.length()).map { a.getString(it) } }.orEmpty(), ph.str("focus")) }
        GoalPlan(g.getString("start"), g.getInt("weeks"), g.getDouble("goalKg").toFloat(), g.optInt("recovery"), targets, phases, ints(g, "trainingDays"),
            g.getDouble("startKg").toFloat(), g.str("by"), g.str("later"), g.str("food")).takeIf { it.weeks > 0 && targets.size >= it.weeks && phases.isNotEmpty() }
    }.getOrNull()
}

/** The fixed times of a day in the routine, and the key each one is ticked under ("<day>|rt:<key>" = 1). */
val MEAL_TIMES = mapOf("Breakfast" to "08:00", "Lunch" to "13:00", "Snack" to "16:30", "Dinner" to "19:30")
