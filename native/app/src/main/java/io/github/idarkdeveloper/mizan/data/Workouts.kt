package io.github.idarkdeveloper.mizan.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** One exercise of a saved workout: the web app's { progId, level, values[], passed }. */
data class WorkoutEntry(val progId: String, val level: Int, val values: List<Int>, val passed: Boolean)

/**
 * One saved workout, in the web app's state.workouts shape: { id, at (ISO time, UTC), routineName, entries }.
 * Kept in the planner map under "wo:<id>".
 */
data class Workout(val id: String, val at: Instant, val routineName: String, val entries: List<WorkoutEntry>) {
    val day: LocalDate get() = at.atZone(ZoneId.systemDefault()).toLocalDate()

    fun json(): JSONObject = obj("id" to id, "at" to ISO.format(at), "routineName" to routineName, "entries" to JSONArray().also { a ->
        entries.forEach { a.put(obj("progId" to it.progId, "level" to it.level, "values" to JSONArray(it.values), "passed" to it.passed)) }
    })

    companion object {
        /** The same form as JavaScript's toISOString(). */
        private val ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)

        fun from(o: JSONObject): Workout? = runCatching {
            Workout(o.getString("id"), Instant.parse(o.getString("at")), o.optString("routineName"), (o.optJSONArray("entries") ?: JSONArray()).objects().map { e ->
                WorkoutEntry(e.optString("progId"), e.optInt("level", 1), e.optJSONArray("values").ints(), e.optBoolean("passed"))
            })
        }.getOrNull()
    }
}

internal fun JSONArray?.ints(): List<Int> = if (this == null) emptyList() else (0 until length()).map { optDouble(it, 0.0).toInt() }

/** Every saved workout, oldest first. */
fun Store.workouts(): List<Workout> = lifeList("wo:").mapNotNull { Workout.from(it.second) }.sortedBy { it.at }

/** Was a workout saved on [day]? */
fun Store.workedOut(day: String): Boolean = workouts().any { it.day.toString() == day }

fun Store.addWorkout(w: Workout) = lifePut("wo:${w.id}", w.json())

/** Remove one workout from history. Levels already earned stay, as in the web app. */
fun Store.deleteWorkout(id: String) {
    val day = life("wo:$id")?.let { Workout.from(it) }?.day?.toString()
    lifePut("wo:$id", null)
    lifePut("wo-del", (life("wo-del") ?: JSONObject()).with(id to 1))
    if (day != null && !workedOut(day)) set(day, "rt:workout", null)
}

/* ---------- The web app's rules, as plain functions so they can be tested ---------- */

/** What one exercise of a finished workout did to your progress. */
data class Outcome(val level: Int, val values: List<Int>, val passed: Boolean, val leveledUp: Boolean, val unlocksNext: Boolean)

/**
 * The web app's evaluate(): you work on level (finished + 1, at most 3). It is passed when at least the level's number of
 * sets reach the target (short or extra sets do not matter). Passing level 3 of your current step moves you to the next one.
 */
fun evaluate(levels: List<Pair<Int, Int>>, levelsDone: Int, step: Int, currentStep: Int, steps: Int, values: List<Int>): Outcome {
    val level = minOf(3, levelsDone + 1)
    val (sets, target) = levels[(level - 1).coerceIn(0, levels.size - 1)]
    val passed = values.count { it >= target } >= sets
    val up = passed && levelsDone < level
    return Outcome(level, values, passed, up, up && level == 3 && currentStep == step && step + 1 < steps)
}

data class Streak(val current: Int, val best: Int)

/**
 * The web app's streakStats(): consecutive scheduled training days with a saved workout. Rest days never break it,
 * a workout on a rest day counts, and today not done yet does not break it. [trainingDays]: 1 = Monday .. 7 = Sunday.
 */
fun streakOf(workoutDays: Set<LocalDate>, trainingDays: List<Int>, today: LocalDate): Streak {
    var d = workoutDays.minOrNull() ?: return Streak(0, 0)
    var run = 0; var best = 0
    while (!d.isAfter(today)) {
        if (d in workoutDays) { run++; best = maxOf(best, run) }
        else if (d.dayOfWeek.value in trainingDays && d != today) run = 0
        d = d.plusDays(1)
    }
    return Streak(run, best)
}

/** A warm-up move: timed ([seconds]) or counted ([reps]). */
data class Move(val id: String, val name: String, val how: String, val seconds: Int?, val reps: Int?, val perSide: Boolean)

