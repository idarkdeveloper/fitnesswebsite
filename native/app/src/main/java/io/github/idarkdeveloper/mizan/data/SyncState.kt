package io.github.idarkdeveloper.mizan.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/*
 * This phone's state as the web app's sync registers, and what has changed since the last sync.
 *
 * THE ALLOW-LIST. Only what is listed here is ever written to the account; everything else in the account's document
 * is passed through untouched. A value is written only when it differs from the SNAPSHOT (what this phone held right
 * after the last sync or import), so a conversion that loses something (a long name cut short) never causes a write.
 *
 *   hlog        "<day>|weight|steps|sleep|water|fast", the body fields (bodyfat ... calf, see BODY_LOG), "<day>|rt:<key>"
 *               (with rt:hab:<id> and rt:mobility; not rt:meal:, rt:workout, rt:care:), "<day>|care:<id>", "<day>|cs:<id>"
 *   hprofile    "shift|<Monday>", shiftDays, dislikes, bread, sex, age, height, activity, rate, adaptive, wake, sleepAt, prayer, ramadan, land,
 *               waterGoal, stepGoal, sleepGoal, goalWeight
 *   life        j: ev: hab: g: b: m: v: n: r: entries, "areas", "cfg" (the budget)
 *   grocery, stock, careshop    one register per key ("<monday>|<ingredient>", product id)
 *   videos, joined              one register per progression / challenge (an 11-character YouTube id / "YYYY-MM-DD")
 *   foods.*, current.*, restSeconds, warmup, reminders, routineId (ready-made or "focus:<parts>:<db|bw>"), trainingDays,
 *   profile.name, profile.theme
 *   levels      highest wins
 *   workouts, meals   combined by id; a deletion you made becomes a tombstone
 *
 * NOT listed, so never written: hprofile.planStepsSet (this app notes a phase without applying its step goal in cases
 * where the web app applies it, so the web app must not read ours), profile.pro, the web app's once-only flags
 * (shiftSeeded ...), meter, and anything this app does not know.
 *
 * A GROWING LIST. A phone that synced under a shorter list has no snapshot of what was added since, so everything it
 * holds would look new and go up over the account. [upgradeSnapshot] first records what the phone holds now; only
 * changes made after that are uploaded. Raise [ALLOW_LIST] and extend [addedSince] when adding to the list.
 */

/** The web app's MEASURES (cm), COMP and COMP_MORE. */
private val BODY_LOG = setOf("bodyfat", "muscle", "visceral", "bmi", "ffm", "subfat", "bodywater", "skeletal", "bone", "protein", "bmr", "metage",
    "waist", "chest", "hips", "neck", "shoulder", "abdomen", "armL", "arm", "forearmL", "forearm", "thighL", "thigh", "calfL", "calf")
private val HLOG_FIELDS = setOf("weight", "steps", "sleep", "water", "fast")
private val PROFILE_KEYS = listOf("shiftDays", "dislikes", "bread", "sex", "age", "height", "activity", "rate", "adaptive", "wake", "sleepAt", "prayer", "ramadan", "land")
private val GOAL_KEYS = listOf("waterGoal", "stepGoal", "sleepGoal", "goalWeight")
private val SHIFT = Regex("shift\\|\\d{4}-\\d{2}-\\d{2}")
private val LIFE_ENTRY = Regex("(j|ev|hab|g|b|m|v|n|r):.+")
private val DAY = Regex("\\d{4}-\\d{2}-\\d{2}")
private val SINGLE = listOf("restSeconds", "warmup", "reminders", "routineId", "trainingDays", "profile.name", "profile.theme")
private val ADDED_MAPS = setOf("grocery", "stock", "careshop", "videos", "joined")
private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val FOCUS_ORDER = listOf("core", "legs", "chest", "back", "shoulders", "arms")
private const val ALLOW_LIST = 4

