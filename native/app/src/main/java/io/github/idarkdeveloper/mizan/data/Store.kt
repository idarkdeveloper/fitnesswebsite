package io.github.idarkdeveloper.mizan.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/** Today's date as "YYYY-MM-DD", the same day key the web app uses. */
fun todayKey(): String = LocalDate.now().toString()

/**
 * Everything the app remembers, kept on the phone.
 * The daily log uses the web app's shape ("YYYY-MM-DD|field" -> number) so that sync can be added later
 * without converting anything: weight (kg), steps, sleep (minutes), water (ml), mood (0 rough .. 4 great).
 */
class Store(context: Context) {
    private val prefs = context.getSharedPreferences("mizan", Context.MODE_PRIVATE)
    private val log = mutableStateMapOf<String, Float>()

    var name by mutableStateOf(prefs.getString("name", "") ?: "")
        private set

    var waterGoal by mutableStateOf(prefs.getFloat("waterGoal", 2500f)); private set     // ml
    var stepGoal by mutableStateOf(prefs.getFloat("stepGoal", 9000f)); private set
    var sleepGoal by mutableStateOf(prefs.getFloat("sleepGoal", 450f)); private set     // minutes (7 h 30 min)
    var theme by mutableStateOf(prefs.getString("theme", "garden") ?: "garden"); private set

    fun changeGoals(water: Float = waterGoal, steps: Float = stepGoal, sleep: Float = sleepGoal) {
        waterGoal = water; stepGoal = steps; sleepGoal = sleep
        prefs.edit().putFloat("waterGoal", water).putFloat("stepGoal", steps).putFloat("sleepGoal", sleep).apply()
    }

    /** First run: start from the 14-week plan's goal weight and this phase's step goal (you can change both in Profile). */
    fun seedPlan(goalKg: Float, steps: Int) {
        if (!prefs.getBoolean("rateSeeded", false)) {
            prefs.edit().putBoolean("rateSeeded", true).apply()
            val h = life("hp") ?: JSONObject()
            if (!h.has("rate")) lifePut("hp", h.with("rate" to 1.0))
        }
        if (prefs.getBoolean("planSeeded", false)) return
        prefs.edit().putBoolean("planSeeded", true).apply()
        if (goalWeight == null) changeGoalWeight(goalKg)
        changeGoals(steps = steps.toFloat())
    }

    fun changeTheme(id: String) { theme = id; prefs.edit().putString("theme", id).apply() }

    /** Everything this app has saved, as one JSON text (for a backup you can keep or share). */
    fun export(): String = JSONObject().apply {
        put("app", "mizan-native"); put("name", name)
        put("goals", JSONObject().put("water", waterGoal.toDouble()).put("steps", stepGoal.toDouble()).put("sleep", sleepGoal.toDouble()).put("weight", (goalWeight ?: 0f).toDouble()))
        put("reminders", reminders.json())
        put("log", JSONObject().also { o -> for ((k, v) in log) o.put(k, v.toDouble()) })
        put("life", JSONObject().also { o -> for ((k, v) in life) o.put(k, v) })
        put("meals", JSONArray(mealLog))
        put("foods", JSONObject().also { o -> for ((k, v) in savedFoods) o.put(k, v) })
    }.toString(2)

    /* ---------- Workout settings (the web app's restSeconds, warmup and voice) ---------- */
    var restSeconds by mutableStateOf(prefs.getInt("restSeconds", 90)); private set
    var warmup by mutableStateOf(prefs.getBoolean("warmup", true)); private set
    var voice by mutableStateOf(prefs.getBoolean("voice", true)); private set
    /** Planned weekly loss in kg (the web app's hprofile.rate); the 14-week plan sets 1. */
    var rate by mutableStateOf(prefs.getFloat("rate", 1f)); private set
    fun changeRate(kg: Float) { rate = kg; prefs.edit().putFloat("rate", kg).apply() }
    fun changeRest(seconds: Int) { restSeconds = seconds.coerceIn(5, 600); prefs.edit().putInt("restSeconds", restSeconds).apply() }
    fun changeWarmup(on: Boolean) { warmup = on; prefs.edit().putBoolean("warmup", on).apply() }
    fun changeVoice(on: Boolean) { voice = on; prefs.edit().putBoolean("voice", on).apply() }

    /**
     * The workout in progress as JSON (see [Draft]), or null. The web app keeps this in sessionStorage; here it is kept in the
     * preferences so it survives the activity being recreated, a tab change and the app being closed. Never synced or exported.
     */
    var draft by mutableStateOf(prefs.getString("draft", null)); private set
    fun changeDraft(json: String?) { draft = json; prefs.edit().apply { if (json == null) remove("draft") else putString("draft", json) }.apply() }

