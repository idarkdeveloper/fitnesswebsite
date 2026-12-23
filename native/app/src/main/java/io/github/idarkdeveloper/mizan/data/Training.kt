package io.github.idarkdeveloper.mizan.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** One step of an exercise ladder, e.g. "Wall Pushups". [levels] are the three targets to work through. */
data class Step(
    val id: String, val name: String, val hold: Boolean, val perSide: Boolean, val overview: String,
    val primary: List<String>, val secondary: List<String>, val levels: List<Pair<Int, Int>>,   // sets to target (reps or seconds)
    val steps: List<String>, val harder: String, val easier: String, val cues: List<String> = emptyList(),
    /** Dumbbell weight in kg (0 = that step is done with bodyweight); null for the bodyweight exercises. */
    val weight: Double? = null,
)

/** An exercise ladder: a list of steps from easiest to hardest, e.g. "Pushups". */
data class Ladder(val id: String, val name: String, val blurb: String, val steps: List<Step>)

data class TrainingPlan(val id: String, val name: String, val desc: String, val sessions: List<List<String>>)

/** A body part a focus routine can be built around. */
data class FocusPart(val id: String, val label: String, val desc: String)

/** The choice inside a routine id "focus:legs+arms:db". [gear]: "db" = dumbbells and bench too, "bw" = bodyweight only. */
data class FocusChoice(val parts: List<String>, val gear: String)

fun focusOf(id: String): FocusChoice? = Regex("^focus:([a-z+]+):(db|bw)$").find(id)?.let { FocusChoice(it.groupValues[1].split("+"), it.groupValues[2]) }

/** A YouTube link (watch, youtu.be, shorts, embed, live) or a bare 11-character id; null for anything else. */
fun youtubeId(text: String): String? {
    val t = text.trim()
    if (Regex("[A-Za-z0-9_-]{11}").matches(t)) return t
    return Regex("(?:youtu\\.be/|[?&]v=|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})").find(t)?.groupValues?.get(1)
}

/** A challenge of the Progress tab: the first five steps of one exercise. */
data class Challenge(val id: String, val ladder: String, val name: String)

/** A badge of the Progress tab. [num] is shown on the medal, when the badge is about a number. */
data class Badge(val id: String, val name: String, val hint: String, val num: Int?, val earned: Boolean)

/** The result of saving a workout, one line per exercise. */
data class Result(val progId: String, val outcome: Outcome, val unlocked: String?, /** The new best set and the old one, when this workout beat it. */ val record: Pair<Int, Int>? = null)

data class Summary(val results: List<Result>, val newBadges: List<Badge>)

/** A step together with its exercise and its position in it. */
data class Found(val ladder: Ladder, val index: Int, val step: Step)

/**
 * The training side of the app: which ladders exist, where you are on each, and what today's session is.
 * Progress is kept in the planner map: "cur" { ladder -> step index }, "lv" { step -> levels finished (0..3) },
 * "tr" { routineId, trainingDays [1 = Monday .. 7 = Sunday] }, and "wo:<id>" for each saved workout (see [Workout]).
 */
class Training(val store: Store, private val json: JSONObject) {
    // Until you choose otherwise, the plan and training days are the 14-week plan's (dumbbell full body, Tue/Thu/Sat), as in the web app.
    private val defaultPlan = json.optJSONObject("goalPlan")?.optString("routineId").orEmpty()
    private val defaultDays = json.optJSONObject("goalPlan")?.optJSONArray("trainingDays")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: listOf(1, 3, 5)
    private fun strings(a: JSONArray?) = a?.let { (0 until it.length()).map { i -> it.getString(i) } } ?: emptyList()