/** A routine id exactly as the web app writes one: focusRoutine() sorts the parts, and six of them become "full". */
internal fun webRoutineId(id: String): Boolean {
    if (!id.startsWith("focus:")) return id.isNotBlank()
    val parts = focusOf(id)?.parts ?: return false
    return parts == listOf("full") || (parts.size < FOCUS_ORDER.size && parts == FOCUS_ORDER.filter { it in parts })
}

/** Was [path] put on the list after version [list] of it? 2 added the maps and body fields, 3 fasting, 4 the state for public holidays. */
private fun addedSince(path: String, list: Int) =
    (list < 2 && (path.substringBefore('.') in ADDED_MAPS || (path.startsWith("hlog.") && path.substringAfter('|') in BODY_LOG))) ||
        (list < 3 && (path == "hprofile.ramadan" || (path.startsWith("hlog.") && path.substringAfter('|') == "fast"))) ||
        (list < 4 && path == "hprofile.land")

fun syncedLogField(f: String): Boolean = f in HLOG_FIELDS || f in BODY_LOG || f.startsWith("care:") || f.startsWith("cs:") ||
    (f.startsWith("rt:") && f != "rt:workout" && !f.startsWith("rt:meal:") && !f.startsWith("rt:care:"))

fun syncedProfileKey(k: String) = k in PROFILE_KEYS || k in GOAL_KEYS || SHIFT.matches(k)
fun syncedLifeKey(k: String) = LIFE_ENTRY.matches(k) || k == "areas" || k == "cfg"

/** Is [path] a register this phone may write? */
fun syncedPath(path: String): Boolean {
    if (path in SINGLE) return true
    val head = path.substringBefore('.'); val tail = path.substringAfter('.', "")
    if (tail.isEmpty()) return false
    return when (head) {
        "hlog" -> DAY.matches(tail.substringBefore('|')) && syncedLogField(tail.substringAfter('|', ""))
        "hprofile" -> syncedProfileKey(tail)
        "life" -> syncedLifeKey(tail)
        "foods", "current", "grocery", "stock", "careshop", "videos", "joined" -> true
        else -> false
    }
}

/** A stored float as the JSON number the web app would have: 2500 not 2500.0, 80.5 not 80.5000001. */
internal fun jsonNumber(f: Float): Any? {
    if (!f.isFinite()) return null
    val d = f.toString().toDouble()
    return if (d == Math.rint(d) && Math.abs(d) < 1e15) d.toLong() else d
}

/** What this phone holds of the synced parts, in the document's own shapes. */
data class Export(
    val regs: Map<String, Any>,
    val workouts: List<JSONObject>,
    val meals: List<JSONObject>,
    val levels: Map<String, Int>,
) {
    fun items(collection: String) = if (collection == "workouts") workouts else meals
    fun ids(collection: String): Set<String> = items(collection).mapTo(LinkedHashSet()) { it.str("id") }
}