    /* ---------- Phone features ---------- */
    /** The reminder settings (the web app's `reminders`). An earlier version only had a water on/off switch. */
    var reminders by mutableStateOf(prefs.getString("reminders", null)?.let { runCatching { ReminderSettings.from(JSONObject(it)) }.getOrNull() }
        ?: ReminderSettings(water = ReminderSettings.Water(enabled = prefs.getBoolean("waterReminder", false)))); private set
    fun changeReminders(value: ReminderSettings) { reminders = value; prefs.edit().putString("reminders", value.json().toString()).apply() }
    /** True once, the first time the app is opened: the moment to ask Android for permission to notify. */
    fun firstNotificationAsk(): Boolean = !prefs.getBoolean("askedNotify", false).also { prefs.edit().putBoolean("askedNotify", true).apply() }
    val waterReminder: Boolean get() = reminders.water.enabled
    var healthConnected by mutableStateOf(prefs.getBoolean("health", false)); private set
    fun changeHealth(on: Boolean) { healthConnected = on; prefs.edit().putBoolean("health", on).apply() }

    /** Read the daily log again from the phone's storage (a notification button may have added a glass while the app was closed). */
    fun reload() {
        runCatching {
            val o = JSONObject(prefs.getString("log", "{}") ?: "{}")
            log.keys.filter { !o.has(it) }.forEach { log.remove(it) }
            for (k in o.keys()) { val v = o.getDouble(k).toFloat(); if (log[k] != v) log[k] = v }
        }
    }

    /* ---------- Account: the sign-in kept on this phone ---------- */
    var email by mutableStateOf(prefs.getString("email", "") ?: ""); private set
    var lastImport by mutableStateOf(prefs.getLong("lastImport", 0L)); private set
    val refreshToken: String get() = prefs.getString("refresh", "") ?: ""

    fun signedIn(email: String, refresh: String) { this.email = email; prefs.edit().putString("email", email).putString("refresh", refresh).apply() }
    fun signedOut() { email = ""; prefs.edit().remove("email").remove("refresh").apply() }

    /**
     * Bring the account's data (the web app's sync document) into this app. Nothing is sent back.
     * For every item the account has, the account's copy replaces the one on this phone; items only this phone has are kept.
     * Returns how many log entries and planner entries were brought in.
     */
    fun importCloud(data: JSONObject): Pair<Int, Int> {
        data.optJSONObject("profile")?.let { p -> p.optString("name").takeIf { it.isNotBlank() }?.let { rename(it) }; p.optString("theme").takeIf { it.isNotBlank() }?.let { changeTheme(it) } }
        data.optJSONObject("hprofile")?.let { h ->
            changeGoals(h.optDouble("waterGoal", waterGoal.toDouble()).toFloat(), h.optDouble("stepGoal", stepGoal.toDouble()).toFloat(), h.optDouble("sleepGoal", sleepGoal.toDouble()).toFloat())
            if (h.optDouble("rate", 0.0) > 0) changeRate(h.optDouble("rate").toFloat())
            if (h.has("goalWeight") && !h.isNull("goalWeight")) changeGoalWeight(h.optDouble("goalWeight").toFloat().takeIf { it > 0f })
        }
        data.optJSONObject("hprofile")?.let { importProfile(it) }
        importFood(data)
        var logs = 0; var entries = 0
        data.optJSONObject("hlog")?.let { h -> for (k in h.keys()) { val v = h.optDouble(k); if (!v.isNaN() && k.contains('|')) { log[k] = v.toFloat(); logs++ } } }
        data.optJSONObject("life")?.let { l -> for (k in l.keys()) l.optJSONObject(k)?.let { life[k] = it; entries++ } }
        data.optJSONObject("current")?.takeIf { it.length() > 0 }?.let { life["cur"] = it }
        data.optJSONObject("levels")?.takeIf { it.length() > 0 }?.let { life["lv"] = it }
        var cfg = life["cfg"] ?: JSONObject()
        data.optString("routineId").takeIf { it.isNotBlank() && !it.startsWith("focus:") }?.let { cfg = cfg.with("routineId" to it) }
        data.optJSONArray("trainingDays")?.takeIf { it.length() > 0 }?.let { a -> cfg = cfg.with("trainingDays" to JSONArray((0 until a.length()).map { a.getInt(it).let { d -> if (d == 0) 7 else d } }.sorted())) }   // the web counts Sunday as 0
        if (cfg.length() > 0) life["cfg"] = cfg
        importTraining(data)
        val lo = JSONObject(); for ((k, v) in log) lo.put(k, v.toDouble())
        val li = JSONObject(); for ((k, v) in life) li.put(k, v)
        lastImport = System.currentTimeMillis()
        prefs.edit().putString("log", lo.toString()).putString("life", li.toString()).putLong("lastImport", lastImport).apply()
        return logs to entries
    }

