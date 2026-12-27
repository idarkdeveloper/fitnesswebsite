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
    /** Progress photos: only on this phone, outside everything that is backed up, synced or exported (see Photos.kt). */
    val photos = Photos(java.io.File(context.noBackupFilesDir, "photos"), java.io.File(context.cacheDir, "capture"))
    private val prefs = context.getSharedPreferences("mizan", Context.MODE_PRIVATE)
    private val log = mutableStateMapOf<String, Float>()

    /* ---------- Two-way sync bookkeeping (see Sync.kt) ---------- */
    /** Where the sync state and the backups of the account are kept. */
    val syncDir = java.io.File(context.filesDir, "sync")
    /** Goes up when you sign out or delete everything, so a sync that is still running gives up. */
    var epoch = 0; private set
    /** What YOU removed since the last sync, as register paths and "meals:<id>" / "workouts:<id>". Only these are deleted in the account. */
    private val removed: MutableSet<String> = LinkedHashSet(prefs.getStringSet("removed", emptySet()) ?: emptySet())
    private var quiet = false
    val removedPaths: Set<String> get() = removed.toSet()
    fun gone(path: String) { if (!quiet && removed.add(path)) prefs.edit().putStringSet("removed", removed.toSet()).apply() }
    fun consumeRemoved(paths: Set<String>) { if (removed.removeAll(paths)) prefs.edit().putStringSet("removed", removed.toSet()).apply() }
    /** Changes made while this runs come from the account, so they are not recorded as your removals. */
    fun <T> quietly(block: () -> T): T { val before = quiet; quiet = true; try { return block() } finally { quiet = before } }

    var syncOn by mutableStateOf(prefs.getBoolean("syncOn", false)); private set
    fun changeSyncOn(on: Boolean) { syncOn = on; prefs.edit().putBoolean("syncOn", on).apply() }
    var lastSync by mutableStateOf(prefs.getLong("lastSync", 0L)); private set
    var lastSyncResult by mutableStateOf(prefs.getString("lastSyncResult", "") ?: ""); private set
    fun noteSync(result: String, at: Long? = null) {
        lastSyncResult = result
        if (at != null) lastSync = at
        prefs.edit().putString("lastSyncResult", result).putLong("lastSync", lastSync).apply()
    }

    var name by mutableStateOf(prefs.getString("name", "") ?: "")
        private set

    var waterGoal by mutableStateOf(prefs.getFloat("waterGoal", 2500f)); private set     // ml
    var stepGoal by mutableStateOf(prefs.getFloat("stepGoal", 8000f)); private set
    var sleepGoal by mutableStateOf(prefs.getFloat("sleepGoal", 450f)); private set     // minutes (7 h 30 min)
    var theme by mutableStateOf(prefs.getString("theme", "garden") ?: "garden"); private set

    fun changeGoals(water: Float = waterGoal, steps: Float = stepGoal, sleep: Float = sleepGoal) {
        waterGoal = water; stepGoal = steps; sleepGoal = sleep
        prefs.edit().putFloat("waterGoal", water).putFloat("stepGoal", steps).putFloat("sleepGoal", sleep).apply()
    }

    /** "New here? How levels work" was closed (the web app's seenIntro; this phone only). */
    var seenIntro by mutableStateOf(prefs.getBoolean("seenIntro", false)); private set
    fun dismissIntro() { seenIntro = true; prefs.edit().putBoolean("seenIntro", true).apply() }

    /** The web app's profile.email: only for you, never uploaded. */
    var profileEmail by mutableStateOf(prefs.getString("profileEmail", "") ?: ""); private set
    fun changeProfileEmail(value: String) { profileEmail = value.trim().take(80); prefs.edit().putString("profileEmail", profileEmail).apply() }

    /** Follow your own weight plan (life "goalplan", if you have one): each new phase sets its step goal once, so a goal you change yourself stays until the next. */
    fun followPlan(today: String) {
        val g = goalPlan() ?: return
        val week = g.weekOf(today)
        if (week <= g.weeks) planPhase((g.phase(week.coerceAtLeast(1)) ?: g.phases.first()).steps)
    }

    internal fun planPhase(steps: Int) {
        val h = life("hp") ?: JSONObject()
        if (h.optInt("planStepsSet") != steps) {
            // planStepsSet is not uploaded, so a sync can bring an older one back: change the goal only once per phase here.
            if (prefs.getInt("planStepsHere", 0) != steps) changeGoals(steps = steps.toFloat())
            lifePut("hp", h.with("planStepsSet" to steps))
        }
        prefs.edit().putInt("planStepsHere", steps).apply()
    }

    /* ---------- First-time setup and the account: this phone only, never synced ---------- */
    /** The setup is over or was not needed. A phone that used the app before the setup existed ("planSeeded") never sees it. */
    var setupDone by mutableStateOf(prefs.getBoolean("setupDone", prefs.contains("planSeeded"))); private set
    /** Offer the account once there is something worth saving (a workout or a meal). */
    var offerAccount by mutableStateOf(prefs.getBoolean("offerAccount", false)); private set
    fun finishSetup(offer: Boolean) {
        setupDone = true; offerAccount = offer
        prefs.edit().putBoolean("setupDone", true).putBoolean("offerAccount", offer).apply()
    }
    fun closeOffer() { offerAccount = false; prefs.edit().putBoolean("offerAccount", false).apply() }
    /** When you agreed that your data is stored in your account. */
    var consentAt: Long
        get() = prefs.getLong("consentAt", 0L)
        set(v) { prefs.edit().putLong("consentAt", v).apply() }

    fun changeTheme(id: String) { theme = id; prefs.edit().putString("theme", id).apply() }

    /** Everything this app has saved, as one JSON text (for a backup you can keep or share). */
    fun export(): String = JSONObject().apply {
        put("app", "mizan-native"); put("name", name)
        put("goals", JSONObject().put("water", waterGoal.toDouble()).put("steps", stepGoal.toDouble()).put("sleep", sleepGoal.toDouble()).put("weight", (goalWeight ?: 0f).toDouble()))
        put("reminders", reminders.json())
        put("log", JSONObject().also { o -> for ((k, v) in log) o.put(k, v.toDouble()) })
        put("life", JSONObject().also { o -> for ((k, v) in life) o.put(k, v) })
        put("stock", stock); put("careshop", careshop)
        put("meals", JSONArray(mealLog))
        put("grocery", grocery)
        put("foods", JSONObject().also { o -> for ((k, v) in savedFoods) o.put(k, v) })
    }.toString(2)

    /* ---------- Workout settings (the web app's restSeconds, warmup and voice) ---------- */
    var restSeconds by mutableStateOf(prefs.getInt("restSeconds", 90)); private set
    var warmup by mutableStateOf(prefs.getBoolean("warmup", true)); private set
    var voice by mutableStateOf(prefs.getBoolean("voice", true)); private set
    /** Planned weekly loss in kg (the web app's hprofile.rate). */
    val rate: Float get() = (life("hp")?.optDouble("rate", 0.0)?.takeIf { it > 0 } ?: 0.5).toFloat()
    fun changeRest(seconds: Int) { restSeconds = seconds.coerceIn(5, 600); prefs.edit().putInt("restSeconds", restSeconds).apply() }
    fun changeWarmup(on: Boolean) { warmup = on; prefs.edit().putBoolean("warmup", on).apply() }
    fun changeVoice(on: Boolean) { voice = on; prefs.edit().putBoolean("voice", on).apply() }

    /**
     * The workout in progress as JSON (see [Draft]), or null. The web app keeps this in sessionStorage; here it is kept in the
     * preferences so it survives the activity being recreated, a tab change and the app being closed. Never synced or exported.
     */
    var draft by mutableStateOf(prefs.getString("draft", null)); private set
    fun changeDraft(json: String?) { draft = json; prefs.edit().apply { if (json == null) remove("draft") else putString("draft", json) }.apply() }

    /* ---------- Care products and the dm list: the web app's state.stock and state.careshop (see Stock.kt) ---------- */
    private fun saved(key: String) = runCatching { JSONObject(prefs.getString(key, "{}") ?: "{}") }.getOrDefault(JSONObject())
    /** id -> the product. Replaced on every change, never edited in place. */
    var stock by mutableStateOf(saved("stock")); private set
    /** id -> 1 for what was put on the dm list by hand. */
    var careshop by mutableStateOf(saved("careshop")); private set

    fun stockPut(id: String, item: JSONObject?) {
        if (item == null && !stock.has(id)) return
        stock = stock.with(id to item)
        if (item == null) gone("stock.$id")
        prefs.edit().putString("stock", stock.toString()).apply()
    }

    fun careshopPut(id: String, on: Boolean) {
        if (!on && !careshop.has(id)) return
        careshop = careshop.with(id to (if (on) 1 else null))
        if (!on) gone("careshop.$id")
        prefs.edit().putString("careshop", careshop.toString()).apply()
    }

    /** The last weather answer (the web app's local "pf-weather"): never synced or exported. See Weather.kt. */
    var weatherCache by mutableStateOf(saved("weather").takeIf { it.has("at") }); private set
    fun changeWeather(value: JSONObject?) { weatherCache = value; prefs.edit().putString("weather", value?.toString() ?: "{}").apply() }

    /* ---------- Phone features ---------- */
    /** The reminder settings (the web app's `reminders`). An earlier version only had a water on/off switch. */
    var reminders by mutableStateOf(prefs.getString("reminders", null)?.let { runCatching { ReminderSettings.from(JSONObject(it)) }.getOrNull() }
        ?: ReminderSettings(water = ReminderSettings.Water(enabled = prefs.getBoolean("waterReminder", false)))); private set
    fun changeReminders(value: ReminderSettings) { reminders = value; prefs.edit().putString("reminders", value.json().toString()).apply() }
    /** "Prayer time notifications": this phone only, because the website cannot send them. Never synced. */
    var prayerAlerts by mutableStateOf(prefs.getBoolean("prayerAlerts", false)); private set
    fun changePrayerAlerts(on: Boolean) { prayerAlerts = on; prefs.edit().putBoolean("prayerAlerts", on).apply() }
    val waterReminder: Boolean get() = reminders.water.enabled
    var healthConnected by mutableStateOf(prefs.getBoolean("health", false)); private set
    fun changeHealth(on: Boolean) { healthConnected = on; prefs.edit().putBoolean("health", on).apply() }
    /** What Health Connect last gave (the web app's `state.health`): this phone only, never synced or exported. See Health.kt. */
    var healthState by mutableStateOf(saved("hcState")); private set
    fun changeHealthState(value: JSONObject?) { healthState = value ?: JSONObject(); prefs.edit().putString("hcState", healthState.toString()).apply() }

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

    /** The address a sign-in email was last sent to, so an opened link knows whose it is. */
    var pendingEmail: String
        get() = prefs.getString("pendingEmail", "") ?: ""
        set(v) { prefs.edit().putString("pendingEmail", v).apply() }
    fun signedIn(email: String, refresh: String) { this.email = email; prefs.edit().putString("email", email).putString("refresh", refresh).apply() }
    /** Sign-ins that were left on this phone but not yet ended on the server (Sync.endSignIns). */
    var endingTokens: Set<String>
        get() = prefs.getStringSet("ending", null)?.toSet().orEmpty()
        set(v) { prefs.edit().putStringSet("ending", v).apply() }
    fun signedOut() {
        if (refreshToken.isNotEmpty()) endingTokens = endingTokens + refreshToken
        val holds = if (lastImport > 0) email else ""      // whose data was brought in here
        epoch++; email = ""; prefs.edit().remove("email").remove("refresh").remove("lastSync").remove("lastSyncResult").apply()
        lastSync = 0L; lastSyncResult = ""
        SyncState(syncDir).forget(holds)
    }

    /**
     * Bring the account's data (the web app's sync document) into this app. Nothing is sent back.
     * For every item the account has, the account's copy replaces the one on this phone; items only this phone has are kept.
     * Returns how many log entries and planner entries were brought in.
     */
    fun importCloud(data: JSONObject, fromAccount: Boolean = true): Pair<Int, Int> = quietly {
        data.optJSONObject("profile")?.let { p -> p.optString("name").takeIf { it.isNotBlank() }?.let { rename(it) }; p.optString("theme").takeIf { it.isNotBlank() }?.let { changeTheme(it) } }
        data.optJSONObject("hprofile")?.let { h ->
            changeGoals(h.optDouble("waterGoal", waterGoal.toDouble()).toFloat(), h.optDouble("stepGoal", stepGoal.toDouble()).toFloat(), h.optDouble("sleepGoal", sleepGoal.toDouble()).toFloat())
            if (h.has("goalWeight") && !h.isNull("goalWeight")) changeGoalWeight(h.optDouble("goalWeight").toFloat().takeIf { it > 0f })
        }
        data.optJSONObject("hprofile")?.let { importProfile(it) }
        importFood(data)
        importGrocery(data)
        data.optJSONObject("stock")?.let { s -> for (k in s.keys()) s.optJSONObject(k)?.let { stockPut(k, SyncCore.copyObj(it)) } }
        data.optJSONObject("careshop")?.let { s -> for (k in s.keys()) careshopPut(k, s.opt(k).let { it != JSONObject.NULL && it != 0 && it != false }) }
        var logs = 0; var entries = 0
        data.optJSONObject("hlog")?.let { h ->
            for (k in h.keys()) {
                val v = h.optDouble(k)
                if (v.isNaN() || !k.contains('|')) continue
                // A different number from the account is not Health Connect's to replace (the web app's rule for typed numbers).
                if (log[k] != v.toFloat()) log.remove(k.substringBefore('|') + "|hc:" + k.substringAfter('|'))
                log[k] = v.toFloat(); logs++
            }
        }
        data.optJSONObject("life")?.let { l -> for (k in l.keys()) if (k !in NATIVE_LIFE && !k.startsWith("wo:")) l.optJSONObject(k)?.let { life[k] = SyncCore.copyObj(it); entries++ } }
        mergeInto("cur", data.optJSONObject("current"))
        mergeInto("lv", data.optJSONObject("levels"))
        // This app's own choice of plan and training days. It lives under "tr": "cfg" belongs to the web app.
        var tr = life["tr"] ?: JSONObject()
        data.optString("routineId").takeIf { it.isNotBlank() }?.let { theirs ->
            // Focus routines are not uploaded, so a choice made here stays while the account's own has not changed.
            val keep = theirs == tr.str("acct") && (theirs.startsWith("focus:") || tr.str("routineId").startsWith("focus:"))
            if (!keep) tr = tr.with("routineId" to theirs)
            tr = tr.with("acct" to theirs)
        }
        data.optJSONArray("trainingDays")?.let { a -> (0 until a.length()).map { a.optInt(it, -1) }.filter { it in 0..6 } }?.takeIf { it.isNotEmpty() }
            ?.let { d -> tr = tr.with("trainingDays" to JSONArray(d.map { if (it == 0) 7 else it }.sorted())) }   // the web counts Sunday as 0
        if (tr.length() > 0) life["tr"] = tr
        importTraining(data)
        if (fromAccount) lastImport = System.currentTimeMillis()
        persist()
        prefs.edit().putLong("lastImport", lastImport).apply()
        logs to entries
    }

    /** Copy [theirs] over the entry [key], keeping what only this phone has. */
    private fun mergeInto(key: String, theirs: JSONObject?) {
        if (theirs == null || theirs.length() == 0) return
        life[key] = SyncCore.copyObj(life[key]).also { mine -> for (k in theirs.keys()) mine.put(k, theirs.get(k)) }
    }

    private fun persist() {
        val lo = JSONObject(); for ((k, v) in log) lo.put(k, v.toDouble())
        val li = JSONObject(); for ((k, v) in life) li.put(k, v)
        prefs.edit().putString("log", lo.toString()).putString("life", li.toString()).apply()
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
        if (food == null) { if (myFoods.remove(id) != null) gone("foods.$id") } else myFoods[id] = food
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

    /* ---------- What you recorded on the grocery list: the web app's state.grocery (see Grocery.kt) ---------- */
    /** "<monday>|<ingredient>" -> 1, or an object. Replaced on every change, never edited in place. */
    var grocery by mutableStateOf(runCatching { JSONObject(prefs.getString("grocery", "{}") ?: "{}") }.getOrDefault(JSONObject())); private set

    private fun keepGrocery(next: JSONObject) { grocery = next; prefs.edit().putString("grocery", next.toString()).apply() }

    fun groceryPut(key: String, value: Any?) {
        if (value == null && !grocery.has(key)) return
        if (value == null) gone("grocery.$key")
        keepGrocery(grocery.with(key to value))
    }

    /**
     * The account's grocery notes, as a three-way merge against what the account held last time ("grocerySeen"): only
     * what changed there since then replaces or removes what is on this phone. After a sync, [applyMerged] also sets
     * what this phone sent in to the merged value.
     */
    private fun importGrocery(data: JSONObject) {
        val theirs = data.optJSONObject("grocery") ?: return
        val seen = runCatching { JSONObject(prefs.getString("grocerySeen", "{}") ?: "{}") }.getOrDefault(JSONObject())
        fun same(a: Any?, b: Any?) = SyncCore.stable(a) == SyncCore.stable(b)
        var next = grocery
        for (k in theirs.keys()) if (!seen.has(k) || !same(seen.opt(k), theirs.opt(k))) next = next.with(k to SyncCore.copy(theirs.opt(k)))
        for (k in seen.keys()) if (!theirs.has(k) && same(next.opt(k), seen.opt(k))) next = next.with(k to null)
        keepGrocery(next)
        prefs.edit().putString("grocerySeen", theirs.toString()).apply()
    }

    /** Once: earlier versions kept the ticks in the planner map as "gro:<monday>" { ingredient: true }. */
    private fun migrateGroceryTicks() {
        for ((monday, ticks) in lifeList("gro:")) {
            var next = grocery
            for (ing in ticks.keys()) if (ticks.optBoolean(ing) && !next.has("$monday|$ing")) next = next.with("$monday|$ing" to 1)
            keepGrocery(next)
            quietly { lifePut("gro:$monday", null) }
        }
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
        mergeInto("joined", data.optJSONObject("joined"))
        mergeInto("videos", data.optJSONObject("videos"))
        val deleted = life["wo-del"]
        data.optJSONArray("workouts")?.let { a ->
            for (i in 0 until a.length()) {
                val w = a.optJSONObject(i) ?: continue
                val id = w.optString("id")
                if (id.isNotEmpty() && w.optString("at").isNotEmpty() && deleted?.has(id) != true) life["wo:$id"] = w
            }
        }
    }

    /** Empty the log, planner, food and goal weight, keeping the sign-in and the backups: a backup file is about to replace them. Nothing is recorded as removed. */
    fun clearData() {
        log.clear(); life.clear(); changeMealLog(emptyList()); myFoods.clear(); grocery = JSONObject(); prefs.edit().remove("foods").remove("grocery").remove("grocerySeen").apply()
        goalWeight = null; prefs.edit().putFloat("goalWeight", 0f).apply(); persist()
    }

    /** Delete everything and start again. */
    fun reset() {
        epoch++; photos.wipe(); syncDir.deleteRecursively(); removed.clear(); syncOn = false; lastSync = 0L; lastSyncResult = ""
        log.clear(); life.clear(); eaten.clear(); myFoods.clear(); grocery = JSONObject(); stock = JSONObject(); careshop = JSONObject(); weatherCache = null; healthState = JSONObject(); prefs.edit().clear().apply()
        restSeconds = 90; warmup = true; voice = true; draft = null
        name = ""; email = ""; lastImport = 0L; reminders = ReminderSettings(); prayerAlerts = false; healthConnected = false; goalWeight = null; waterGoal = 2500f; stepGoal = 8000f; sleepGoal = 450f; theme = "garden"
        setupDone = false; offerAccount = false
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

    /** Everything in the daily log and the planner map, for the sync snapshot. */
    fun logEntries(): Map<String, Float> = log.toSortedMap()

    /** Did you tick or log anything on [day]? */
    fun active(day: String): Boolean = log.keys.any { it.startsWith("$day|") && !it.startsWith("$day|hc:") }

    /** You typed this number yourself: save it and stop Health Connect from replacing it. */
    fun setByHand(day: String, field: String, value: Float?) {
        // Saving an editor without changing Health Connect's number is not typing it: it keeps following Health Connect.
        if (value != null && get(day, field) == value && get(day, "hc:$field") == 1f) return
        if (value == null) log.remove("$day|hc:$field") else log["$day|hc:$field"] = 2f      // 2 = typed on this phone
        set(day, field, value)
    }

    fun set(day: String, field: String, value: Float?) {
        if (value == null) { if (log.remove("$day|$field") != null) gone("hlog.$day|$field") } else log["$day|$field"] = value
        val o = JSONObject()
        for ((k, v) in log) o.put(k, v.toDouble())
        prefs.edit().putString("log", o.toString()).apply()
    }

    /* ---------- The planner map: the same keys as the web app's state.life ----------
       "j:<day>" journal · "ev:<id>" event · "hab:<id>" habit · "g:<id>" goal · "b:<id>" book · "m:<id>" money entry
       "v:<id>" vision card · "n:<id>" note · "r:<monday>" Sunday reset · "areas" ratings · "cfg" { budget }
       Native only (never written to the account's life): "tr" { routineId, trainingDays }, "hp", and below.
       Training (not in the web's state.life): "cur", "lv", "joined", "videos" mirror the web's state.current / levels / joined / videos,
       "wo:<id>" is one entry of the web's state.workouts, "wo-del" remembers workouts deleted on this phone            */
    private val life = mutableStateMapOf<String, JSONObject>()

    init {
        runCatching {
            val o = JSONObject(prefs.getString("life", "{}") ?: "{}")
            for (k in o.keys()) life[k] = o.getJSONObject(k)
        }
        // Once: earlier versions kept the plan and training days inside "cfg", which is the web app's budget entry.
        life["cfg"]?.let { if (it.has("routineId") || it.has("trainingDays")) quietly { lifePut("cfg", it) } }
        migrateGroceryTicks()
    }

    /** Once: earlier versions saved the time a challenge was joined; the web app saves the day. */
    private fun migrateJoined() {
        if (prefs.getBoolean("joinedDays", false)) return
        var next = life["joined"] ?: return prefs.edit().putBoolean("joinedDays", true).apply()
        for (k in next.keys().asSequence().toList()) runCatching {
            next = next.with(k to java.time.Instant.parse(next.getString(k)).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString())
        }
        lifePut("joined", next)
        prefs.edit().putBoolean("joinedDays", true).apply()
    }

    /** Once: earlier versions fell back to one built-in routine when none was chosen. A phone that relied on it keeps it. */
    private fun keepOldRoutine() {
        if (!prefs.contains("planSeeded") || prefs.getBoolean("routineKept", false)) return
        prefs.edit().putBoolean("routineKept", true).apply()
        var tr = life["tr"] ?: JSONObject()
        if (tr.optString("routineId").isBlank()) tr = tr.with("routineId" to "dumbbell-full")
        if (!tr.has("trainingDays")) tr = tr.with("trainingDays" to JSONArray(listOf(2, 4, 6)))
        lifePut("tr", tr)
    }

    fun life(key: String): JSONObject? = life[key]
    fun lifeEntries(): Map<String, JSONObject> = life.toSortedMap()

    /** Every entry whose key starts with [prefix], as (id, entry), in a stable order. */
    fun lifeList(prefix: String): List<Pair<String, JSONObject>> =
        life.filterKeys { it.startsWith(prefix) }.toSortedMap().map { it.key.removePrefix(prefix) to it.value }

    /** Save (or with null, delete) one entry. Always pass a new object so the screens redraw. */
    fun lifePut(key: String, value: JSONObject?) {
        var next = value
        if (key == "cfg" && next != null && (next.has("routineId") || next.has("trainingDays"))) {
            var tr = life["tr"] ?: JSONObject()
            for (k in listOf("routineId", "trainingDays")) if (next.has(k)) tr = tr.with(k to next.get(k))
            life["tr"] = tr
            next = next.with("routineId" to null, "trainingDays" to null).takeIf { it.length() > 0 }
                ?: life[key]?.with("routineId" to null, "trainingDays" to null)?.takeIf { it.length() > 0 }
        }
        val old = life[key]
        if (next == null) {
            if (life.remove(key) != null) gone(if (key.startsWith("wo:")) "workouts:" + key.removePrefix("wo:") else "life.$key")
        } else {
            if (key == "hp" && old != null) for (k in old.keys()) if (!next.has(k)) gone("hprofile.$k")
            life[key] = next
        }
        val o = JSONObject()
        for ((k, v) in life) o.put(k, v)
        prefs.edit().putString("life", o.toString()).apply()
    }

    fun rename(value: String) {
        name = value.trim().take(40)
        prefs.edit().putString("name", name).apply()
    }

    fun changeGoalWeight(value: Float?) {
        if (value == null && goalWeight != null) gone("hprofile.goalWeight")
        goalWeight = value
        prefs.edit().putFloat("goalWeight", value ?: 0f).apply()
    }

    // Last, so that everything is loaded: run the migration, then note what a longer sync allow-list now covers.
    init {
        migrateJoined()
        keepOldRoutine()
        runCatching { upgradeSnapshot(this, SyncState(syncDir)) }
    }

    /** The most recent weight on or before [day], if any. */
    fun lastWeight(day: String): Float? =
        log.filterKeys { it.endsWith("|weight") && it.substringBefore('|') <= day }.maxByOrNull { it.key }?.value
}

/** Entries of the planner map that are this app's own: the account's "life" never replaces them and they are never written to it. */
internal val NATIVE_LIFE = setOf("cur", "lv", "hp", "tr", "joined", "videos", "wo-del")

private val IMPORTED_PROFILE = setOf("shiftDays", "dislikes", "bread", "sex", "age", "height", "activity", "rate", "adaptive", "wake", "sleepAt", "prayer", "ramadan", "land", "planStepsSet")

/** A short random id for new entries. */
fun newId(): String = java.util.UUID.randomUUID().toString().replace("-", "").take(8)

/** A copy of this object with some fields changed (entries are replaced, never edited in place). */
fun JSONObject.with(vararg pairs: Pair<String, Any?>): JSONObject =
    JSONObject(toString()).also { o -> pairs.forEach { (k, v) -> if (v == null) o.remove(k) else o.put(k, v) } }

fun obj(vararg pairs: Pair<String, Any?>): JSONObject = JSONObject().with(*pairs)
fun JSONObject.str(key: String): String = optString(key, "")
fun JSONArray.objects(): List<JSONObject> = (0 until length()).map { getJSONObject(it) }