/** The current values of every allow-listed register: the inverse of what [Store.importCloud] does. */
fun Store.exportRegs(): Map<String, Any> {
    val out = LinkedHashMap<String, Any>()
    fun put(path: String, v: Any?) { if (v != null && v != JSONObject.NULL && syncedPath(path)) out[path] = SyncCore.copy(v)!! }
    for ((key, v) in logEntries()) put("hlog.$key", if (key.substringAfter('|').startsWith("cs:")) v.toLong() else jsonNumber(v))
    val hp = hp()
    for (k in hp.keys()) if (k !in GOAL_KEYS) put("hprofile.$k", hp.get(k))
    put("hprofile.waterGoal", jsonNumber(waterGoal)); put("hprofile.stepGoal", jsonNumber(stepGoal)); put("hprofile.sleepGoal", jsonNumber(sleepGoal))
    put("hprofile.goalWeight", goalWeight?.let { jsonNumber(it) })
    for ((key, v) in lifeEntries()) if (syncedLifeKey(key)) {
        // "cfg" holds only the web app's fields here; strip ours once more in case anything put them there.
        put("life.$key", if (key == "cfg") v.with("routineId" to null, "trainingDays" to null).takeIf { it.length() > 0 } else v)
    }
    for ((id, f) in savedFoods) put("foods.$id", f)
    for (k in grocery.keys()) grocery.get(k).takeIf { it is Number || it is JSONObject }?.let { put("grocery.$k", it) }
    for (k in stock.keys()) put("stock.$k", stock.optJSONObject(k))
    for (k in careshop.keys()) if (onDmByHand(k)) put("careshop.$k", 1)
    life("videos")?.let { v -> for (k in v.keys()) (v.opt(k) as? String)?.takeIf { VIDEO_ID.matches(it) }?.let { put("videos.$k", it) } }
    life("joined")?.let { j -> for (k in j.keys()) (j.opt(k) as? String)?.takeIf { DAY.matches(it) }?.let { put("joined.$k", it) } }
    life("cur")?.let { c -> for (k in c.keys()) put("current.$k", c.optInt(k)) }
    put("restSeconds", restSeconds); put("warmup", warmup); put("reminders", reminders.json())
    val tr = life("tr")
    put("routineId", tr?.str("routineId")?.takeIf { webRoutineId(it) })
    tr?.optJSONArray("trainingDays")?.ints()?.takeIf { it.isNotEmpty() }?.let { d -> put("trainingDays", JSONArray(d.map { it % 7 }.sorted())) }   // the web counts Sunday as 0
    put("profile.name", name.takeIf { it.isNotBlank() }); put("profile.theme", theme.takeIf { it.isNotBlank() })
    return out
}

private fun Store.workoutEntries(): List<JSONObject> = lifeList("wo:").filter { (id, w) -> w.opt("id") == id && w.opt("at") is String }.map { SyncCore.copyObj(it.second) }

/** Workouts and eaten food that are complete enough for the web app to accept. */
fun Store.exportCollections(): Map<String, List<JSONObject>> = mapOf(
    "workouts" to workoutEntries(),
    "meals" to mealLog.filter { it.opt("id") is String && it.opt("at") is String && (it.opt("kcal") as? Number)?.toDouble()?.isFinite() == true }.map { SyncCore.copyObj(it) },
)

fun Store.exportLevels(): Map<String, Int> = life("lv")?.let { l -> l.keys().asSequence().associateWith { l.optInt(it) }.filterValues { it in 1..3 } } ?: emptyMap()

fun Store.exportSync(): Export {
    val c = exportCollections()
    return Export(exportRegs(), c.getValue("workouts"), c.getValue("meals"), exportLevels())
}

/** Set (or with null, remove) one register on this phone: the write side of [exportRegs]. */
fun Store.applyRegister(path: String, value: Any?) {
    if (!syncedPath(path)) return
    val v = value?.takeIf { it != JSONObject.NULL }
    val head = path.substringBefore('.'); val tail = path.substringAfter('.', "")
    val num = (v as? Number)?.toFloat()
    when {
        path == "restSeconds" -> (v as? Number)?.let { changeRest(it.toInt()) }
        path == "warmup" -> (v as? Boolean)?.let { changeWarmup(it) }
        path == "reminders" -> (v as? JSONObject)?.let { changeReminders(ReminderSettings.from(it)) }
        path == "profile.name" -> (v as? String)?.let { rename(it) }
        path == "profile.theme" -> (v as? String)?.let { changeTheme(it) }
        path == "routineId" -> (v as? String)?.let { lifePut("tr", (life("tr") ?: JSONObject()).with("routineId" to it)) }
        path == "trainingDays" -> (v as? JSONArray)?.let { a -> lifePut("tr", (life("tr") ?: JSONObject()).with("trainingDays" to JSONArray(a.ints().map { if (it == 0) 7 else it }.sorted()))) }
        head == "hlog" -> set(tail.substringBefore('|'), tail.substringAfter('|'), num)
        path == "hprofile.waterGoal" -> num?.let { changeGoals(water = it) }
        path == "hprofile.stepGoal" -> num?.let { changeGoals(steps = it) }
        path == "hprofile.sleepGoal" -> num?.let { changeGoals(sleep = it) }
        path == "hprofile.goalWeight" -> changeGoalWeight(num)
        head == "hprofile" -> lifePut("hp", hp().with(tail to SyncCore.copy(v)))
        head == "life" -> lifePut(tail, (v as? JSONObject)?.let { SyncCore.copyObj(it) })
        head == "foods" -> foodPut(tail, (v as? JSONObject)?.let { SyncCore.copyObj(it) })
        head == "current" -> lifePut("cur", (life("cur") ?: JSONObject()).with(tail to (v as? Number)?.toInt()))
        head == "grocery" -> groceryPut(tail, SyncCore.copy(v))
        head == "stock" -> if (v == null || v is JSONObject) stockPut(tail, (v as? JSONObject)?.let { SyncCore.copyObj(it) })
        head == "careshop" -> careshopPut(tail, v != null && v != 0 && v != false)
        head == "videos" || head == "joined" -> if (v != null || life(head)?.has(tail) == true) lifePut(head, (life(head) ?: JSONObject()).with(tail to v))
    }
}

