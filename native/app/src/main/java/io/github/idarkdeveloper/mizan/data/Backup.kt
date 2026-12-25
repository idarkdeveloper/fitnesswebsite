package io.github.idarkdeveloper.mizan.data

import org.json.JSONArray
import org.json.JSONObject

/*
 * Backup files in the web app's own shape (its "state", as Export data downloads it), so a file made by either app can be
 * imported into the other. Importing follows the web app: signed out it replaces what is on the phone, signed in it
 * merges the file in (this phone's values win). Files of this app's earlier "mizan-native" shape are read too.
 */

private val GOALS = listOf("waterGoal", "stepGoal", "sleepGoal", "goalWeight")

/** Is this log entry part of the web app's state? (Health Connect marks and this app's own ticks are not.) */
private fun webLog(field: String) = !field.startsWith("hc:") && field != "rt:workout" && !field.startsWith("rt:meal:") && !field.startsWith("rt:care:")

/** The planner entries a backup holds: what syncs, plus your own weight plan (which this app only reads). */
private fun backupLifeKey(k: String) = syncedLifeKey(k) || k == "goalplan"

private fun copyOf(o: JSONObject?) = SyncCore.copyObj(o)

/** Everything on this phone as a web app backup. */
fun Store.webBackup(): JSONObject {
    val log = JSONObject()
    for ((k, v) in logEntries()) if (webLog(k.substringAfter('|'))) log.put(k, jsonNumber(v))
    val profile = copyOf(hp()).with("waterGoal" to jsonNumber(waterGoal), "stepGoal" to jsonNumber(stepGoal), "sleepGoal" to jsonNumber(sleepGoal),
        "goalWeight" to goalWeight?.let { jsonNumber(it) })
    val planner = JSONObject()
    for ((k, v) in lifeEntries()) if (backupLifeKey(k)) planner.put(k, if (k == "cfg") v.with("routineId" to null, "trainingDays" to null) else copyOf(v))
    val r = reminders
    val tr = life("tr")
    val out = obj(
        "v" to 1,
        "profile" to obj("name" to name, "email" to profileEmail, "theme" to theme, "pro" to false),
        "life" to planner,
        "gardenDefault" to true,
        "restSeconds" to restSeconds, "voice" to voice, "warmup" to warmup,
        "current" to copyOf(life("cur")), "levels" to copyOf(life("lv")), "joined" to copyOf(life("joined")), "videos" to copyOf(life("videos")),
        "workouts" to JSONArray(lifeList("wo:").map { copyOf(it.second) }),
        "reminder" to obj("enabled" to r.daily.enabled, "time" to r.daily.time, "lastNotified" to ""),
        "planReminder" to obj("enabled" to r.plan.enabled, "day" to r.plan.day, "time" to r.plan.time, "lastNotified" to ""),
        "waterReminder" to obj("enabled" to r.water.enabled, "every" to r.water.every, "from" to r.water.from, "to" to r.water.to, "lastSlot" to ""),
        "hprofile" to profile, "hlog" to log,
        "foods" to JSONObject().also { o -> for ((k, v) in savedFoods) o.put(k, copyOf(v)) },
        "meals" to JSONArray(mealLog.map { copyOf(it) }),
        "grocery" to copyOf(grocery), "stock" to copyOf(stock), "careshop" to copyOf(careshop),
        "foodsSeeded" to true, "foodsSeededDE" to true, "foodsSeededOut" to true, "foodsSeededDrinks" to true,
        "hmigrated" to true, "progOrder" to 2,
    )
    tr?.str("routineId")?.takeIf { it.isNotBlank() }?.let { out.put("routineId", it) }
    tr?.optJSONArray("trainingDays")?.let { a -> out.put("trainingDays", JSONArray((0 until a.length()).map { a.getInt(it) % 7 }.sorted())) }   // the web counts Sunday as 0
    return out
}

/** The backup in [text] as a web state, or null when it is not a Mizan backup. */
fun readBackup(text: String): JSONObject? = runCatching {
    val o = JSONObject(text)
    when {
        o.opt("app") == "mizan-native" -> fromNative(o)
        o.opt("workouts") is JSONArray && o.opt("levels") is JSONObject -> o
        else -> null
    }
}.getOrNull()

