package io.github.idarkdeveloper.mizan.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Strength records (the web app's plus.js est1(), bestSet(), beats(), records(), volume()), worked out from the
 * saved workouts; nothing is stored. [find] looks an exercise step up (Training.find).
 */
data class RecordMark(val v: Int, val at: Instant)
data class Estimate(val kg: Double, val at: Instant)

/** One exercise: the best set of each step you did, and [top], the hardest of those steps. */
data class BestSet(val ladder: Ladder, val top: Step, val by: Map<String, RecordMark>, val est: Estimate?)
data class NewRecord(val step: Step, val v: Int, val was: Int, val at: Instant)
data class Records(val best: List<BestSet>, val news: List<NewRecord>)

data class WeekVolume(val mon: String, val kg: Double)

/** Estimated one-rep max (Epley) for one dumbbell; only from sets of 12 reps or fewer, where the estimate holds. */
fun est1(kg: Double, reps: Int): Double? = if (kg > 0 && reps in 1..12) kg * (if (reps == 1) 1.0 else 1 + reps / 30.0) else null

/** The best single set of this exercise in [list], or null. */
fun bestSet(list: List<Workout>, progId: String): Int? =
    list.asSequence().flatMap { it.entries }.filter { it.progId == progId }.flatMap { it.values }.filter { it > 0 }.maxOrNull()

/** Did this set beat your best? The old best, or null. The first time you do an exercise is not a record. */
fun beats(list: List<Workout>, progId: String, v: Int): Int? = bestSet(list, progId)?.takeIf { v > it }

fun records(list: List<Workout>, find: (String) -> Found?): Records {
    class Building(val ladder: Ladder) {
        val by = LinkedHashMap<String, RecordMark>(); var est: Estimate? = null; var idx = -1; lateinit var top: Step
    }
    val best = LinkedHashMap<String, Building>()
    val news = mutableListOf<NewRecord>()
    for (w in list.sortedBy { it.at }) for (e in w.entries) {
        val ref = find(e.progId) ?: continue
        val top = maxOf(0, e.values.maxOrNull() ?: 0)
        if (top == 0) continue
        val o = est1(ref.step.weight ?: 0.0, maxOf(0, e.values.filter { it <= 12 }.maxOrNull() ?: 0))
        val r = best.getOrPut(ref.ladder.id) { Building(ref.ladder) }
        val had = r.by[e.progId]
        if (had != null && top > had.v) news += NewRecord(ref.step, top, had.v, w.at)
        if (had == null || top > had.v) r.by[e.progId] = RecordMark(top, w.at)
        if (o != null && r.est.let { it == null || o > it.kg }) r.est = Estimate(o, w.at)
        if (ref.index > r.idx) { r.idx = ref.index; r.top = ref.step }
    }
    return Records(best.values.map { BestSet(it.ladder, it.top, it.by, it.est) }, news.reversed())
}

private fun movedIn(w: Workout, find: (String) -> Found?): Double = w.entries.sumOf { e ->
    val step = find(e.progId)?.step
    (step?.weight ?: 0.0) * (if (step?.perSide == true) 2 else 1) * e.values.sum()
}

/** The week before, up to the same weekday as [today]: an unfinished week is not compared with a full one. */
fun movedByNow(list: List<Workout>, find: (String) -> Found?, today: String, zone: ZoneId = ZoneId.systemDefault()): Double {
    val span = addDays(mondayOfDay(today), -7)..addDays(today, -7)
    return list.filter { it.at.atZone(zone).toLocalDate().toString() in span }.sumOf { movedIn(it, find) }
}

/** Kilos moved per week: dumbbell weight times reps, both sides counted for one-sided exercises. Oldest week first. */
fun volume(list: List<Workout>, find: (String) -> Found?, today: String, weeks: Int = 8, zone: ZoneId = ZoneId.systemDefault()): List<WeekVolume> {
    val mon = mondayOfDay(today)
    val kg = LinkedHashMap<String, Double>()
    for (i in 0 until weeks) kg[addDays(mon, -7L * (weeks - 1 - i))] = 0.0
    for (w in list) {
        val k = mondayOfDay(w.at.atZone(zone).toLocalDate().toString())
        kg[k] = (kg[k] ?: continue) + movedIn(w, find)
    }
    return kg.map { WeekVolume(it.key, it.value) }
}

/** "8 reps", "1 rep", "30 s". */
fun amount(step: Step, v: Int): String = if (step.hold) "$v s" else "$v rep${if (v == 1) "" else "s"}"

/* ---------- The words of the records screen ---------- */

data class NewsLine(val name: String, val sub: String, val big: String)
data class RecordLine(val progId: String, val name: String, val sub: String, val big: String, val max: String?)
data class RecordsPage(
    val empty: Boolean, val news: List<NewsLine>,
    /** Kilos of this week, the line under it, the weeks and the chart in words; null when nothing was moved. */
    val moved: Moved?, val dumbbells: List<RecordLine>, val bodyweight: List<RecordLine>,
)
data class Moved(val title: String, val big: String, val sub: String, val weeks: List<WeekVolume>, val labels: List<String>, val spoken: String)

private fun tenth(v: Double) = jsNumber(jsRound(v * 10) / 10.0)

fun recordsPage(list: List<Workout>, find: (String) -> Found?, today: String, zone: ZoneId = ZoneId.systemDefault()): RecordsPage {
    val (best, news) = records(list, find)
    fun short(at: Instant) = webShort(at.atZone(zone).toLocalDate().toString())
    val vol = volume(list, find, today, zone = zone)
    val max = vol.maxOf { it.kg }
    val weekday = LocalDate.parse(today).dayOfWeek.value; val sunday = weekday == 7
    val prev = if (sunday) vol[vol.size - 2].kg else movedByNow(list, find, today, zone)
    val labels = vol.map { dayMonth(it.mon) }
    val moved = if (max <= 0) null else Moved(
        "Weight moved this week" + (if (sunday) "" else " so far"),
        "${whole(vol.last().kg)} kg", "${if (prev > 0) "${whole(prev)} kg ${if (sunday) "the week before" else "by ${DAY_NAMES[weekday - 1]} last week"}. " else ""}Dumbbell weight times reps, last 8 weeks.",
        vol, labels, "Weight moved by week: " + vol.indices.joinToString(", ") { "${labels[it]} ${whole(vol[it].kg)} kg" },
    )
    fun line(b: BestSet): RecordLine {
        val s = b.by.getValue(b.top.id)
        val weight = b.top.weight?.takeIf { it > 0 }
        return RecordLine(b.top.id, b.ladder.name, "${weight?.let { "${jsNumber(it)} kg" } ?: b.top.name} · ${short(s.at)}", amount(b.top, s.v), b.est?.let { "max about ${tenth(it.kg)} kg" })
    }
    return RecordsPage(
        best.isEmpty(), news.take(5).map { NewsLine(it.step.name, "${short(it.at)} · was ${amount(it.step, it.was)}", amount(it.step, it.v)) },
        moved, best.filter { it.top.weight != null }.map(::line), best.filter { it.top.weight == null }.map(::line),
    )
}