/** A change made on this phone that the account does not have yet. [value] null = removed. */
data class Pending(val value: Any?, val at: String)

/**
 * Kept in the app's files (documents can be large): the last synced document and version, the snapshot, and the changes
 * not yet uploaded. [owner] is the account this phone's data was synced with; it survives signing out.
 */
class SyncState(private val dir: File) {
    class Data(
        var owner: String = "",
        var version: Long = 0,
        var base: JSONObject? = null,
        var snapRegs: Map<String, Any>? = null,
        var snapIds: Set<String> = emptySet(),
        val pending: MutableMap<String, Pending> = LinkedHashMap(),
        /** Deletions to upload: id -> time. */
        val tombstones: MutableMap<String, String> = LinkedHashMap(),
        /** Ids that were in an upload we started, so deleting one later counts even if the answer got lost. */
        var sent: Set<String> = emptySet(),
        /** Which version of the allow-list [snapRegs] was taken with. */
        var list: Int = ALLOW_LIST,
    )

    private val file = File(dir, "state.json")

    /** A file that cannot be read counts as no state: then nothing is stamped and the account wins. */
    fun load(): Data = runCatching {
        val o = JSONObject(file.readText())
        fun strings(a: JSONArray?) = if (a == null) emptySet() else (0 until a.length()).mapTo(LinkedHashSet()) { a.getString(it) }
        Data(
            o.optString("owner"), o.optLong("version"), o.optJSONObject("base"),
            o.optJSONObject("snapRegs")?.let { s -> s.keys().asSequence().associateWith { s.get(it) } },
            strings(o.optJSONArray("snapIds")),
        ).also { d ->
            o.optJSONObject("pending")?.let { p -> for (k in p.keys()) p.getJSONObject(k).let { d.pending[k] = Pending(it.opt("v"), it.getString("t")) } }
            o.optJSONObject("tombstones")?.let { t -> for (k in t.keys()) d.tombstones[k] = t.getString(k) }
            d.sent = strings(o.optJSONArray("sent"))
            d.list = o.optInt("list", 1)
        }
    }.getOrElse { Data() }

    fun save(d: Data) {
        val o = JSONObject().put("owner", d.owner).put("version", d.version).put("base", d.base)
        o.put("snapRegs", d.snapRegs?.let { s -> JSONObject().also { j -> s.forEach { (k, v) -> j.put(k, v) } } })
        o.put("snapIds", JSONArray(d.snapIds))
        o.put("pending", JSONObject().also { p -> d.pending.forEach { (k, v) -> p.put(k, JSONObject().put("t", v.at).put("v", v.value)) } })
        o.put("tombstones", JSONObject(d.tombstones as Map<*, *>))
        o.put("sent", JSONArray(d.sent))
        o.put("list", d.list)
        dir.mkdirs()
        val tmp = File(dir, "state.tmp")
        tmp.writeText(o.toString())
        if (!tmp.renameTo(file)) throw java.io.IOException("could not save the sync state")
    }

