package io.github.idarkdeveloper.mizan.data

import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/*
 * The web app's day timeline (app.js "My day": dayTimes, dayTimeline, the rtDone and careSet rules), ported
 * rule for rule. TimelineTest compares it item for item with what the web code itself produces.
 *
 * The walk ends with the weather of its hour when it is known (Weather.kt). A warm room adds the
 * thermometer's hint to "Wind down" (RoomMeter.kt). A fasting day is rearranged before sorting (Fasting.kt).
 *
 * Wake and sleep on days off are hprofile.wake / hprofile.sleepAt ("HH:MM", default 07:00 and 22:00).
 */

private const val WORKOUT_MIN = 35

/** One entry of the day. [min] counts from midnight and goes past 1440 for the hours after it. */
data class TimelineItem(
    var min: Double, val key: String, var title: String, var sub: String,
    /** The web app's icon name, which also says what kind of entry it is. */
    val icon: String,
    /** Information only (the work block, a rest day, a calendar event): not ticked, not counted. */
    val info: Boolean = false, val event: Boolean = false,
    val care: String? = null, val meal: String? = null, val workout: Boolean = false, val prayer: Boolean = false,
    /** On a "Start cooking" step: how many minutes the cooking takes. */
    val cookFor: Int = 0,
    /** Stays at its own time and nothing moves for it (iftar and the start of a fast). */
    var pin: Boolean = false,
) {
    val time: String get() = rtClock(min)
}

private val HHMM = Regex("^(\\d{1,2}):(\\d\\d)")

/** "HH:MM" as minutes, or null when it is not a clock time. */
internal fun rtMin(hm: String?): Int? = HHMM.find(hm.orEmpty())?.let { it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }

/** Minutes as "HH:MM", wrapping around midnight. */
internal fun rtClock(min: Double): String {
    val m = ((Math.round(min) % 1440) + 1440) % 1440
    return "%02d:%02d".format(Locale.ROOT, m / 60, m % 60)
}
internal fun rtClock(min: Int) = rtClock(min.toDouble())

/** The shift a day is shown with: the real one, or the kind of day being previewed ("off", "morning", "evening"). */
fun Store.timelineShift(day: String, preview: String? = null): String? = if (preview == null) shiftOn(day) else preview.takeIf { it != "off" }

/** Wake-up and sleep time of a day. */
fun Store.dayTimes(day: String, preview: String? = null): Pair<String, String> = when (timelineShift(day, preview)) {
    "morning" -> "03:00" to "20:30"
    "evening" -> "09:15" to "01:00"
    else -> hp().str("wake").ifEmpty { "07:00" } to hp().str("sleepAt").ifEmpty { "22:00" }
}

private fun grouped(n: Int) = "%,d".format(Locale.US, n)

/**
 * The day in order, from waking to sleep: the web app's dayTimeline(day).
 * [preview] shows how another kind of day would go; [zone] is only used for the prayer times.
 */
