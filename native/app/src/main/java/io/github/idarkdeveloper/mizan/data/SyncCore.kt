package io.github.idarkdeveloper.mizan.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * A port of the web app's sync-core.js (the merge rules), working on org.json documents. Pure: no Android, no I/O.
 * It must behave exactly like the JavaScript; SyncFixtureTest compares the two on cases written by
 * tools/native-sync-fixtures.js. Change both together or neither.
 *
 * Values in a document are never converted: numbers, unknown keys and nested objects are copied as they are.
 * In these functions Kotlin null means "absent" (JavaScript undefined) and JSONObject.NULL means JSON null.
 */
object SyncCore {
    const val SCHEMA = 1
    private const val SKEW_MS = 5 * 60 * 1000L

    val FIXED_REGS = listOf("profile.name", "profile.theme", "profile.pro", "routineId", "trainingDays", "restSeconds", "reminders", "warmup")
    val MAP_REGS = listOf("current", "joined", "hprofile", "hlog", "foods", "grocery", "videos", "stock", "careshop", "life")
    val COLLECTIONS = listOf("workouts", "meals")

    /* ---------- JSON helpers ---------- */

    fun isObj(v: Any?) = v is JSONObject

    /** A deep copy. Leaves (strings, numbers, booleans, null) are shared, so no number is ever re-parsed. */
    fun copy(v: Any?): Any? = when (v) {
        is JSONObject -> JSONObject().also { o -> for (k in v.keys()) o.put(k, copy(v.get(k))) }
        is JSONArray -> JSONArray().also { a -> for (i in 0 until v.length()) a.put(copy(v.get(i))) }
        else -> v
    }

    fun copyObj(o: JSONObject?): JSONObject = if (o == null) JSONObject() else copy(o) as JSONObject

    private fun number(n: Number): String {
        if (n is Int || n is Long || n is Short || n is Byte) return n.toString()
        val d = n.toDouble()
        if (!d.isFinite()) return "null"
        return if (d == Math.rint(d) && Math.abs(d) < 1e18) d.toLong().toString() else d.toString()
    }

    private fun quote(s: String, out: StringBuilder) {
        out.append('"')
        for (c in s) when {
            c == '"' || c == '\\' -> out.append('\\').append(c)
            c < ' ' -> out.append("\\u%04x".format(c.code))
            else -> out.append(c)
        }
        out.append('"')
    }

    private fun write(v: Any?, out: StringBuilder) {
        when (v) {
            null, JSONObject.NULL -> out.append("null")
            is JSONArray -> { out.append('['); for (i in 0 until v.length()) { if (i > 0) out.append(','); write(v.get(i), out) }; out.append(']') }
            is JSONObject -> {
                out.append('{')
                v.keys().asSequence().toList().sorted().forEachIndexed { i, k -> if (i > 0) out.append(','); quote(k, out); out.append(':'); write(v.get(k), out) }
                out.append('}')
            }
            is Number -> out.append(number(v))
            is Boolean -> out.append(v)
            else -> quote(v.toString(), out)
        }
    }

    /** Stable JSON: object keys sorted, so equal data gives equal strings. */
    fun stable(v: Any?): String = StringBuilder().also { write(v, it) }.toString()

    private fun truthy(v: Any?) = when (v) {
        null, JSONObject.NULL, false, "" -> false
        is Number -> v.toDouble() != 0.0
        else -> true
    }

    /* ---------- Time ---------- */