    /** Signed out: forget the document and the changes, but remember whose data this phone holds. */
    fun forget(holdsDataOf: String = "") { val owner = load().owner.ifEmpty { holdsDataOf }; if (owner.isEmpty()) file.delete() else runCatching { save(Data(owner = owner)) } }

    /* ---------- Backups of the account, so a bad write can be undone by hand ---------- */
    fun backup(name: String, text: String, stamp: String) {
        dir.mkdirs()
        val safe = stamp.replace(Regex("[^0-9T]"), "")
        var f = File(dir, "$name-$safe.json"); var n = 1
        while (f.exists()) f = File(dir, "$name-$safe-${n++}.json")
        f.writeText(text)
        backups(name).dropLast(5).forEach { it.delete() }
    }

    /** Oldest first. */
    fun backups(name: String = "backup"): List<File> = (dir.listFiles { f -> f.name.startsWith("$name-") && f.name.endsWith(".json") } ?: emptyArray()).sortedBy { it.name }
}

/**
 * The snapshot was taken under a shorter allow-list: add what this phone holds now of the parts added since, so that
 * none of it is taken for a change. Run before anything else changes (Store does, when it is opened).
 */
fun upgradeSnapshot(store: Store, state: SyncState) {
    val d = state.load()
    if (d.list >= ALLOW_LIST) return
    d.snapRegs?.let { old ->
        val snap = LinkedHashMap(old)
        for ((p, v) in store.exportRegs()) if (addedSince(p, d.list)) snap[p] = v
        // Focus routines were not written before. A choice made while the account held one was held back too: it stays so.
        val choice = store.exportRegs()["routineId"] as? String
        val theirs = d.base?.optJSONObject("data")?.str("routineId").orEmpty()
        if (d.list < 2 && choice != null && (choice.startsWith("focus:") || theirs.startsWith("focus:"))) snap["routineId"] = choice
        d.snapRegs = snap
    }
    d.list = ALLOW_LIST
    state.save(d)
}

private val ABSENT = Any()
private fun same(a: Any?, b: Any?) = SyncCore.stable(a ?: ABSENT) == SyncCore.stable(b ?: ABSENT)

/**
 * The web app's noteSave: stamp what differs from the snapshot. A value that disappeared counts only if you removed it,
 * so nothing that goes missing for another reason is ever deleted in the account. Does nothing before the first sync or import.
 */
fun noteChanges(store: Store, state: SyncState, now: String, export: Export = store.exportSync()): SyncState.Data {
    upgradeSnapshot(store, state)
    val d = state.load()
    val snap = d.snapRegs ?: return d
    val removed = store.removedPaths
    for (p in export.regs.keys + snap.keys + d.pending.keys) {
        val value = export.regs[p]
        val changed = !same(value, snap[p]) && (value != null || (p in removed && p !in SINGLE))
        if (!changed) d.pending.remove(p)
        else if (d.pending[p]?.let { same(it.value, value) } != true) d.pending[p] = Pending(value, now)
    }
    for (c in SyncCore.COLLECTIONS) {
        val here = export.ids(c)
        for (path in removed) if (path.startsWith("$c:")) {
            val id = path.substringAfter(':')
            if (id !in here && (id in d.snapIds || id in d.sent)) d.tombstones.getOrPut(id) { now }
        }
        here.forEach { d.tombstones.remove(it) }
    }
    state.save(d)
    return d
}

/** Workouts, meals and levels this phone has that [base] (the last synced document) does not. */
private fun newItems(export: Export, base: JSONObject?, collection: String): List<JSONObject> {
    val known = base?.optJSONObject("data")?.optJSONArray(collection)?.objects()?.mapTo(HashSet()) { it.str("id") } ?: hashSetOf<String>()
    return export.items(collection).filter { it.str("id") !in known }
}

/** The local side of a merge, and whether it brings anything the account does not have. */
data class LocalDoc(val doc: JSONObject, val contributes: Boolean)

