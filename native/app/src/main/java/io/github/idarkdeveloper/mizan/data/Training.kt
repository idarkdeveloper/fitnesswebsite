package io.github.idarkdeveloper.mizan.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One step of an exercise ladder, e.g. "Wall Pushups". [levels] are the three targets to work through. */
data class Step(
    val id: String, val name: String, val hold: Boolean, val perSide: Boolean, val overview: String,
    val primary: List<String>, val secondary: List<String>, val levels: List<Pair<Int, Int>>,   // sets to target (reps or seconds)
    val steps: List<String>, val harder: String, val easier: String,
)

/** An exercise ladder: a list of steps from easiest to hardest, e.g. "Pushups". */
data class Ladder(val id: String, val name: String, val blurb: String, val steps: List<Step>)

data class TrainingPlan(val id: String, val name: String, val desc: String, val sessions: List<List<String>>)

/**
 * The training side of the app: which ladders exist, where you are on each, and what today's session is.
 * Progress is kept in the planner map: "cur" { ladder -> step index }, "lv" { step -> levels finished (0..3) },
 * "cfg" { routineId, trainingDays [1 = Monday .. 7 = Sunday] }, and "w:<day>" for a finished workout.
 */
class Training(private val store: Store, json: JSONObject) {
    // Until you choose otherwise, the plan and training days are the 14-week plan's (dumbbell full body, Tue/Thu/Sat), as in the web app.
    private val defaultPlan = json.optJSONObject("goalPlan")?.optString("routineId").orEmpty()
    private val defaultDays = json.optJSONObject("goalPlan")?.optJSONArray("trainingDays")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: listOf(1, 3, 5)
    private fun strings(a: JSONArray?) = a?.let { (0 until it.length()).map { i -> it.getString(i) } } ?: emptyList()

    val ladders: List<Ladder> = json.getJSONArray("categories").objects().map { c ->
        Ladder(c.getString("id"), c.getString("name"), c.optString("blurb"), c.getJSONArray("progressions").objects().map { p ->
            Step(p.getString("id"), p.getString("name"), p.optString("type") == "hold", p.optBoolean("perSide"), p.optString("overview"),
                strings(p.optJSONArray("primary")), strings(p.optJSONArray("secondary")),
                p.getJSONArray("levels").objects().map { it.getInt("sets") to it.getInt("target") },
                strings(p.optJSONArray("steps")), p.optString("harder"), p.optString("easier"))
        })
    }
    private val byId = ladders.associateBy { it.id }
    val plans: List<TrainingPlan> = json.getJSONArray("routines").objects().map { r ->
        TrainingPlan(r.getString("id"), r.getString("name"), r.optString("desc"), r.getJSONArray("sessions").let { s -> (0 until s.length()).map { strings(s.getJSONArray(it)) } })
    }

    fun ladder(id: String) = byId[id]
    private val cfg get() = store.life("cfg") ?: JSONObject()
    val plan: TrainingPlan get() = plans.firstOrNull { it.id == cfg.optString("routineId") } ?: plans.firstOrNull { it.id == defaultPlan } ?: plans.first()
    val days: List<Int> get() = cfg.optJSONArray("trainingDays")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: defaultDays

    fun choosePlan(id: String) = store.lifePut("cfg", cfg.with("routineId" to id))
    fun toggleDay(d: Int) = store.lifePut("cfg", cfg.with("trainingDays" to JSONArray((if (d in days) days - d else days + d).sorted())))

    /** The index of the step you are on in [ladder], and how many of its three levels you have finished. */
    fun current(ladder: Ladder): Int = (store.life("cur")?.optInt(ladder.id, 0) ?: 0).coerceIn(0, ladder.steps.size - 1)
    fun levelsDone(step: Step): Int = store.life("lv")?.optInt(step.id, 0) ?: 0
    fun workingLevel(step: Step): Int = (levelsDone(step) + 1).coerceAtMost(3)
    fun target(step: Step): Pair<Int, Int> = step.levels[(workingLevel(step) - 1).coerceIn(0, step.levels.size - 1)]

    /** Today's ladders, or empty on a rest day. Sessions rotate week by week like the web app's. */
    fun session(day: String): List<Ladder> {
        val d = LocalDate.parse(day); val k = days.indexOf(d.dayOfWeek.value)
        if (k < 0 || plan.sessions.isEmpty()) return emptyList()
        val week = ChronoUnit.WEEKS.between(LocalDate.of(2024, 1, 1), d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))).toInt()
        return plan.sessions[(week * days.size + k).mod(plan.sessions.size)].mapNotNull { byId[it] }
    }

    /** Have you done anything on this ladder yet? */
    fun started(ladder: Ladder) = store.life("cur")?.has(ladder.id) == true || ladder.steps.any { levelsDone(it) > 0 }

    /** Done in the app, or ticked by hand in Routine: either way today's workout counts as done everywhere. */
    fun didWorkout(day: String) = store.life("w:$day") != null || store.get(day, "rt:workout") == 1f

    /**
     * Save a finished workout. [results]: for each ladder, what you did in each set.
     * Hitting the target in every set finishes a level; the third level moves you to the next step of the ladder.
     * Returns the names of the steps you levelled up on.
     */
    fun finish(day: String, results: Map<Ladder, List<Int>>): List<String> {
        val up = mutableListOf<String>()
        var lv = store.life("lv") ?: JSONObject(); var cur = store.life("cur") ?: JSONObject()
        val log = JSONArray()
        results.forEach { (ladder, sets) ->
            val step = ladder.steps[current(ladder)]; val (n, target) = target(step)
            log.put(obj("ladder" to ladder.id, "step" to step.id, "sets" to JSONArray(sets)))
            if (sets.size >= n && sets.all { it >= target } && levelsDone(step) < 3) {
                val done = levelsDone(step) + 1
                lv = lv.with(step.id to done); up += step.name
                if (done >= 3 && current(ladder) < ladder.steps.size - 1) cur = cur.with(ladder.id to current(ladder) + 1)
            }
        }
        store.lifePut("lv", lv); store.lifePut("cur", cur)
        store.lifePut("w:$day", obj("at" to System.currentTimeMillis(), "sets" to log))
        store.set(day, "rt:workout", 1f)
        return up
    }
}