    val ladders: List<Ladder> = json.getJSONArray("categories").objects().map { c ->
        Ladder(c.getString("id"), c.getString("name"), c.optString("blurb"), c.getJSONArray("progressions").objects().map { p ->
            Step(p.getString("id"), p.getString("name"), p.optString("type") == "hold", p.optBoolean("perSide"), p.optString("overview"),
                strings(p.optJSONArray("primary")), strings(p.optJSONArray("secondary")),
                p.getJSONArray("levels").objects().map { it.getInt("sets") to it.getInt("target") },
                strings(p.optJSONArray("steps")), p.optString("harder"), p.optString("easier"), strings(p.optJSONArray("cues")),
                if (p.has("weight")) p.getDouble("weight") else null)
        })
    }
    private val byId = ladders.associateBy { it.id }
    val plans: List<TrainingPlan> = json.getJSONArray("routines").objects().map { r ->
        TrainingPlan(r.getString("id"), r.getString("name"), r.optString("desc"), r.getJSONArray("sessions").let { s -> (0 until s.length()).map { strings(s.getJSONArray(it)) } })
    }

    fun ladder(id: String) = byId[id]
    private val cfg get() = store.life("tr") ?: JSONObject()
    val plan: TrainingPlan get() = cfg.optString("routineId").let { id ->
        focusOf(id)?.let { focusPlan(it.parts, it.gear) } ?: plans.firstOrNull { it.id == id } ?: plans.firstOrNull { it.id == defaultPlan } ?: plans.first()
    }

    /* ---------- Focus routines (app.js FOCUS_PARTS / FOCUS_POOL / focusRoutine) ---------- */
    val focusParts: List<FocusPart> = json.optJSONArray("focusParts")?.let { a -> (0 until a.length()).map { a.getJSONArray(it).let { p -> FocusPart(p.getString(0), p.getString(1), p.getString(2)) } } } ?: emptyList()
    private val focusPool: Map<String, List<String>> = json.optJSONObject("focusPool")?.let { o -> o.keys().asSequence().associateWith { strings(o.getJSONArray(it)) } } ?: emptyMap()
    val focus: FocusChoice? get() = focusOf(cfg.optString("routineId"))

    /**
     * The routine built around [parts] (app.js focusRoutine): each session is mostly the focus areas, plus a couple of
     * exercises for the rest of the body. Its id is what the web app stores in state.routineId.
     */
    fun focusPlan(parts: List<String>, gearChoice: String): TrainingPlan {
        val order = focusParts.map { it.id }
        var want = parts.ifEmpty { listOf("full") }.distinct().filter { it in order }.sortedBy { order.indexOf(it) }
        if (want.isEmpty() || "full" in want || want.size >= order.size - 1) want = listOf("full")
        val gear = if (gearChoice == "bw") "bw" else "db"
        fun label(k: String) = focusParts.first { it.id == k }.label
        fun pool(k: String) = focusPool.getValue(k).filter { it in byId && (gear != "bw" || !it.startsWith("db-")) }
        val full = want[0] == "full"
        val main = if (full) emptyList() else want
        val others = listOf("legs", "chest", "back", "core", "shoulders").filter { it !in main && !("arms" in main && it == "chest") }
        val extra = if (full) others.size else maxOf(0, 3 - main.size)
        fun per(k: String) = minOf(pool(k).size, if (main.size == 1) (if (pool(k).size > 4) 4 else 3) else if (main.size == 2) 3 else 2)
        val count = if (full || main.any { pool(it).size > per(it) }) 3 else 2
        val cap = if (main.size > 3) 6 else 99
        val sessions = (0 until count).map { s ->
            val ses = mutableListOf<String>()
            fun add(c: String?) { if (c != null && c !in ses) ses += c }
            for (i in 0 until 4) for (k in main) { val p = pool(k); val n = per(k); if (i < n && ses.size < cap) add(p[(s * n + i) % p.size]) }
            var i = 0
            while (i < extra && others.isNotEmpty()) {
                val p = pool(others[(if (full) i else s + i) % others.size]).filter { it !in ses }
                add(p.getOrNull(s % maxOf(1, p.size)))
                i++
            }
            ses.toList()
        }
        val short = mapOf("core" to "Core", "legs" to "Legs", "chest" to "Chest", "back" to "Back", "shoulders" to "Shoulders", "arms" to "Arms")
        val names = if (main.size > 1) main.map { short.getValue(it) } else main.map(::label)
        val name = if (full) "Whole Body Mix" else "Focus: " + if (names.size > 1) "${names.dropLast(1).joinToString(", ")} & ${names.last()}" else names[0]
        val desc = "${if (full) focusParts[0].desc else "Built around ${names.joinToString(", ").lowercase()}."} ${if (gear == "bw") "Bodyweight only." else "With your dumbbells and bench."}"
        return TrainingPlan("focus:${want.joinToString("+")}:$gear", name, desc, sessions)
    }