    /** The web app's profile settings that this app also uses (kept under "hp" with the same names). */
    private fun importProfile(h: JSONObject) {
        var mine = life["hp"] ?: JSONObject()
        val theirShifts = h.keys().asSequence().any { it.startsWith("shift|") }
        if (theirShifts && !h.has("shift|2026-11-23") && mine.optString("shift|2026-11-23") == "evening") mine = mine.with("shift|2026-11-23" to null)   // drop our first-run guess
        for (k in h.keys()) if (k.startsWith("shift|") || k in IMPORTED_PROFILE) mine = mine.with(k to h.get(k))
        life["hp"] = mine
    }

    /* ---------- The food log ("meals") and "My foods" ("foods"), in the web app's shapes (see FoodLog.kt) ---------- */
    private val eaten = mutableStateListOf<JSONObject>()
    private val myFoods = mutableStateMapOf<String, JSONObject>()
    val mealLog: List<JSONObject> get() = eaten
    val savedFoods: Map<String, JSONObject> get() = myFoods

    init {
        runCatching { eaten.addAll(JSONArray(prefs.getString("meals", "[]") ?: "[]").objects()) }
        runCatching { val o = JSONObject(prefs.getString("foods", "{}") ?: "{}"); for (k in o.keys()) myFoods[k] = o.getJSONObject(k) }
    }

    /** Replace the whole log (entries are never edited in place). */
    fun changeMealLog(all: List<JSONObject>) {
        val next = all.toList()
        eaten.clear(); eaten.addAll(next)
        prefs.edit().putString("meals", JSONArray(next).toString()).apply()
    }

    fun foodPut(id: String, food: JSONObject?) {
        if (food == null) myFoods.remove(id) else myFoods[id] = food
        prefs.edit().putString("foods", JSONObject().also { o -> for ((k, v) in myFoods) o.put(k, v) }.toString()).apply()
    }

    /** The starter foods are added once, so one you remove stays removed. */
    val foodsSeeded: Boolean get() = prefs.getBoolean("foodsSeeded", false)
    fun markFoodsSeeded() = prefs.edit().putBoolean("foodsSeeded", true).apply()

    /** The account's eaten food and saved foods: its copy of an item wins, items only this phone has stay. */
    private fun importFood(data: JSONObject) {
        data.optJSONArray("meals")?.let { a ->
            val theirs = a.objects().filter { it.str("id").isNotEmpty() && it.str("day").isNotEmpty() && !it.optDouble("kcal").isNaN() }
            val ids = theirs.map { it.str("id") }.toSet()
            changeMealLog(eaten.filter { it.str("id") !in ids } + theirs)
        }
        data.optJSONObject("foods")?.let { f -> for (k in f.keys()) f.optJSONObject(k)?.let { foodPut(k, it) } }
    }

    /** All logged values of one field between two days, oldest first. */
    fun series(field: String, from: String, to: String): List<Pair<String, Float>> =
        log.entries.filter { it.key.substringAfter('|') == field && it.key.substringBefore('|').let { d -> d >= from && d <= to } }
            .map { it.key.substringBefore('|') to it.value }.sortedBy { it.first }

    /** The account's workout history, challenges, own videos and workout settings. Workouts are combined by id, as in the web app. */
    private fun importTraining(data: JSONObject) {
        if (data.has("restSeconds")) changeRest(data.optInt("restSeconds", restSeconds))
        if (data.has("warmup")) changeWarmup(data.optBoolean("warmup", true))
        data.optJSONObject("reminders")?.let { changeReminders(ReminderSettings.from(it)) }
        data.optJSONObject("joined")?.takeIf { it.length() > 0 }?.let { life["joined"] = it }
        data.optJSONObject("videos")?.takeIf { it.length() > 0 }?.let { life["videos"] = it }
        val deleted = life["wo-del"]
        data.optJSONArray("workouts")?.let { a ->
            for (i in 0 until a.length()) {
                val w = a.optJSONObject(i) ?: continue
                val id = w.optString("id")
                if (id.isNotEmpty() && w.optString("at").isNotEmpty() && deleted?.has(id) != true) life["wo:$id"] = w
            }
        }
    }