/**
 * The account's document as just downloaded, plus only what changed on this phone. Starting from the newest document
 * (not an older copy) means nothing stale on the phone can be written back, even after the account was repaired by hand.
 * With no account document at all, the phone's values are all there is.
 */
fun buildLocal(d: SyncState.Data, export: Export, remote: JSONObject?): LocalDoc {
    val doc = if (remote != null) SyncCore.copyObj(remote) else JSONObject().put("schema", SyncCore.SCHEMA).put("gen", 0).put("data", JSONObject()).put("stamps", JSONObject()).put("deleted", JSONObject())
    // The generation we last saw: if the account's is higher, the merge lets the account win outright.
    d.base?.let { doc.put("gen", it.opt("gen")) }
    val data = doc.getJSONObject("data"); val stamps = doc.getJSONObject("stamps"); val deleted = doc.getJSONObject("deleted")
    var contributes = false
    if (remote == null) for ((p, v) in export.regs) { SyncCore.setRegister(data, p, v); contributes = true }
    for ((p, change) in d.pending) {
        if (!syncedPath(p)) continue
        var value = change.value
        // Keep any part of the reminders this app does not know about.
        if (p == "reminders" && value is JSONObject) value = overlay(data.optJSONObject("reminders"), value)
        SyncCore.setRegister(data, p, value)
        stamps.put(p, change.at); contributes = true
    }
    for ((id, at) in d.tombstones) if (!deleted.has(id)) { deleted.put(id, at); contributes = true }
    for (c in SyncCore.COLLECTIONS) {
        val list = data.optJSONArray(c) ?: JSONArray().also { data.put(c, it) }
        val there = list.objects().mapTo(HashSet()) { it.str("id") }
        for (item in newItems(export, d.base, c)) if (item.str("id") !in there && !deleted.has(item.str("id"))) { list.put(item); contributes = true }
    }
    val levels = data.optJSONObject("levels") ?: JSONObject().also { data.put("levels", it) }
    val known = d.base?.optJSONObject("data")?.optJSONObject("levels")
    for ((k, v) in export.levels) if (v > (known?.optInt(k, 0) ?: 0) && v > levels.optInt(k, 0)) { levels.put(k, v); contributes = true }
    for (k in listOf("profile", "current", "joined")) if (!data.has(k)) data.put(k, JSONObject())
    return LocalDoc(doc, contributes)
}

/** [mine] on top of [theirs], keeping their keys that I do not have, at every level. */
private fun overlay(theirs: JSONObject?, mine: JSONObject): JSONObject = SyncCore.copyObj(theirs).also { out ->
    for (k in mine.keys()) { val v = mine.get(k); out.put(k, if (v is JSONObject) overlay(out.optJSONObject(k), v) else v) }
}

/**
 * Take [merged] into this phone. Removes only what the account removed on purpose (a stamp with no value, or a tombstone),
 * or everything it no longer has after a reset there ([reset]). What you changed since [built] was taken stays.
 * Returns the new snapshot.
 */