    /** Add or remove a body part ("Whole body" stands alone), as tapping it in the web app's routine sheet does. */
    fun toggleFocus(part: String, gear: String) {
        var parts = focus?.parts?.filter { it != "full" } ?: emptyList()
        parts = if (part == "full") listOf("full") else if (part in parts) parts - part else parts + part
        choosePlan(focusPlan(parts, gear).id)
    }

    /** Switching the equipment rebuilds a focus routine you already have. */
    fun focusGear(gear: String) { focus?.takeIf { it.gear != gear }?.let { choosePlan(focusPlan(it.parts, gear).id) } }
    val days: List<Int> get() = cfg.optJSONArray("trainingDays")?.let { a -> (0 until a.length()).map { a.getInt(it) } } ?: defaultDays

    fun choosePlan(id: String) = store.lifePut("tr", cfg.with("routineId" to id))
    /** False when [d] is your only training day: the web app keeps at least one. */
    fun toggleDay(d: Int): Boolean {
        if (days == listOf(d)) return false
        store.lifePut("tr", cfg.with("trainingDays" to JSONArray((if (d in days) days - d else days + d).sorted())))
        return true
    }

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

    /** The web app's isStarted(): you have a current step on this exercise. */
    fun isStarted(ladder: Ladder) = store.life("cur")?.has(ladder.id) == true
    fun isMastered(step: Step) = levelsDone(step) >= 3

    /** Sets that reached the target for this level in the latest workout that logged it (the "1 / 2" of the levels card). */
    fun setsHit(step: Step, level: Int): Int {
        val (sets, target) = step.levels[level - 1]
        val e = store.workouts().asReversed().firstNotNullOfOrNull { w -> w.entries.firstOrNull { it.progId == step.id && it.level == level } }
        return e?.let { minOf(sets, it.values.count { v -> v >= target }) } ?: 0
    }

    /** Have you done anything on this ladder yet? */
    fun started(ladder: Ladder) = store.life("cur")?.has(ladder.id) == true || ladder.steps.any { levelsDone(it) > 0 }

    private val found: Map<String, Found> = ladders.flatMap { l -> l.steps.mapIndexed { i, s -> s.id to Found(l, i, s) } }.toMap()
    fun find(progId: String): Found? = found[progId]
    val totalSteps get() = found.size
    fun masteredCount() = found.values.count { levelsDone(it.step) >= 3 }

    /** Make [step] the one you are on ("Make this my current progression"). */
    fun setCurrent(ladder: Ladder, step: Int) = store.lifePut("cur", (store.life("cur") ?: JSONObject()).with(ladder.id to step))

    /* ---------- Warm-up ---------- */
    val moves: Map<String, Move> = json.optJSONObject("warmups")?.let { w ->
        w.keys().asSequence().associateWith { id ->
            val m = w.getJSONObject(id)
            Move(id, m.getString("name"), m.getString("how"), if (m.isNull("seconds")) null else m.getInt("seconds"), if (m.isNull("reps")) null else m.getInt("reps"), m.optBoolean("perSide"))
        }
    } ?: emptyMap()
    private val moveFor: Map<String, List<String>> = json.optJSONObject("warmupFor")?.let { w -> w.keys().asSequence().associateWith { strings(w.getJSONArray(it)) } } ?: emptyMap()
    fun warmupList(exercises: List<String>): List<String> = warmupIds(exercises, moveFor).filter { it in moves }
    fun warmupMinutes(list: List<String>): Int = warmupMinutes(list.mapNotNull { moves[it] })

