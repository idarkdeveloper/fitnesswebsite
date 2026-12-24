package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoField
import java.time.temporal.ChronoUnit
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

/*
 * Ramadan and fasting: the rules of the web app's plus.js, ported one for one. TimelineTest compares the fasting
 * day and the calendar with what plus.js itself computes.
 *
 * Stored under the web app's keys: hprofile.ramadan = { on, shift } (kept in "hp"; shift is -1, 0 or 1 days from the
 * calculated start) and the log field "<day>|fast" = 1 fasted, 2 could not fast, 3 make-up (or extra) fast.
 */

/** A Ramadan: its first and last day ("YYYY-MM-DD") and its length. */
data class Ramadan(val start: String, val end: String, val days: Int)

/** When a fasting day's fast starts (Fajr) and ends (Maghrib), in minutes after midnight. */
data class FastTimes(val fajr: Int, val maghrib: Int)

private val ramadans = ConcurrentHashMap<String, Ramadan>()

/** The Ramadan that is running on this day, or the next one, by the Umm al-Qura calendar ([HijrahDate]). */
fun ramadanCalc(day: String): Ramadan = ramadans.getOrPut(day) {
    var d = LocalDate.parse(day)
    fun month(x: LocalDate) = HijrahDate.from(x).get(ChronoField.MONTH_OF_YEAR)
    fun dayOfMonth(x: LocalDate) = HijrahDate.from(x).get(ChronoField.DAY_OF_MONTH)
    if (month(d) == 9) d = d.plusDays(1L - dayOfMonth(d))
    else for (i in 0 until 400) { if (month(d) == 9 && dayOfMonth(d) == 1) break; d = d.plusDays(1) }
    val days = if (month(d.plusDays(29)) == 9) 30 else 29
    Ramadan(d.toString(), d.plusDays(days - 1L).toString(), days)
}

private fun keyAdd(day: String, n: Int): String = LocalDate.parse(day).plusDays(n.toLong()).toString()

/** hprofile.ramadan, or null until Ramadan mode or its dates have been touched. */
fun Store.ramadanCfg(): JSONObject? = hp().optJSONObject("ramadan")
fun Store.ramadanOn(): Boolean = ramadanCfg()?.optBoolean("on") == true
fun Store.ramadanShift(): Int = ramadanCfg()?.optInt("shift") ?: 0

/** Save some of { on, shift } over the current ones. */
fun Store.setRamadan(vararg patch: Pair<String, Any?>) {
    val cur = obj("on" to false, "shift" to 0)
    ramadanCfg()?.let { c -> for (k in c.keys()) cur.put(k, c.get(k)) }
    hpSet("ramadan" to cur.with(*patch))
}

/** [ramadanCalc] with your own shift, for a mosque that announced a day earlier or later. */
fun Store.ramadan(day: String = todayKey()): Ramadan {
    val s = ramadanShift()
    val r = ramadanCalc(keyAdd(day, -s))
    return Ramadan(keyAdd(r.start, s), keyAdd(r.end, s), r.days)
}

fun Store.inRamadan(day: String): Boolean = ramadan(day).let { day >= it.start && day <= it.end }

/** Which day of Ramadan [day] is, from 1. */
fun Store.ramadanDayNo(day: String): Int = ChronoUnit.DAYS.between(LocalDate.parse(ramadan(day).start), LocalDate.parse(day)).toInt() + 1

/** The log's "<day>|fast": 1 fasted, 2 could not fast, 3 make-up fast, null not marked. */
fun Store.fastMark(day: String): Int? = get(day, "fast")?.toInt()
fun Store.setFast(day: String, mark: Int?) = set(day, "fast", mark?.toFloat())

/** Is this a fasting day in your plan? */
fun Store.isFast(day: String): Boolean {
    val v = fastMark(day)
    if (v == 2) return false
    return v == 3 || v == 1 || (ramadanOn() && inRamadan(day))
}