fun applyMerged(store: Store, merged: JSONObject, built: Export, reset: Boolean): Pair<Map<String, Any>, Set<String>> {
    val now = store.exportSync()
    val data = merged.getJSONObject("data")
    val regs = SyncCore.registers(data)
    val stamps = merged.optJSONObject("stamps") ?: JSONObject()
    val deleted = merged.optJSONObject("deleted") ?: JSONObject()
    fun edited(p: String) = !same(built.regs[p], now.regs[p])
    val mine = SyncState(store.syncDir).load().pending.keys                  // what went into this merge from this phone
    store.quietly {
        store.importCloud(data)
        // importCloud keeps a grocery note or a routine of this phone while the account's has not changed since it was
        // last seen. For something this phone just sent in, the merged value is the answer, whichever side won.
        for (p in mine) {
            if (p.startsWith("grocery.")) store.applyRegister(p, regs[p])
            val routine = regs[p] as? String
            if (p == "routineId" && routine != null) store.lifePut("tr", (store.life("tr") ?: JSONObject()).with("routineId" to routine, "acct" to routine))
        }
        // A number that came from the account is not Health Connect's to replace any more (the web app's rule for typed numbers).
        for ((p, v) in regs) if (p.startsWith("hlog.") && !same(v, now.regs[p])) p.substringAfter('.').let { store.set(it.substringBefore('|'), "hc:" + it.substringAfter('|'), null) }
        // Removed in the account.
        for (p in now.regs.keys) if (p !in SINGLE && (regs[p] == null || regs[p] == JSONObject.NULL) && (reset || stamps.has(p))) store.applyRegister(p, null)
        fun drop(collection: String, gone: (String) -> Boolean) {
            if (collection == "workouts") store.lifeList("wo:").map { it.first }.filter(gone).forEach { store.lifePut("wo:$it", null) }
            else if (store.mealLog.any { gone(it.str("id")) }) store.changeMealLog(store.mealLog.filterNot { gone(it.str("id")) })
        }
        for (c in SyncCore.COLLECTIONS) {
            val kept = data.optJSONArray(c)?.objects()?.mapTo(HashSet()) { it.str("id") } ?: hashSetOf<String>()
            val dropped = built.ids(c) - now.ids(c)      // deleted while this sync was running
            drop(c) { it in dropped || deleted.has(it) || (reset && it !in kept) }
        }
        if (reset) store.life("lv")?.let { lv ->
            val theirs = data.optJSONObject("levels") ?: JSONObject()
            store.lifePut("lv", JSONObject().also { o -> for (k in lv.keys()) if (theirs.has(k)) o.put(k, theirs.get(k)) })
        }
        // Changed on this phone while the sync was running: the phone keeps it, and it goes up next time.
        for (p in built.regs.keys + now.regs.keys) if (edited(p)) store.applyRegister(p, now.regs[p])
        for ((k, v) in now.levels) if (v > (store.life("lv")?.optInt(k, 0) ?: 0) && v > (built.levels[k] ?: 0)) store.lifePut("lv", (store.life("lv") ?: JSONObject()).with(k to v))
    }
    val after = store.exportSync()
    val snap = LinkedHashMap(after.regs)
    for (p in built.regs.keys + now.regs.keys) if (edited(p)) { val old = built.regs[p]; if (old == null) snap.remove(p) else snap[p] = old }
    val ids = LinkedHashSet<String>()
    for (c in SyncCore.COLLECTIONS) { ids += after.ids(c); ids += built.ids(c) - now.ids(c) }
    return snap to ids
}

/**
 * After "Bring my data now": the imported document becomes the last synced one, so only later changes are uploaded.
 * Changes waiting from before stay only where the account has nothing for them (the import replaced the rest).
 */
fun noteImport(store: Store, state: SyncState, email: String, doc: JSONObject, version: Long) {
    val old = state.load()
    if (old.owner.isNotEmpty() && old.owner != email) return                   // another account's data is on this phone
    val export = store.exportSync()
    val theirs = SyncCore.registers(doc.getJSONObject("data"))
    val d = SyncState.Data(email, version, SyncCore.copyObj(doc), export.regs, SyncCore.COLLECTIONS.flatMapTo(LinkedHashSet()) { export.ids(it) })
    // Also kept: a grocery note or routine the import left as it was here, the account's being the one already seen.
    val before = old.base?.optJSONObject("data")?.let { SyncCore.registers(it) }
    val snap = LinkedHashMap(export.regs)
    for ((p, c) in old.pending) {
        val kept = (p.startsWith("grocery.") || p == "routineId") && before != null && same(theirs[p], before[p])
        if ((theirs[p] != null && !kept) || !same(c.value, export.regs[p])) continue
        d.pending[p] = c
        // The snapshot holds the account's value, so the change still counts as one.
        theirs[p]?.takeIf { it != JSONObject.NULL }?.let { snap[p] = it } ?: snap.remove(p)
    }
    d.snapRegs = snap
    state.save(d)
    store.consumeRemoved(store.removedPaths - d.pending.keys)     // a kept removal must still count as yours
}