    /** Delete everything and start again. */
    fun reset() {
        log.clear(); life.clear(); eaten.clear(); myFoods.clear(); prefs.edit().clear().apply()
        restSeconds = 90; rate = 1f; warmup = true; voice = true; draft = null
        name = ""; email = ""; lastImport = 0L; reminders = ReminderSettings(); healthConnected = false; goalWeight = null; waterGoal = 2500f; stepGoal = 9000f; sleepGoal = 450f; theme = "garden"
        seed()
    }

    var goalWeight by mutableStateOf(prefs.getFloat("goalWeight", 0f).takeIf { it > 0f })
        private set

    init {
        runCatching {
            val o = JSONObject(prefs.getString("log", "{}") ?: "{}")
            for (k in o.keys()) log[k] = o.getDouble(k).toFloat()
        }
    }

    fun get(day: String, field: String): Float? = log["$day|$field"]

    /** Did you tick or log anything on [day]? */
    fun active(day: String): Boolean = log.keys.any { it.startsWith("$day|") && !it.startsWith("$day|hc:") }

    /** You typed this number yourself: save it and stop Health Connect from replacing it. */
    fun setByHand(day: String, field: String, value: Float?) { log.remove("$day|hc:$field"); set(day, field, value) }

    fun set(day: String, field: String, value: Float?) {
        if (value == null) log.remove("$day|$field") else log["$day|$field"] = value
        val o = JSONObject()
        for ((k, v) in log) o.put(k, v.toDouble())
        prefs.edit().putString("log", o.toString()).apply()
    }

    /* ---------- The planner map: the same keys as the web app's state.life ----------
       "j:<day>" journal · "ev:<id>" event · "hab:<id>" habit · "g:<id>" goal · "b:<id>" book · "m:<id>" money entry
       "v:<id>" vision card · "n:<id>" note · "r:<monday>" Sunday reset · "areas" ratings · "cfg" { budget }
       Training (not in the web's state.life): "cur", "lv", "joined", "videos" mirror the web's state.current / levels / joined / videos,
       "wo:<id>" is one entry of the web's state.workouts, "wo-del" remembers workouts deleted on this phone            */
    private val life = mutableStateMapOf<String, JSONObject>()

    init {
        runCatching {
            val o = JSONObject(prefs.getString("life", "{}") ?: "{}")
            for (k in o.keys()) life[k] = o.getJSONObject(k)
        }
        seed()
    }

    private fun seed() { seedSettings(life["hp"] ?: JSONObject())?.let { lifePut("hp", it) } }

    fun life(key: String): JSONObject? = life[key]

    /** Every entry whose key starts with [prefix], as (id, entry), in a stable order. */
    fun lifeList(prefix: String): List<Pair<String, JSONObject>> =
        life.filterKeys { it.startsWith(prefix) }.toSortedMap().map { it.key.removePrefix(prefix) to it.value }

    /** Save (or with null, delete) one entry. Always pass a new object so the screens redraw. */
    fun lifePut(key: String, value: JSONObject?) {
        if (value == null) life.remove(key) else life[key] = value
        val o = JSONObject()
        for ((k, v) in life) o.put(k, v)
        prefs.edit().putString("life", o.toString()).apply()
    }

    fun rename(value: String) {
        name = value.trim().take(24)
        prefs.edit().putString("name", name).apply()
    }

    fun changeGoalWeight(value: Float?) {
        goalWeight = value
        prefs.edit().putFloat("goalWeight", value ?: 0f).apply()
    }

    /** The most recent weight on or before [day], if any. */
    fun lastWeight(day: String): Float? =
        log.filterKeys { it.endsWith("|weight") && it.substringBefore('|') <= day }.maxByOrNull { it.key }?.value
}

private val IMPORTED_PROFILE = setOf("shiftDays", "dislikes", "bread", "sex", "age", "height", "activity", "rate", "adaptive", "wake", "sleepAt", "prayer")

/** A short random id for new entries. */
fun newId(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(8)

/** A copy of this object with some fields changed (entries are replaced, never edited in place). */
fun JSONObject.with(vararg pairs: Pair<String, Any?>): JSONObject =
    JSONObject(toString()).also { o -> pairs.forEach { (k, v) -> if (v == null) o.remove(k) else o.put(k, v) } }

fun obj(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().with(*pairs)
fun JSONObject.str(key: String): String = optString(key, "")
fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