private fun fromNative(o: JSONObject): JSONObject {
    val life = o.optJSONObject("life") ?: JSONObject()
    val goals = o.optJSONObject("goals") ?: JSONObject()
    var hp = copyOf(life.optJSONObject("hp"))
    for ((from, to) in listOf("water" to "waterGoal", "steps" to "stepGoal", "sleep" to "sleepGoal", "weight" to "goalWeight")) if (goals.optDouble(from, 0.0) > 0) hp = hp.with(to to goals.get(from))
    val planner = JSONObject(); val workouts = JSONArray(); val grocery = copyOf(o.optJSONObject("grocery"))
    for (k in life.keys()) {
        val v = life.optJSONObject(k) ?: continue
        when {
            k.startsWith("wo:") -> workouts.put(v)
            k.startsWith("gro:") -> v.keys().forEach { grocery.put("${k.removePrefix("gro:")}|$it", 1) }
            backupLifeKey(k) -> planner.put(k, v)
        }
    }
    val out = obj("profile" to obj("name" to o.optString("name")), "hprofile" to hp, "hlog" to (o.optJSONObject("log") ?: JSONObject()), "life" to planner,
        "current" to copyOf(life.optJSONObject("cur")), "levels" to copyOf(life.optJSONObject("lv")), "joined" to copyOf(life.optJSONObject("joined")),
        "workouts" to workouts, "meals" to (o.optJSONArray("meals") ?: JSONArray()), "foods" to (o.optJSONObject("foods") ?: JSONObject()), "grocery" to grocery)
    o.optJSONObject("reminders")?.let { out.put("reminders", it) }
    life.optJSONObject("tr")?.let { tr ->
        tr.str("routineId").takeIf { it.isNotBlank() }?.let { out.put("routineId", it) }
        tr.optJSONArray("trainingDays")?.let { a -> out.put("trainingDays", JSONArray((0 until a.length()).map { a.getInt(it) % 7 })) }
    }
    return out
}

/** Replace what is on this phone with the backup [file]. Nothing is marked as removed in the account. */
fun Store.replaceWithBackup(file: JSONObject) = quietly {
    clearData()
    val data = copyOf(file)
    // the web keeps the three reminders apart; the sync document and this app keep them together
    if (!data.has("reminders") && data.has("reminder")) data.put("reminders", obj("daily" to data.optJSONObject("reminder"), "plan" to data.optJSONObject("planReminder"), "water" to data.optJSONObject("waterReminder")))
    // the grocery notes are put in one by one: importCloud would take them for what the account held
    val bought = data.optJSONObject("grocery")
    data.remove("grocery")
    importCloud(data, fromAccount = false)
    changeProfileEmail(data.optJSONObject("profile")?.optString("email").orEmpty())
    if (data.has("voice")) changeVoice(data.optBoolean("voice", true))
    bought?.let { g -> for (k in g.keys()) groceryPut(k, g.get(k)) }
    markFoodsSeeded()
}

/**
 * Bring back what one of the copies in files/sync/ has and this phone doesn't: nothing here is removed or overwritten.
 * A copy is either the account's document or this app's own export. Workouts and meals that were deleted stay deleted,
 * because the account would remove them again. Returns how many entries came back, or null when [text] can't be read.
 */
fun Store.bringBack(text: String): Int? {
    val raw = runCatching { JSONObject(text) }.getOrNull() ?: return null
    val file = readBackup((raw.optJSONObject("data")?.takeIf { raw.has("schema") } ?: raw).toString()) ?: return null
    val state = SyncState(syncDir).load()
    val gone = state.tombstones.keys + listOf(raw, state.base).flatMap { d -> d?.optJSONObject("deleted")?.keys()?.asSequence()?.toList().orEmpty() }
    for (c in SyncCore.COLLECTIONS) file.optJSONArray(c)?.let { a ->
        file.put(c, JSONArray((0 until a.length()).mapNotNull { a.optJSONObject(it) }.filter { it.str("id") !in gone }))
    }
    fun size() = logEntries().size + lifeEntries().size + mealLog.size + savedFoods.size
    val before = size()
    mergeBackup(file)
    return size() - before
}