fun dayTimeline(store: Store, content: Content, day: String, preview: String? = null, zone: ZoneId = ZoneId.systemDefault()): List<TimelineItem> {
    val d = LocalDate.parse(day); val sh = store.timelineShift(day, preview); val (wake, sleep) = store.dayTimes(day, preview)
    val wakeMin = rtMin(wake) ?: 420
    var sleepMin = rtMin(sleep) ?: 1320
    if (sleepMin <= wakeMin) sleepMin += 1440
    val w = wakeMin; val s = sleepMin
    var items = mutableListOf<TimelineItem>()
    fun add(min: Number, key: String, icon: String, title: String, sub: String, info: Boolean = false, event: Boolean = false, care: String? = null,
            meal: String? = null, workout: Boolean = false, prayer: Boolean = false, cookFor: Int = 0) {
        items += TimelineItem(min.toDouble(), key, title, sub, icon, info, event, care, meal, workout, prayer, cookFor)
    }
    fun at(hm: String?, fallback: Int = 0): Int = (rtMin(hm) ?: fallback).let { if (it < w - 60) it + 1440 else it }

    add(w, "wake", "bell", "Wake up", "A big glass of water, open the curtains: daylight sets your body clock.")
    // Care routines of the day, at their own time or spread through the morning/evening.
    val care = content.care(store)
    val word = mapOf("Morning" to w + 10, "Late morning" to w + 210, "Midday" to w + 330, "Afternoon" to w + 480, "Evening" to s - 120, "Bedtime" to s - 25)
    care.ids(sh, day).forEachIndexed { i, id ->
        val r = care.routine(id) ?: return@forEachIndexed
        val kind = r.timelineKind
        var m = if (rtMin(r.at) != null) at(r.at) else word[r.at] ?: (w + 60)
        if (r.at == "Morning") m = w + 10 + (mapOf("teeth" to 0, "skin" to 25, "hair" to 35)[kind] ?: 40)
        val fixed = mapOf("whiten" to w + 210, "sun-hair" to w + 150, "sun-beard" to w + 540, "monthly" to w + 570)[id]   // whiten before lunch (no food 1 h after)
        if (fixed != null && sh == null) m = fixed
        if (id == "m-teeth") m = w + 5                                   // brush first, wake-up prep at 03:15, breakfast 03:30
        if (id == "teeth-night" && sh == "evening") m = s - 20
        add(m + i * 0.01, "care:$id", if (kind == "cleaning") "sparkle" else if (kind == "teeth") "smile" else "care", r.title, r.sub, care = id)
    }
    if (sh == null) add(w + 20, "shower", "care", "Shower", "Balea med Duschgel; finish with 30 s cool water to wake up.")
    // Work block on shift days.
    val shift = sh?.let { content.shifts[it] }
    if (shift != null) {
        val start = shift.hours.substringBefore('–')
        add(at(start) - (if (sh == "morning") 20 else 30), "leave", "run", "Leave for work",
            if (sh == "morning") "Lunchbox, water bottle, blotting papers, keys." else "Lunchbox for the break, snack for the way home, water bottle.")
        add(at(start), "work", "timer", shift.name, "${shift.hours} (with travel) · break ${shift.pause}: eat from your lunchbox, drink water.", info = true)
        if (sh == "morning") add(s - 60, "prep", "meal", "Get tomorrow ready", "Pack the lunchbox from dinner's double portion, breakfast ready in the fridge, uniform out. 03:00 comes fast.")
        if (sh == "evening") {
            add(at("11:00"), "cook", "meal", "Cook a double portion", "Lunch now and the same meal for the 18:30 break.")
            add(at("12:25"), "pack", "meal", "Pack your bag", "Break meal, snack for the way home, water bottle.")
        }
    }
    // Meals from the plan. A meal you cook at home gets a "start cooking" step as long before it as its recipe takes,
    // and a breakfast that needs cooking moves later, so there is time to get up and cook it first.
    // The workout comes before breakfast (never straight after eating): soon after waking on an evening shift or a
    // day off. A morning shift leaves at 03:40, so there it comes when you are home, before the snack.
    val training = content.training(store)
    val session = training.session(day)
    val trains = session.isNotEmpty()
    val workoutAt = if (sh == "evening") w + 10 else if (sh == "morning") at("16:45") else w + 20   // day off: teeth first
    val fasted = trains && sh != "morning"; val workoutEnd = workoutAt + WORKOUT_MIN
    var late = 0    // minutes breakfast moved; the walk after it moves too
    var lunchT = 0  // minutes the longest lunch recipe takes (evening shift: the double portion)
    val def = mapOf("Breakfast" to w + 60, "Lunch" to w + 330, "Snack" to w + 570, "Dinner" to s - 180)
    content.meals(day, store).forEach { m ->
        val sat = shift?.at?.get(m.slot)
        var t = if (sat != null) at(sat.at) else def[m.slot] ?: (w + 300)
        val longest = max(0, m.dishes.maxOfOrNull { it.first.time ?: 0 } ?: 0)
        if (m.slot == "Lunch") lunchT = longest
        // Longest recipe of the meal; not for packed meals, snacks, a 03:30 breakfast (made the evening before)
        // or an evening shift's lunch, which already has its own cooking step.
        val prep = if (m.pack || m.slot == "Snack" || (sh == "morning" && m.slot == "Breakfast") || (sh == "evening" && m.slot == "Lunch")) 0 else longest
        if (sh == "morning" && trains && m.slot == "Snack") t = workoutEnd + 5   // snack after the workout, not before
        // After a workout: shower (and hair) first, then cook, then eat.
        val cookFrom = if (fasted && m.slot == "Breakfast") workoutEnd + (if (sh == "evening") 25 else 20) else 0
        val quick = if (prep in 10..60) prep else 5
        if (cookFrom != 0 && t - quick < cookFrom) { val was = t; t = (ceil((cookFrom + quick) / 5.0) * 5).toInt(); late = t - was }
        if (prep > 60) {
            // A slow dish (nihari takes hours) is cooked ahead: the day only needs time to warm it.
            add(t - 15, "cookm:${m.slot}", "meal", "Warm up ${m.slot.lowercase()}", "${m.title} takes about ${Math.round(prep / 60.0)} hours, so cook it the day before and warm it now.")
        } else if (prep >= 10) {
            if (m.slot == "Breakfast" && t - prep < w + 5) { val add5 = (ceil((w + 5 + prep - t) / 5.0) * 5).toInt(); late += add5; t += add5 }
            add(t - prep, "cookm:${m.slot}", "meal", "Start cooking ${m.slot.lowercase()}", "About $prep min for ${m.title}. The recipe is under Meal.", cookFor = prep)
        }
        add(t, "meal:${m.slot}", "meal", m.slot, "${m.title} · ${grouped(m.kcal)} kcal", meal = m.slot)
    }
    // The walk comes after breakfast on an evening shift (it follows breakfast when that moves), in the evening otherwise.
    val walkAt = if (sh == "evening") w + 35 + late else s - 150   // evening shift: 20 minutes after breakfast
    var walkLen = 30
    if (sh == "evening") {
        /* The morning before an evening shift, with real lengths, in the order you would do it. Workout day:
           workout (35 min), shower (15), hair (10), cook and eat breakfast, walk, teeth (10), then cook lunch until 12:15.
           Cooking lunch gets its recipe's time plus 15 minutes for the second portion (40–60 min). If that does not all
           fit, the walk gets shorter (10 minutes at least); if it still does not, cooking starts a little later. */
        val cook = items.firstOrNull { it.key == "cook" }
        val cookLen = min(60, max(40, lunchT + 15))
        var cookAt = at("12:15") - cookLen
        fun put(id: String, to: Int) { items.firstOrNull { it.key == "care:$id" }?.min = to.toDouble() }
        if (trains) {
            put("e-am", workoutEnd); put("e-hair", workoutEnd + 15)
            walkLen = max(10, min(30, (floor((cookAt - 10 - walkAt) / 5.0) * 5).toInt()))
            put("e-teeth", walkAt + walkLen)
            cookAt = max(cookAt, walkAt + walkLen + 10)
        } else {
            cookAt = max(min(cookAt, at("11:00")), walkAt + walkLen)
        }
        if (cook != null) {
            cook.min = cookAt.toDouble()
            cook.sub = "About ${Math.round((at("12:15") - cookAt) / 5.0) * 5} min until lunch at 12:15. Lunch now and the same meal for the 18:30 break."
        }
    }
    if (!trains && training.days.isNotEmpty()) {
        // A rest day says so at the time the workout would be, with the day of the next one.
        val next = (1L..7L).map { d.plusDays(it) }.firstOrNull { training.session(it.toString()).isNotEmpty() }
        add(workoutAt, "rest", "dumbbell", "Rest day: no workout",
            (next?.let { "Next workout: ${it.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.UK)}, about 35 min. " } ?: "") + "Your walk today helps you recover.", info = true)
    }
    if (trains) add(workoutAt, "workout", "dumbbell", "Workout · ${training.plan.name.replace(Regex("\\s*Routine$", RegexOption.IGNORE_CASE), "")}",
        "${session.size} exercises, about 35 min" + (if (fasted) ", before breakfast. Drink water first." else ""), workout = true)
    val goal = grouped(Math.round(store.stepGoal))
    add(walkAt, "walk", "run", "Walk", (if (walkLen < 30) "$walkLen minutes today: the morning is full. Make up the steps in your break (goal $goal)."
        else "30 minutes towards $goal steps (after a meal is best for blood sugar).") + store.walkWeather(day, walkAt))
    add(if (sh == "evening") s - 8 else s - 45, "wind", "moon", "Wind down", "Screens away, dim lights, lay out tomorrow's clothes and food." + store.windHint(day))
    val awake = (((w + 1440) - s) % 1440)
    add(s, "sleep", "moon", "Sleep", "Lights out. ${awake / 60}h ${"%02d".format(Locale.ROOT, awake % 60)}m until you wake.")
    // Your calendar events and your own habits
    store.lifeList("ev:").filter { it.second.str("day") == day }.forEach { (id, e) ->
        add(at(e.str("start")), "ev:$id", "calendar", e.str("title"), "${e.str("start")} to ${e.str("end")} · from your calendar", info = true, event = true)
    }
    store.lifeList("hab:").forEachIndexed { i, (id, h) -> add(if (h.str("at").isNotEmpty()) at(h.str("at")) else w + 90 + i * 20, "hab:$id", "check", h.str("name"), "Your habit") }
    // Prayer times for this date and place, pinned to their real time.
    val prayerCfg = store.prayerCfg()?.takeIf { it.optBoolean("on") }
    val pr = prayerCfg?.let { content.prayer.times(d, it, zone) }
    if (pr != null) {
        val fri = d.dayOfWeek.value == 5
        fun span(s: String) = s.split('–').map { at(it) }.let { (a, b) -> a to if (b < a) b + 1440 else b }
        val work = shift?.let { span(it.hours) }; val brk = shift?.let { span(it.pause) }
        content.prayer.names.forEach { (k, name) ->
            var m = pr.getValue(k)
            if (m < w - 60 && m + 1440 <= s) m += 1440                   // after midnight on a late night
            val jumuah = fri && k == "dhuhr"
            val notes = mutableListOf<String>()
            if (k == "fajr") notes += "Until sunrise ${rtClock(pr.getValue("sunrise"))}"
            if (m < w) notes += "before you wake: set an alarm"
            if (work != null && brk != null && m >= work.first && m < work.second) {
                // The prayer's own time runs until the next one (Fajr: until sunrise). Only say "in your break" when the break is inside it.
                val next = mapOf("fajr" to "sunrise", "dhuhr" to "asr", "asr" to "maghrib", "maghrib" to "isha")[k]
                var end = next?.let { pr.getValue(it) } ?: 100_000; while (end < m) end += 1440
                notes += if (minOf(brk.second, end) - maxOf(brk.first, m) >= 10) "during your shift: pray in your break, ${shift.pause}"
                    else if (end - work.second >= 10) "during your shift: pray when you are home, from ${rtClock(work.second)}" + (if (next != null) " until ${rtClock(end)}" else "")
                    else "during your shift, outside your break: pray between ${rtClock(m)} and ${rtClock(end)}"
            }
            if (jumuah) notes.add(0, "Friday prayer at the mosque")
            add(m, "pray:$k", "prayer", if (jumuah) "Jumu'ah" else name,
                if (notes.isNotEmpty()) notes.joinToString(" · ").replaceFirstChar { it.uppercase(Locale.UK) } else "$name time starts", prayer = true)
        }
    }
    // A fasting day: meals move to suhoor and iftar, the workout to just before iftar (Fasting.kt).
    items = fastDay(store, content, items, day, w, s, sh, zone).toMutableList()
    fun sort() { items = items.sortedBy { it.min }.toMutableList() }
    sort()
    // Nothing else starts while you are working out: what falls inside those 35 minutes moves to the end of them.
    val wo = items.firstOrNull { it.workout }
    fun clearWorkout() {
        if (wo == null) return
        items.forEach { if (it !== wo && it.meal == null && !it.prayer && !it.info && !it.pin && it.key != "sleep" && it.min >= wo.min && it.min < wo.min + WORKOUT_MIN) it.min = wo.min + WORKOUT_MIN }
        sort()
    }
    clearWorkout()
    // Nor while you are cooking a meal: a step that fell between "Start cooking" and the meal comes 20 minutes after the meal.
    fun clearCooking() {
        items.filter { it.cookFor > 0 }.forEach { c ->
            items.forEach { if (it !== c && it.meal == null && !it.prayer && !it.info && !it.pin && !it.workout && it.cookFor == 0 && it.key != "sleep" && it.min >= c.min && it.min < c.min + c.cookFor) it.min = c.min + c.cookFor + 20 }
        }
        sort()
    }
    clearCooking()
    // Two things at the same time: keep meals, prayers and the workout where they are and move the other one on by 15 minutes.
    fun pinned(it: TimelineItem) = it.meal != null || it.prayer || it.workout || it.cookFor > 0 || it.event || it.pin
    for (i in 1 until items.size) {
        if (items[i].min - items[i - 1].min < 5 && items[i].key != "sleep" && items[i].key != "rest" && items[i - 1].key != "rest") {   // the rest-day note takes no time
            // "Start cooking" is tied to its meal, so it stays put like the meal; a prayer can sit next to it (the pot keeps going).
            if ((items[i].prayer && items[i - 1].cookFor > 0) || (items[i].cookFor > 0 && items[i - 1].prayer)) continue
            if (items[i].pin || items[i - 1].pin) continue   // iftar and Maghrib are the same minute, and neither waits
            if (pinned(items[i]) && !pinned(items[i - 1]) && i > 1 && items[i].min - items[i - 2].min >= 5) { val t = items[i - 1]; items[i - 1] = items[i]; items[i] = t }
            items[i].min = items[i - 1].min + 15
        }
    }
    clearWorkout()   // moving things apart may have pushed one into the workout
    clearCooking()   // or into a meal's cooking
    // Never cook after eating: a "Start cooking" step always comes before its meal.
    items.filter { it.cookFor > 0 }.forEach { c ->
        val meal = items.firstOrNull { it.key == c.key.replaceFirst("cookm:", "meal:") }
        if (meal != null && c.min >= meal.min) c.min = meal.min - c.cookFor
        // On a fasting day the meal waits for its cooking: starting earlier could mean cooking at work or during the workout.
        if (meal != null && c.key == "cookm:Dinner" && items.any { it.key == "iftar" } && meal.min - c.min < c.cookFor) meal.min = c.min + c.cookFor
    }
    sort()
    return items
}