/** The web app's warmupFor(): march, arm and hip circles, then up to four moves chosen for the session's exercises. */
fun warmupIds(exercises: List<String>, moves: Map<String, List<String>>): List<String> {
    val extra = mutableListOf<String>()
    for (round in 0..1) for (id in exercises) {
        val w = moves[id]?.getOrNull(round)
        if (w != null && w !in extra && extra.size < 4) extra += w
    }
    return listOf("march", "armcircles", "hipcircles") + extra
}

fun warmupMinutes(moves: List<Move>): Int =
    Math.round(moves.sumOf { (it.seconds ?: (it.reps!! * 4)) * (if (it.perSide) 2 else 1) + 10 } / 60.0).toInt()

/* ---------- The workout in progress ---------- */

data class DraftEntry(val progId: String, val values: List<Int>, val done: List<Boolean>)

/** The warm-up before the first set. [timed]: moves whose timer was already started. */
data class Warm(val list: List<String>, val i: Int = 0, val done: Boolean = false, val timed: List<Int> = emptyList(), val end: Long = 0, val switched: Boolean = false)

/**
 * The workout on screen. Times are wall-clock milliseconds (0 = not running), so timers carry on correctly after the app is
 * recreated. [cur] is a set chosen by hand (exercise, set); [quick] marks the one-exercise "Log sets" session.
 */
data class Draft(
    val date: String, val entries: List<DraftEntry>, val started: Long, val warm: Warm? = null, val cur: Pair<Int, Int>? = null,
    val restEnd: Long = 0, val holdStart: Long = 0, val holdMillis: Long = 0, val quick: Boolean = false,
) {
    data class SetRef(val e: Int, val s: Int)

    fun allSets(): List<SetRef> = entries.flatMapIndexed { e, x -> x.values.indices.map { SetRef(e, it) } }
    fun isDone(r: SetRef) = entries[r.e].done[r.s]

    /** The set being worked on: the chosen one if it is not done yet, else the first set not done. */
    fun current(): SetRef? {
        cur?.let { (e, s) -> val r = SetRef(e, s); if (entries.getOrNull(e)?.done?.getOrNull(s) == false) return r }
        return allSets().firstOrNull { !isDone(it) }
    }

    val doneCount get() = entries.sumOf { x -> x.done.count { it } }

    fun change(e: Int, f: (DraftEntry) -> DraftEntry) = copy(entries = entries.mapIndexed { i, x -> if (i == e) f(x) else x })
    fun setValue(r: SetRef, v: Int) = change(r.e) { x -> x.copy(values = x.values.mapIndexed { i, o -> if (i == r.s) v.coerceIn(0, 999) else o }) }
    fun setDone(r: SetRef, done: Boolean) = change(r.e) { x -> x.copy(done = x.done.mapIndexed { i, o -> if (i == r.s) done else o }) }
    fun addSet(e: Int) = change(e) { x -> x.copy(values = x.values + (x.values.lastOrNull() ?: 0), done = x.done + false) }

    fun json(): String = obj(
        "date" to date, "started" to started, "restEnd" to restEnd, "holdStart" to holdStart, "holdMillis" to holdMillis, "quick" to quick,
        "cur" to cur?.let { JSONArray(listOf(it.first, it.second)) },
        "warm" to warm?.let { obj("list" to JSONArray(it.list), "i" to it.i, "done" to it.done, "timed" to JSONArray(it.timed), "end" to it.end, "switched" to it.switched) },
        "entries" to JSONArray().also { a -> entries.forEach { a.put(obj("progId" to it.progId, "values" to JSONArray(it.values), "done" to JSONArray(it.done))) } },
    ).toString()

    companion object {
        fun parse(text: String?): Draft? = text?.let {
            runCatching {
                val o = JSONObject(it)
                Draft(
                    o.getString("date"),
                    o.getJSONArray("entries").objects().map { e ->
                        val d = e.getJSONArray("done")
                        DraftEntry(e.getString("progId"), e.getJSONArray("values").ints(), (0 until d.length()).map { i -> d.getBoolean(i) })
                    },
                    o.getLong("started"),
                    o.optJSONObject("warm")?.let { w ->
                        val l = w.getJSONArray("list")
                        Warm((0 until l.length()).map { i -> l.getString(i) }, w.getInt("i"), w.getBoolean("done"), w.optJSONArray("timed").ints(), w.optLong("end"), w.optBoolean("switched"))
                    },
                    o.optJSONArray("cur")?.let { c -> c.getInt(0) to c.getInt(1) },
                    o.optLong("restEnd"), o.optLong("holdStart"), o.optLong("holdMillis"), o.optBoolean("quick"),
                ).takeIf { d -> d.entries.isNotEmpty() }
            }.getOrNull()
        }
    }
}
