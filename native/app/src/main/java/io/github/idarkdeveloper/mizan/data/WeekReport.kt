package io.github.idarkdeveloper.mizan.data

import java.time.LocalDate
import java.util.Locale

/**
 * The weekly report (the web app's plus.js week(), focus(), reportBanner() and the sentences of viewReport()).
 * Everything is worked out from what is already logged; nothing is stored. [today] is passed in so it can be tested.
 */
data class Habit(val name: String, val n: Int)

/** Numbers of the week that starts on [mon]. Averages use only the days you logged; null when nothing was. */
data class WeekData(
    val mon: String, val n: Int, val over: Boolean, val weight: Double?, val steps: Double?, val sleep: Double?, val water: Double?,
    /** Days with a value, by "weight", "steps", "sleep", "water", "food", "mood". */
    val logged: Map<String, Int>,
    /** Seven values per field ("steps", "sleep", "water"), null where nothing is logged or the day is still to come. */
    val bars: Map<String, List<Double?>>,
    val kcal: Double?, val protein: Double?, val mood: Double?, val habits: List<Habit>, val trained: Int, val planned: Int, val fasts: Int, val prayers: Int,
    /** Today is in this week and its session can still be done. */
    val open: Boolean = false,
)

data class WeekGoals(val steps: Double, val sleep: Double, val water: Double)

/** A small chart: a bar per day with a dashed goal line, and the same in words. */
data class WeekBars(val values: List<Double?>, val goal: Double, val spoken: String)
data class ReportCard(val title: String, val big: String, val sub: String, val bars: WeekBars? = null)

/** One week as the screen shows it. [cards] is empty when nothing was logged. */
data class Report(
    val heading: String, val range: String, val rangeNote: String, val any: Boolean, val focusTitle: String, val focusText: String, val cards: List<ReportCard>,
)

internal val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
private val MOOD_WORDS = listOf("Rough", "Low", "Okay", "Good", "Great")
private val MONTH_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

/** "1 Feb" (the web app's fmtShort without the weekday; Java's own "MMM" would write "Sept"). */
fun dayMonth(day: String): String = LocalDate.parse(day).let { "${it.dayOfMonth} ${MONTH_SHORT[it.monthValue - 1]}" }
/** "Mon 1 Feb", the web app's fmtShort. */
fun webShort(day: String): String = "${DAY_NAMES[LocalDate.parse(day).dayOfWeek.value - 1].take(3)} ${dayMonth(day)}"

fun addDays(day: String, n: Long): String = LocalDate.parse(day).plusDays(n).toString()