/** The web app's mergeImport: add what this phone doesn't have; levels keep the higher one; your settings stay. */
fun Store.mergeBackup(file: JSONObject) {
    fun addMissing(key: String, theirs: JSONObject?) {
        if (theirs == null) return
        var mine = copyOf(life(key)); var changed = false
        for (k in theirs.keys()) if (!mine.has(k)) { mine = mine.with(k to theirs.get(k)); changed = true }
        if (changed) lifePut(key, mine)
    }
    val deleted = life("wo-del")
    file.optJSONArray("workouts")?.let { a ->
        for (i in 0 until a.length()) {
            val w = a.optJSONObject(i) ?: continue
            val id = w.str("id")
            if (id.isNotEmpty() && w.str("at").isNotEmpty() && life("wo:$id") == null && deleted?.has(id) != true) lifePut("wo:$id", copyOf(w))
        }
    }
    file.optJSONObject("levels")?.let { theirs ->
        var mine = copyOf(life("lv")); var changed = false
        for (k in theirs.keys()) if (theirs.optInt(k) > mine.optInt(k, 0)) { mine = mine.with(k to theirs.optInt(k)); changed = true }
        if (changed) lifePut("lv", mine)
    }
    addMissing("cur", file.optJSONObject("current"))
    addMissing("joined", file.optJSONObject("joined"))
    val ids = mealLog.map { it.str("id") }.toSet()
    val meals = file.optJSONArray("meals")?.let { a -> (0 until a.length()).mapNotNull { a.optJSONObject(it) } }.orEmpty()
        .filter { it.str("id").isNotEmpty() && it.str("id") !in ids && !it.optDouble("kcal").isNaN() }
    // the planner: journal, calendar, habits, goals, books, money, notes
    file.optJSONObject("life")?.let { l ->
        for (k in l.keys()) if (backupLifeKey(k) && life(k) == null) l.optJSONObject(k)?.let { lifePut(k, if (k == "cfg") it.with("routineId" to null, "trainingDays" to null) else copyOf(it)) }
    }
    addMissing("videos", file.optJSONObject("videos"))
    file.optJSONObject("grocery")?.let { g -> for (k in g.keys()) if (!grocery.has(k)) groceryPut(k, g.get(k)) }
    file.optJSONObject("stock")?.let { s -> for (k in s.keys()) if (!stock.has(k)) s.optJSONObject(k)?.let { stockPut(k, copyOf(it)) } }
    file.optJSONObject("careshop")?.let { s -> for (k in s.keys()) if (!careshop.has(k)) careshopPut(k, s.opt(k).let { it != JSONObject.NULL && it != 0 && it != false }) }
    if (meals.isNotEmpty()) changeMealLog((mealLog + meals).sortedBy { it.str("at") })
    file.optJSONObject("hlog")?.let { h ->
        for (k in h.keys()) {
            val v = h.optDouble(k)
            if (v.isNaN() || '|' !in k || k.substringAfter('|').startsWith("hc:")) continue
            val day = k.substringBefore('|'); val field = k.substringAfter('|')
            if (get(day, field) == null) set(day, field, v.toFloat())
        }
    }
    file.optJSONObject("hprofile")?.let { h ->
        var mine = hp(); var changed = false
        for (k in h.keys()) if (k !in GOALS && !mine.has(k)) { mine = mine.with(k to h.get(k)); changed = true }
        if (changed) lifePut("hp", mine)
        if (goalWeight == null) h.optDouble("goalWeight", 0.0).takeIf { it > 0 }?.let { changeGoalWeight(it.toFloat()) }
    }
    file.optJSONObject("foods")?.let { f -> for (k in f.keys()) if (k !in savedFoods) f.optJSONObject(k)?.let { foodPut(k, copyOf(it)) } }
}