    private val ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC)
    fun iso(ms: Long): String = ISO.format(Instant.ofEpochMilli(ms))

    /** Date.parse for the forms the apps write; null where JavaScript would give NaN. */
    fun dateMs(s: Any?): Long? {
        val t = s as? String ?: return null
        return runCatching { Instant.parse(t).toEpochMilli() }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(t).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDate.parse(t).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
    }

    /* ---------- Registers ---------- */

    /** Flatten registers to path -> value. Map keys become "current.<cat>" etc. Absent values are not in the map. */
    fun registers(data: JSONObject): LinkedHashMap<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for (path in FIXED_REGS) {
            val a = path.substringBefore('.')
            out[path] = if (path.contains('.')) data.optJSONObject(a)?.opt(path.substringAfter('.')) else data.opt(a)
        }
        for (m in MAP_REGS) data.optJSONObject(m)?.let { o -> for (k in o.keys()) out["$m.$k"] = o.get(k) }
        return out
    }

    fun setRegister(data: JSONObject, path: String, value: Any?) {
        val i = path.indexOf('.')
        val head = if (i < 0) path else path.substring(0, i)
        val tail = if (i < 0) null else path.substring(i + 1)
        fun child() = data.optJSONObject(head) ?: JSONObject().also { data.put(head, it) }
        if (head in MAP_REGS) {
            val o = child()
            if (value == null || value == JSONObject.NULL) o.remove(tail!!) else o.put(tail!!, copy(value))
        } else {
            val o = if (tail != null) child() else data
            val key = tail ?: head
            if (value == null) o.remove(key) else o.put(key, copy(value))
        }
    }

    /* ---------- Validation ---------- */

    private fun isInt(v: Any?) = v is Number && v.toDouble().let { it.isFinite() && it == Math.floor(it) }
    private fun isFinite(v: Any?) = v is Number && v.toDouble().isFinite()
    private fun all(a: JSONArray, ok: (Any?) -> Boolean) = (0 until a.length()).all { ok(a.get(it)) }
    private fun values(o: JSONObject) = o.keys().asSequence().map { o.get(it) }
    private fun js(v: Any?) = when (v) { null -> "undefined"; is Number -> number(v); else -> v.toString() }

    /** Validate a downloaded document before trusting it. Returns the web app's error text, or null. */
    fun validateDoc(doc: Any?): String? {
        if (doc !is JSONObject) return "not an object"
        val schema = doc.opt("schema")
        if (!(schema is Number && schema.toDouble() == SCHEMA.toDouble())) return "unknown schema " + js(schema)
        val gen = doc.opt("gen")
        if (!isInt(gen) || (gen as Number).toDouble() < 0) return "bad gen"
        val d = doc.opt("data") as? JSONObject ?: return "no data"
        val workouts = d.opt("workouts") as? JSONArray
        if (workouts == null || !all(workouts) { it is JSONObject && it.opt("id") is String && it.opt("at") is String }) return "bad workouts"
        val levels = d.opt("levels") as? JSONObject
        if (levels == null || !values(levels).all { isInt(it) && (it as Number).toDouble() in 0.0..3.0 }) return "bad levels"
        if (d.opt("current") !is JSONObject || d.opt("joined") !is JSONObject || d.opt("profile") !is JSONObject) return "bad maps"
        if (doc.opt("stamps") !is JSONObject || doc.opt("deleted") !is JSONObject) return "bad meta"
        if (d.has("meals")) {
            val m = d.opt("meals") as? JSONArray
            if (m == null || !all(m) { it is JSONObject && it.opt("id") is String && it.opt("at") is String && isFinite(it.opt("kcal")) }) return "bad meals"
        }
        if (d.has("hlog")) {
            val h = d.opt("hlog") as? JSONObject
            if (h == null || !values(h).all { isFinite(it) }) return "bad hlog"
        }
        for (k in listOf("hprofile", "foods", "grocery", "videos", "stock", "careshop", "life", "reminders")) if (d.has(k) && d.opt(k) !is JSONObject) return "bad $k"
        return null
    }

    /* ---------- Merge ---------- */

    /** Has anything been logged or written here? Settings and the starter foods every device gets don't count. */
    fun hasEntries(d: JSONObject): Boolean =
        listOf("workouts", "levels", "current", "joined", "meals", "hlog", "stock", "grocery", "careshop", "videos").any { k -> ((d.opt(k) as? JSONArray)?.length() ?: (d.opt(k) as? JSONObject)?.length() ?: 0) > 0 } ||
            d.optJSONObject("life")?.keys()?.asSequence()?.any { it != "cfg" } == true

    data class Merged(val doc: JSONObject, val lostLocal: Boolean)

    private fun gen(doc: JSONObject) = doc.optLong("gen")

    fun merge(local: JSONObject?, remoteDoc: JSONObject?, nowIso: String): Merged {
        val nowMs = dateMs(nowIso) ?: System.currentTimeMillis()
        // No cloud copy yet: merge against an empty one so stamps still get clamped.
        val remote = remoteDoc ?: JSONObject().put("schema", SCHEMA).put("gen", local!!.opt("gen")).put("data", copy(local.getJSONObject("data")))
            .put("stamps", JSONObject()).put("deleted", JSONObject())
        if (local == null) return Merged(copyObj(remote), false)
        val ld = local.optJSONObject("data") ?: JSONObject()
        if (gen(local) != gen(remote)) {
            if (gen(remote) > gen(local)) {
                return Merged(copyObj(remote), hasEntries(ld))
            }
            return Merged(copyObj(local), false)
        }
        val rd = remote.getJSONObject("data")

        // Tombstones: union, keep the later time.
        val deleted = copyObj(local.optJSONObject("deleted"))
        remote.optJSONObject("deleted")?.let { r ->
            for (id in r.keys()) {
                val t = r.get(id)
                val old = deleted.opt(id)
                val a = dateMs(t); val b = dateMs(old)
                if (!truthy(old) || (a != null && b != null && a > b)) deleted.put(id, t)
            }
        }

        // Workouts and meals: union by id. Same id on both sides: keep remote's copy (they are never edited).
        fun unite(name: String): JSONArray {
            val byId = LinkedHashMap<String, JSONObject>()
            for (side in listOf(ld, rd)) side.optJSONArray(name)?.objects()?.forEach { byId[it.str("id")] = it }
            val kept = byId.values.filter { !truthy(deleted.opt(it.str("id"))) }
                .sortedWith { a, b -> a.str("at").compareTo(b.str("at")).takeIf { it != 0 } ?: a.str("id").compareTo(b.str("id")) }
            return JSONArray().also { out -> kept.forEach { out.put(copy(it)) } }
        }

        // Levels: highest wins.
        val levels = copyObj(ld.optJSONObject("levels"))
        rd.optJSONObject("levels")?.let { r ->
            for (k in r.keys()) {
                val v = r.get(k) as? Number ?: continue
                val mine = levels.opt(k) as? Number
                if (mine != null && mine.toDouble() >= v.toDouble()) continue
                levels.put(k, if (v.toDouble() > 0) v else 0)
            }
        }

        // Registers: newest stamp wins.
        val data = copyObj(rd).put("levels", levels)
        for (c in COLLECTIONS) data.put(c, unite(c))
        for (m in MAP_REGS) data.put(m, JSONObject())
        val lr = registers(ld)
        val rr = registers(rd)
        val lStamps = local.optJSONObject("stamps") ?: JSONObject()
        val rStamps = remote.optJSONObject("stamps") ?: JSONObject()
        val stamps = JSONObject()
        val paths = LinkedHashSet<String>().apply { addAll(lr.keys); addAll(rr.keys); addAll(lStamps.keys().asSequence()); addAll(rStamps.keys().asSequence()) }
        fun stampMs(s: Any?): Long = dateMs(s)?.let { minOf(it, nowMs + SKEW_MS) } ?: 0L
        fun defined(v: Any?) = v != null && v != JSONObject.NULL
        for (p in paths) {
            if (p !in FIXED_REGS && p.substringBefore('.') !in MAP_REGS) continue
            val ls = lStamps.opt(p)
            val rs = rStamps.opt(p)
            val lt = stampMs(ls)
            val rt = stampMs(rs)
            val useLocal = if (lt != rt) lt > rt else if (defined(lr[p]) != defined(rr[p])) defined(lr[p]) else false
            setRegister(data, p, if (useLocal) lr[p] else rr[p])
            val st = if (useLocal) ls else rs
            val t = if (useLocal) lt else rt
            // Store the clamped time, so a stamp from a broken clock can't keep winning later.
            if (truthy(st)) { val raw = dateMs(st); stamps.put(p, if (raw != null && t < raw) iso(t) else st) }
        }
        return Merged(JSONObject().put("schema", SCHEMA).put("gen", local.opt("gen")).put("data", data).put("stamps", stamps).put("deleted", deleted), false)
    }
}