    /** "About N min" for a session, as the web app estimates it. */
    fun minutes(session: List<Ladder>): Int {
        val sets = session.sumOf { target(it.steps[current(it)]).first }
        return maxOf(5, Math.round(sets * (store.restSeconds + 45) / 60.0).toInt()) + if (store.warmup && session.isNotEmpty()) warmupMinutes(warmupList(session.map { it.id })) else 0
    }

    /* ---------- Videos (videos.js); your own link from the account wins ---------- */
    private val videos = json.optJSONObject("videos")
    private val clips = json.optJSONObject("clips")
    private fun shared(progId: String) = Regex("^db-[a-z]+").find(progId)?.value
    private fun stock(progId: String) = videos?.optJSONArray(progId) ?: shared(progId)?.let { videos?.optJSONArray(it) }
    /** The link you chose yourself (the web app's state.videos). */
    fun ownVideo(progId: String): String? = store.life("videos")?.optString(progId)?.takeIf { it.isNotEmpty() }
    fun videoId(progId: String): String? = ownVideo(progId) ?: stock(progId)?.optString(0)?.takeIf { it.isNotEmpty() }
    /** "Title · Channel" of the suggested video, or "Your video". */
    fun videoCredit(progId: String): String = if (ownVideo(progId) != null) "Your video" else stock(progId)?.let { "${it.optString(1)} · ${it.optString(2)}" }.orEmpty()
    /** Mizan's own demo clip (asset path), shared by every weight step. */
    fun clip(progId: String): String? = (clips?.optString(progId)?.takeIf { it.isNotEmpty() } ?: shared(progId)?.let { clips?.optString(it) })?.takeIf { it.isNotEmpty() }
    fun setVideo(progId: String, id: String?) {
        if (id == null && store.life("videos")?.has(progId) == true) store.gone("videos.$progId")
        store.lifePut("videos", (store.life("videos") ?: JSONObject()).with(progId to id))
    }

    /* ---------- Starting and saving a workout ---------- */
    private fun entry(step: Step): DraftEntry = target(step).let { (sets, n) -> DraftEntry(step.id, List(sets) { n }, List(sets) { false }) }

    /** Start today's session: exercises not started yet begin at stage 1, with the warm-up if it is on. */
    fun start(day: String, now: Long = System.currentTimeMillis()) {
        val list = session(day); if (list.isEmpty()) return
        list.forEach { l -> if (store.life("cur")?.has(l.id) != true) setCurrent(l, 0) }
        val warm = if (store.warmup) Warm(warmupList(list.map { it.id })).takeIf { it.list.isNotEmpty() } else null
        store.changeDraft(Draft(day, list.map { entry(it.steps[current(it)]) }, now, warm).json())
    }

    /** "Log sets": one exercise, no warm-up, saved as "Quick log". */
    fun startQuick(day: String, progId: String, now: Long = System.currentTimeMillis()) {
        val step = find(progId)?.step ?: return
        store.changeDraft(Draft(day, listOf(entry(step)), now, quick = true).json())
    }

    /**
     * Save a workout (the web app's commitWorkout). [entries]: for each step, the values of the sets you marked done.
     * Returns null when nothing was done.
     */
    fun commit(day: String, entries: List<Pair<String, List<Int>>>, routineName: String, now: LocalTime = LocalTime.now()): Summary? {
        val done = entries.filter { it.second.isNotEmpty() && find(it.first) != null }
        if (done.isEmpty()) return null
        val before = badges(LocalDate.parse(day)).filter { it.earned }.map { it.id }.toSet()
        val history = store.workouts()      // before this one is added
        val results = done.map { (progId, values) ->
            val (ladder, index, step) = find(progId)!!
            val started = store.life("cur")?.has(ladder.id) == true
            val o = evaluate(step.levels, levelsDone(step), index, if (started) current(ladder) else index, ladder.steps.size, values)
            if (!started) setCurrent(ladder, index)
            if (o.leveledUp) store.lifePut("lv", (store.life("lv") ?: JSONObject()).with(step.id to o.level))
            if (o.unlocksNext) setCurrent(ladder, index + 1)
            val top = maxOf(0, values.maxOrNull() ?: 0)
            Result(progId, o, if (o.unlocksNext) ladder.steps[index + 1].id else null, beats(history, progId, top)?.let { top to it })
        }
        val at = LocalDate.parse(day).atTime(now).atZone(ZoneId.systemDefault()).toInstant()
        store.addWorkout(Workout(newId(), at, routineName, results.map { WorkoutEntry(it.progId, it.outcome.level, it.outcome.values, it.outcome.passed) }))
        store.set(day, "rt:workout", 1f)
        return Summary(results, badges(LocalDate.parse(day)).filter { it.earned && it.id !in before })
    }