/** Fajr and Maghrib of a fasting day (also when prayer times are hidden in Routine); null without a place. */
fun Store.fastTimes(content: Content, day: String, zone: ZoneId = ZoneId.systemDefault()): FastTimes? {
    val cfg = prayerCfg()?.takeIf { it.has("lat") && !it.isNull("lat") } ?: return null
    if (!isFast(day)) return null
    val t = content.prayer.times(LocalDate.parse(day), cfg, zone) ?: return null
    return FastTimes(t.getValue("fajr"), t.getValue("maghrib"))
}

/** Is this minute of the day inside the fast (from Fajr up to, not including, Maghrib)? No water reminders then. */
fun Store.dryAt(content: Content, day: String, minute: Int, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    fastTimes(content, day, zone)?.let { minute >= it.fajr && minute < it.maghrib } == true

/** Missed days still to make up: every "could not fast" minus every make-up day already past or today. */
fun Store.fastsOwed(today: String = todayKey()): Int {
    var miss = 0; var made = 0
    for ((k, v) in logEntries()) if (k.endsWith("|fast")) {
        if (v == 2f) miss++ else if (v == 3f && k.substringBefore('|') <= today) made++
    }
    return max(0, miss - made)
}

/** The days marked as make-up (or extra) fasts, newest first. */
fun Store.makeUpDays(): List<String> = logEntries().filter { it.key.endsWith("|fast") && it.value == 3f }.map { it.key.substringBefore('|') }.sortedDescending()

/** "3 h 5 min" or "45 min". */
fun fastSpan(min: Int): String = if (min >= 60) "${min / 60} h ${min % 60} min" else "$min min"

/** The line that counts down on Today, at [now] minutes after midnight. */
fun FastTimes.countdown(now: Int): String = when {
    now < fajr -> "Suhoor ends in ${fastSpan(fajr - now)}"
    now < maghrib -> "Iftar in ${fastSpan(maghrib - now)}"
    else -> "Fast complete for today"
}

/**
 * Turn a normal day of Routine into a fasting day: plus.js fastDay(). [items] is the unsorted list; [w] and [s] are
 * wake and sleep in minutes (s after w) and [sh] the day's shift. Breakfast becomes suhoor, dinner the iftar meal;
 * lunch goes to suhoor on a shift day (its dish is already cooked) and to the late evening on a day off, when
 * the evening is long enough. The workout ends shortly before iftar, or stays light on an evening shift. In summer iftar
 * is late, so bedtime moves too.
 */
internal fun fastDay(store: Store, content: Content, items: List<TimelineItem>, day: String, w: Int, s: Int, sh: String?, zone: ZoneId): List<TimelineItem> {
    val f = store.fastTimes(content, day, zone) ?: return items
    val fajr = f.fajr; val maghrib = f.maghrib; val until = rtClock(maghrib)
    val shift = sh?.let { content.shifts[it] }
    fun at(hm: String): Int = (rtMin(hm) ?: 0).let { if (it < w - 60) it + 1440 else it }
    val work = shift?.hours?.split('–')?.map { at(it) }
    val brk = shift?.let { at(it.pause.substringBefore('–')) } ?: 0
    fun atWork(m: Int) = work != null && m >= work[0] && m < work[1]
    fun r5(m: Double): Int = (Math.round(m / 5) * 5).toInt()
    fun r5(m: Int) = r5(m.toDouble())
    fun up5(m: Int) = Math.ceil(m / 5.0).toInt() * 5
    fun get(key: String) = items.firstOrNull { it.key == key }
    // The workout: an hour before iftar (home from an early shift first). A late shift keeps it in the morning.
    val workout = get("workout"); val workoutAt = if (sh == "morning") max(at("16:45"), r5(maghrib - 60)) else r5(maghrib - 60)
    val trains = workout != null && sh != "evening"
    // The iftar meal: soon after Maghrib, but never before it can be cooked: after work and after the workout.
    val cookDinner = get("cookm:Dinner"); val cookLen = cookDinner?.cookFor ?: 0
    val iftarMeal = if (sh == "evening") { if (atWork(maghrib) && brk >= maghrib) brk else r5(maghrib + 10) }
        else maxOf(r5(maghrib + 25), if (work != null) up5(work[1] + 10 + cookLen) else 0, if (trains) up5(workoutAt + 35 + cookLen) else 0)
    // Bed: at least an hour after the iftar meal, so in summer it gets later than usual.
    val bed = max(s, iftarMeal + 60); val room = sh == null && iftarMeal + 150 <= bed - 60   // room for a late meal as well
    if (bed > s) items.forEach { if ((it.care != null && it.min >= s - 30) || it.key == "wind" || it.key == "sleep") it.min += bed - s }
    val suhoor = r5(if (sh == "morning") min(at(content.shifts.getValue("morning").at.getValue("Breakfast").at), fajr - 25) else fajr - 40)
    val late = min(iftarMeal + 180, bed - 75)
    val snack = if (sh == "evening") max(maghrib + 5.0, get("meal:Snack")?.min ?: 0.0) else (if (room) r5((iftarMeal + late) / 2.0) else r5(iftarMeal + 20)).toDouble()
    val asleep = if (suhoor < w) " Wake for it, then sleep again." else ""
    val drop = setOfNotNull("cookm:Breakfast", "cookm:Lunch".takeIf { !room })
    fun move(label: String, to: Double): TimelineItem? {
        val m = get("meal:$label") ?: return null
        get("cookm:$label")?.let { it.min = to - (m.min - it.min) }
        m.min = to
        return m
    }
    move("Breakfast", suhoor.toDouble())?.let { it.pin = true; it.title = "Suhoor"; it.sub = "Stop eating and drinking at ${rtClock(fajr)}.$asleep ${it.sub}" }
    move("Lunch", (if (room) r5(late) else suhoor + 5).toDouble())?.let {
        it.pin = !room
        it.title = if (room) "Late meal" else "Suhoor, second plate"
        if (!room) it.sub = "${if (sh != null) "Cooked the day before, so only warm it" else "Cook it the evening before, so you only warm it"}. ${it.sub}"
    }
    move("Dinner", iftarMeal.toDouble())?.let { it.title = "Iftar meal" }
    cookDinner?.let { it.title = if (it.cookFor > 0) "Start cooking for iftar" else "Warm up the iftar meal" }
    move("Snack", snack)

    fun say(key: String, sub: String, title: String? = null) { get(key)?.let { it.sub = sub; if (title != null) it.title = title } }
    if (w >= fajr) say("wake", "Open the curtains: daylight sets your body clock. No water until $until.")
    val next = keyAdd(day, 1)
    fun dish(k: String, slot: String) = content.meals(k, store).firstOrNull { it.slot == slot }?.title.orEmpty()
    if (get("cook") != null) say("cook", "For tonight's break: ${dish(day, "Dinner")}." +
        (if (store.isFast(next) && store.shiftOn(next) != null) " For the next suhoor: ${dish(next, "Lunch")}." else ""), "Cook iftar and suhoor")
    say("pack", "Dates, a water bottle, your iftar box and the snack for the way home.")
    get("pack")?.let { it.min = at("12:05").toDouble() }   // before Dhuhr
    get("cookm:Lunch")?.let { it.title = if (it.cookFor > 0) "Start cooking the late meal" else "Warm up the late meal" }
    say("prep", "Suhoor ready in the fridge, uniform out. 03:00 comes fast.")
    if (shift != null) {
        say("leave", if (sh == "morning") "Blotting papers, keys. No lunchbox today." else "Dates, water and your iftar box.")
        say("work", "${shift.hours} (with travel) · break ${shift.pause}" +
            if (sh == "evening" && atWork(maghrib)) { if (brk >= maghrib) ": your iftar meal. Dates and water already at $until." else ": rest and pray. Ask for a few minutes at $until for iftar." } else ": rest and pray. No food or water until $until.")
    }
    workout?.let {
        if (sh == "evening") it.sub = "Keep it light: you cannot drink until $until. Stop if you feel dizzy."
        else {
            it.min = workoutAt.toDouble()
            it.sub = "${it.sub.substringBefore(',')}, about 35 min${if (workoutAt < maghrib) ", so water and food come right after it. Keep it light." else ". Drink some water first."}"
        }
    }
    get("walk")?.let {
        if (sh == "evening") it.sub = "An easy ${it.sub.takeWhile(Char::isDigit)} minutes, slow enough not to get thirsty.${store.walkWeather(day, it.min.toInt())}"
        else {
            val after = iftarMeal + 90 <= bed - 45                     // else an easy one before the workout or iftar
            it.min = (if (after) iftarMeal + 60 else (if (trains) workoutAt else maghrib) - 60).toDouble()
            it.sub = "${if (after) "30 minutes after iftar" else "An easy 30 minutes in the shade"} towards ${"%,d".format(java.util.Locale.US, Math.round(store.stepGoal))} steps.${store.walkWeather(day, it.min.toInt())}"
        }
    }
    if (bed > s) get("sleep")?.let {
        val left = max(0, w + 1440 - bed)
        it.sub = "Later than usual, because iftar is at $until. ${left / 60}h ${"%02d".format(java.util.Locale.ROOT, left % 60)}m until you wake: nap in the day if you can."
    }
    val pf = get("pray:fajr")
    pf?.let { it.sub = "Your fast starts. ${it.sub}" }
    val out = items.filter { it.key !in drop }.toMutableList()
    if (pf == null) out.add(0, TimelineItem(fajr.toDouble(), "fast", "Your fast starts", "Until $until.", "moon", info = true, pin = true))
    out.add(0, TimelineItem(maghrib.toDouble(), "iftar", "Iftar",
        "Break your fast with dates and water${if (atWork(maghrib)) ": you are at work, so carry them with you" else ""}. Then ${litresText(store.waterGoal)} L of water, a glass at a time, until suhoor.",
        "moon", pin = true))
    return out
}

/** A planned meal as it is shown: with the time Routine gives it (on a shift or fasting day), and on a fasting day with its name too. */
data class ShownMeal(val meal: PlannedMeal, val name: String, val whenText: String, /** Only the clock time, or empty. */ val time: String = whenText)

/** The day's planned meals in the order you eat them. The plan keeps its own names ("Breakfast"), which is what a logged meal is stored under. */
fun shownMeals(store: Store, content: Content, day: String, meals: List<PlannedMeal> = content.meals(day, store), zone: ZoneId = ZoneId.systemDefault()): List<ShownMeal> {
    val fast = store.fastTimes(content, day, zone) != null
    if (!fast && meals.none { it.at != null }) return meals.map { ShownMeal(it, it.slot, "") }      // a day off without a fast: no fixed times
    val at = dayTimeline(store, content, day, zone = zone).associateBy { it.key }
    // A shift day: breakfast waits for the workout and its cooking, so take Routine's time, with the plan's own note.
    if (!fast) return meals.map { m -> (at["meal:${m.slot}"]?.let { rtClock(it.min) } ?: m.at.orEmpty()).let { ShownMeal(m, m.slot, m.whenAt(it), it) } }
    return meals.sortedBy { at["meal:${it.slot}"]?.min ?: 0.0 }.map { m -> at["meal:${m.slot}"].let { ShownMeal(m, it?.title ?: m.slot, it?.let { i -> rtClock(i.min) } ?: m.whenText) } }
}

private val SLOTS = listOf("Breakfast", "Lunch", "Dinner", "Snack")

/** A logged food's name: "Breakfast: …" reads "Suhoor: …" on a fasting day. */
fun shownFood(store: Store, content: Content, day: String, name: String, zone: ZoneId = ZoneId.systemDefault()): String {
    val slot = SLOTS.firstOrNull { name.startsWith("$it: ") } ?: return name
    if (store.fastTimes(content, day, zone) == null) return name
    val title = dayTimeline(store, content, day, zone = zone).firstOrNull { it.key == "meal:$slot" }?.title ?: return name
    return title + name.removePrefix(slot)
}