/** When each of the day's care routines is, as Routine has it ("11:25"), in that order. */
fun careTimes(store: Store, content: Content, day: String): Map<String, String> =
    dayTimeline(store, content, day).filter { it.care != null }.associate { it.care!! to rtClock(it.min) }

/** The minute of the day the web app compares with [now] (the clock): the small hours belong to the evening before. */
internal fun nowOnTimeline(store: Store, day: String, now: java.time.LocalTime, preview: String? = null, fajr: Int? = null): Int {
    val m = now.hour * 60 + now.minute; val w = rtMin(store.dayTimes(day, preview).first) ?: 420
    return if (m < w - 60 && !(fajr != null && m < fajr)) m + 1440 else m      // on a fasting day the hours before Fajr are for suhoor
}

/* ---------- Care routines with steps (the web app's careMask / careSet) ----------
   Steps tick one by one: "<day>|cs:<id>" is a bitmask of the ticked steps. The routine itself ("care:<id>") is done
   when every step is ticked, and ticking the routine ticks all its steps. */

private fun careFull(steps: Int) = (1 shl steps) - 1

fun Store.careMask(day: String, id: String, steps: Int): Int =
    if (get(day, "care:$id") == 1f) careFull(steps) else (get(day, "cs:$id")?.toInt() ?: 0) and careFull(steps)

fun Store.careStepCount(day: String, id: String, steps: Int): Int = Integer.bitCount(careMask(day, id, steps))

/** What [careSet] did: whether it just completed the routine, and the products that just ran low. */
class CareResult(val completed: Boolean, val low: List<String>)

/**
 * Save which steps of a routine are ticked. When that completes or reopens the routine, its products are used
 * or given back (the web app's careSet). Every care tick in the app goes through here.
 */
fun Store.careSet(day: String, routine: CareRoutine, mask: Int): CareResult {
    val id = routine.id
    val was = get(day, "care:$id") == 1f; val now = mask == routine.full
    set(day, "cs:$id", if (mask == 0) null else mask.toFloat())
    var low = emptyList<String>()
    if (now != was) {
        set(day, "care:$id", if (now) 1f else null)
        low = useProducts(routine.uses, if (now) 1 else -1)
    }
    return CareResult(now && !was, low)
}