/* JavaScript's number formats. */
internal fun jsRound(v: Double): Long = Math.floor(v + 0.5).toLong()
internal fun whole(v: Double): String = "%,d".format(Locale.US, jsRound(v))
/** A number as JavaScript writes it: "2", "2.5". */
internal fun jsNumber(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
private fun litresText(ml: Double): String = jsNumber(jsRound(ml / 10) / 100.0)
private fun sleepWords(min: Double): String = "${Math.floor(min / 60).toLong()}h ${jsRound(min % 60).toString().padStart(2, '0')}m"
private fun oneDecimal(v: Double): String = "%.1f".format(Locale.US, jsRound(v * 10) / 10.0)
private fun plural(n: Int, word: String) = "$n $word${if (n == 1) "" else "s"}"
private fun mean(l: List<Double>): Double? = if (l.isEmpty()) null else l.sum() / l.size

/** The log keeps floats; read them back as the number that was typed (100.3, not 100.30000305). */
private fun Store.number(day: String, field: String): Double? = get(day, field)?.toString()?.toDouble()

/** [planned]: is that day a training day with a session? */
fun weekData(store: Store, mon: String, today: String, planned: (String) -> Boolean): WeekData {
    val all = (0L..6L).map { addDays(mon, it) }
    val days = all.filter { it <= today }
    fun vals(f: String) = all.map { if (it <= today) store.number(it, f) else null }
    fun positive(f: String) = vals(f).filterNotNull().filter { it > 0 }
    val food = days.mapNotNull { k ->
        val m = store.mealLog.filter { it.str("day") == k }
        if (m.isEmpty()) null else m.sumOf { it.optDouble("kcal", 0.0) } to m.sumOf { it.optDouble("protein", 0.0) }
    }
    val moods = days.mapNotNull { k -> store.life("j:$k")?.takeIf { it.has("mood") && !it.isNull("mood") }?.optDouble("mood") }
    val habits = store.lifeList("hab:").map { (id, h) -> Habit(h.str("name"), days.count { store.get(it, "rt:hab:$id") == 1f }) }
    val trainedDays = store.workouts().map { it.day.toString() }.toSet()
    return WeekData(
        mon, days.size, all[6] < today, mean(positive("weight")), mean(positive("steps")), mean(positive("sleep")), mean(positive("water")),
        listOf("weight", "steps", "sleep", "water").associateWith { positive(it).size } + ("food" to food.size) + ("mood" to moods.size),
        listOf("steps", "sleep", "water").associateWith(::vals),
        mean(food.map { it.first }), mean(food.map { it.second }), mean(moods), habits,
        all.count { it in trainedDays }, all.count(planned), days.count { store.get(it, "fast").let { v -> v == 1f || v == 3f } }, days.sumOf { store.prayerCount(it) },
        today in all && planned(today) && today !in trainedDays,
    )
}

/** The one thing to work on: whatever was furthest below its goal. Null when nothing was, or too little is logged. */
fun weekFocus(w: WeekData, goals: WeekGoals): String? {
    val c = mutableListOf<Pair<String, Double>>()
    fun add(id: String, have: Double?, goal: Double) {
        if (have != null && goal > 0 && w.logged.getValue(id) >= 3 && have < goal * 0.95) c += id to have / goal
    }
    add("steps", w.steps, goals.steps)
    add("sleep", w.sleep, goals.sleep)
    add("water", w.water, goals.water)
    if (w.planned > 0 && w.over && w.trained < w.planned) c += "workouts" to w.trained.toDouble() / w.planned
    return c.sortedBy { it.second }.firstOrNull()?.first
}

private val FOCUS = mapOf(
    "steps" to "Steps. One more 15-minute walk a day is about 1,500 steps.",
    "sleep" to "Sleep. Put the phone away 20 minutes earlier each night.",
    "water" to "Water. Drink a glass before each meal: that is up to a litre a day.",
    "workouts" to "Workouts. A short session beats a skipped one: do the first two exercises, then decide.",
)

/** Today's "Your weekly report is ready": on Sunday and Monday, when the week just done has something in it. */
fun reportReady(store: Store, today: String, planned: (String) -> Boolean): Boolean {
    val i = LocalDate.parse(today).dayOfWeek.value - 1        // Monday = 0
    if (i != 6 && i != 0) return false
    val monday = mondayOfDay(today)
    val w = weekData(store, if (i == 6) monday else addDays(monday, -7), today, planned)
    return w.trained > 0 || w.logged.values.any { it >= 2 }
}

/** Weeks back from this one that the report opens on: the last full week, or this one on Sunday. */
fun reportDefault(today: String): Int = if (LocalDate.parse(today).dayOfWeek.value == 7) 0 else -1

/** The report [off] weeks from this one (0 = this week, -1 = last week). */
fun weekReport(store: Store, today: String, off: Int, planned: (String) -> Boolean): Report {
    val mon = addDays(mondayOfDay(today), off * 7L)
    val w = weekData(store, mon, today, planned)
    val p = weekData(store, addDays(mon, -7), today, planned)
    val goals = WeekGoals(store.stepGoal.toDouble(), store.sleepGoal.toDouble(), store.waterGoal.toDouble())
    val heading = when (off) { 0 -> "This week"; -1 -> "Last week"; else -> "Week report" }
    val range = "${dayMonth(mon)} – ${dayMonth(addDays(mon, 6))}"
    val note = if (off == 0 && w.n < 7) "${w.n} of 7 days so far" else "Monday to Sunday"
    val any = w.trained > 0 || w.logged.values.any { it > 0 } || w.habits.any { it.n > 0 }
    if (!any) return Report(heading, range, note, false, "", "", emptyList())

    val foc = weekFocus(w, goals)
    val focusText = foc?.let(FOCUS::getValue)
        ?: if (w.logged.getValue("steps") + w.logged.getValue("sleep") + w.logged.getValue("water") < 6) "Log steps, sleep or water on a few more days, and this page can tell you what to work on."
        else "Everything you logged was at or close to its goal."

    fun diff(a: Double?, b: Double?, unit: String = "", fmt: (Double) -> String): String = when {
        a == null || b == null -> "No week before to compare"
        Math.abs(a - b) < 1e-9 || fmt(Math.abs(a - b)) == fmt(0.0) -> "Same as the week before"
        else -> "${fmt(Math.abs(a - b))}$unit ${if (a > b) "more" else "less"} than the week before"
    }
    fun bars(field: String, goal: Double, what: String, f: (Double) -> String): WeekBars {
        val vals = w.bars.getValue(field)
        return WeekBars(vals, goal, "$what by day: " + vals.mapIndexed { i, v -> "${DAY_NAMES[i]} ${if (v != null && v != 0.0) f(v) else "nothing logged"}" }.joinToString(", "))
    }
    fun logged(k: String) = "${w.logged.getValue(k)} of ${w.n} days logged"

    val cards = mutableListOf<ReportCard>()
    w.weight?.let { kg ->
        val dw = p.weight?.let { kg - it }
        val change = when {
            dw == null -> "No week before to compare"
            Math.abs(dw) < 0.05 -> "Same as the week before"
            else -> "${"%.1f".format(Locale.US, Math.abs(jsRound(dw * 10) / 10.0))} kg ${if (dw < 0) "down" else "up"} from the week before"
        }
        cards += ReportCard("Weight", "${oneDecimal(kg)} kg", "$change · average of ${plural(w.logged.getValue("weight"), "weigh-in")}")
    }
    if (w.planned > 0 || w.trained > 0) cards += ReportCard(
        "Workouts", "${w.trained} of ${w.planned}",
        when {
            w.trained >= w.planned -> "Every planned session done."
            w.over -> "${plural(w.planned - w.trained, "planned session")} missed."
            w.n == 7 -> {
                val missed = w.planned - w.trained - (if (w.open) 1 else 0)
                listOfNotNull(if (missed > 0) "${plural(missed, "planned session")} missed." else null, if (w.open) "Today's is still open." else null).joinToString(" ")
            }
            else -> "${w.planned - w.trained} still to go this week."
        },
    )
    w.steps?.let { cards += ReportCard("Steps", whole(it), "A day · ${diff(it, p.steps, fmt = ::whole)} · ${logged("steps")}", bars("steps", goals.steps, "Steps", ::whole)) }
    w.sleep?.let { cards += ReportCard("Sleep", sleepWords(it), "A night · ${diff(it, p.sleep, " min") { v -> jsRound(v).toString() }} · ${logged("sleep")}", bars("sleep", goals.sleep, "Sleep", ::sleepWords)) }
    w.water?.let { cards += ReportCard("Water", "${litresText(it)} L", "A day · ${diff(it, p.water, " L", ::litresText)} · ${logged("water")}", bars("water", goals.water, "Water") { v -> "${litresText(v)} litres" }) }
    w.kcal?.let { cards += ReportCard("Food", "${whole(it)} kcal", "A day with ${whole(w.protein ?: 0.0)} g protein · ${logged("food")}") }
    w.mood?.let { cards += ReportCard("Mood", MOOD_WORDS.getOrElse(jsRound(it).toInt()) { "" }, "Average of ${plural(w.logged.getValue("mood"), "day")}") }
    if (w.habits.isNotEmpty()) {
        val hs = w.habits.sortedByDescending { it.n }
        val best = hs.first(); val weak = hs.last()
        cards += ReportCard(
            "Your habits", "${hs.sumOf { it.n }} done",
            if (hs.size > 1 && best.n != weak.n) "Best: ${best.name}, ${best.n} of ${w.n} days. Needs a push: ${weak.name}, ${weak.n} of ${w.n}."
            else hs.joinToString(", ") { "${it.name} ${it.n} of ${w.n} days" } + ".",
        )
    }
    if (w.fasts > 0) cards += ReportCard("Fasting", plural(w.fasts, "fast"), "Marked as fasted this week.")
    if (w.prayers > 0) cards += ReportCard("Prayers", "${w.prayers} of ${w.n * 5}", "Prayed or made up.")
    return Report(heading, range, note, true, if (foc != null) "One thing for next week" else "Keep going", focusText, cards)
}