    /* ---------- Streak, challenges and badges ---------- */
    fun streak(today: LocalDate = LocalDate.now()): Streak = streakOf(store.workouts().map { it.day }.toSet(), days, today)

    val challenges: List<Challenge> = json.optJSONArray("challenges")?.objects()?.map { Challenge(it.getString("id"), it.getString("cat"), it.getString("name")) }?.filter { it.ladder in byId } ?: emptyList()
    fun challengeSteps(c: Challenge): List<Step> = byId.getValue(c.ladder).steps.take(5)
    fun joined(c: Challenge) = store.life("joined")?.has(c.id) == true
    /** Join, and put the exercise on your progress board at its first step if you had not started it (the web app's join). */
    fun join(c: Challenge) {
        store.lifePut("joined", (store.life("joined") ?: JSONObject()).with(c.id to todayKey()))
        byId[c.ladder]?.let { if (!isStarted(it)) setCurrent(it, 0) }
    }

    fun badges(today: LocalDate = LocalDate.now()): List<Badge> {
        val best = streak(maxOf(today, LocalDate.now())).best
        val trained = store.workouts().map { it.day }.toSet().size
        val mastered = masteredCount()
        val started = ladders.count { store.life("cur")?.has(it.id) == true }
        val streaks = json.optJSONArray("streakBadges")?.objects()?.map { it.getInt("n").let { n -> Badge(it.getString("id"), it.getString("name"), "Train $n scheduled days in a row", n, best >= n) } } ?: emptyList()
        return streaks + listOf(
            Badge("w1", "First Rep", "Log your first workout", null, trained >= 1),
            Badge("w10", "Ten Down", "Train on 10 different days", 10, trained >= 10),
            Badge("w50", "Half Century", "Train on 50 different days", 50, trained >= 50),
            Badge("m1", "First Mastery", "Complete level 3 of any progression", null, mastered >= 1),
            Badge("m5", "Five Mastered", "Master 5 stages", 5, mastered >= 5),
            Badge("m20", "Twenty Mastered", "Master 20 stages", 20, mastered >= 20),
            Badge("x6", "Explorer", "Start 6 exercises", 6, started >= 6),
        ) + challenges.map { c -> val steps = challengeSteps(c); Badge(c.id, c.name, "Finish all ${steps.size * 3} steps of the ${c.name}", null, steps.sumOf { levelsDone(it) } >= steps.size * 3) }
    }

    /** Workouts saved by an earlier version of this app ("w:<day>") become ordinary history entries. */
    private fun migrate() {
        store.lifeList("w:").forEach { (day, o) ->
            runCatching {
                val entries = o.getJSONArray("sets").objects().map { e ->
                    val level = (store.life("lv")?.optInt(e.getString("step")) ?: 0).coerceIn(1, 3)
                    WorkoutEntry(e.getString("step"), level, e.getJSONArray("sets").ints(), false)
                }
                store.addWorkout(Workout("native-$day", java.time.Instant.ofEpochMilli(o.getLong("at")), plan.name, entries))
            }
            store.lifePut("w:$day", null)
        }
    }

    /** Done in the app, or ticked by hand in Routine: either way that day's workout counts as done. */
    fun didWorkout(day: String) = store.workedOut(day) || store.get(day, "rt:workout") == 1f

    init { migrate() }
}
