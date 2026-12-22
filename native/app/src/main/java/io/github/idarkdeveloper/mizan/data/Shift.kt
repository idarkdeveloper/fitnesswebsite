package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/*
 * Shift work, with the web app's rules (app.js "Shift work").
 * A shift is set per week: "shift|<Monday>" = morning | evening | off. Unset weeks alternate morning and evening
 * from the nearest earlier set week; weeks before the first set one have no shift. "shiftDays" lists the work days
 * ("1,2,3,4,5", 0 = Sunday). Both live in the planner entry "hp", which mirrors the web app's state.hprofile.
 */

/** When one meal is eaten on a shift day: the clock time, whether it goes in the lunchbox, and a short note. */
data class MealTime(val at: String, val pack: Boolean, val note: String)

/** One shift: its name and hours (with travel), the break, the order of the meals with their times, and a tip. */
data class ShiftInfo(val id: String, val name: String, val hours: String, val pause: String, val order: List<String>, val at: Map<String, MealTime>, val tip: String) {
    companion object {
        fun read(all: JSONObject): Map<String, ShiftInfo> = all.keys().asSequence().associateWith { id ->
            val s = all.getJSONObject(id); val at = s.getJSONObject("at"); val order = s.getJSONArray("order")
            ShiftInfo(id, s.getString("name"), s.getString("hours"), s.getString("pause"), (0 until order.length()).map { order.getString(it) },
                at.keys().asSequence().associateWith { slot -> at.getJSONArray(slot).let { MealTime(it.getString(0), it.optString(1) == "pack", it.optString(2)) } }, s.getString("tip"))
        }
    }
}

/** The Monday of the week [day] is in. */
fun mondayOfDay(day: String): String = LocalDate.parse(day).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toString()

/** The web app's hprofile: profile and settings fields, under their web names. */
fun Store.hp(): JSONObject = life("hp") ?: JSONObject()

fun Store.hpSet(vararg pairs: Pair<String, Any?>) = lifePut("hp", hp().with(*pairs))

/** The shift of the week starting on [monday] ("morning" or "evening"), or null for none. */
fun Store.shiftForWeek(monday: String): String? {
    val h = hp()
    val set = h.optString("shift|$monday")
    if (set.isNotEmpty()) return set.takeIf { it != "off" }
    val earlier = h.keys().asSequence().filter { it.startsWith("shift|") && it.substring(6) < monday }.sorted().toList()
    for (key in earlier.asReversed()) {
        val v = h.optString(key)
        if (v == "off") continue
        val weeks = Math.round(ChronoUnit.DAYS.between(LocalDate.parse(key.substring(6)), LocalDate.parse(monday)) / 7.0)
        return if (weeks % 2 == 0L) v else if (v == "morning") "evening" else "morning"
    }
    return null
}

/** The work days, counted like the web app: 0 = Sunday .. 6 = Saturday. */
fun Store.shiftDays(): List<Int> = hp().let { if (it.has("shiftDays")) it.optString("shiftDays") else "1,2,3,4,5" }.split(',').mapNotNull { it.trim().toIntOrNull() }

/** The shift on one day, or null on a day off. */
fun Store.shiftOn(day: String): String? = shiftForWeek(mondayOfDay(day))?.takeIf { LocalDate.parse(day).dayOfWeek.value % 7 in shiftDays() }

/** Set the shift of one week: "morning", "evening" or "off". */
fun Store.setShift(monday: String, value: String) = hpSet("shift|$monday" to value)

fun Store.toggleShiftDay(day: Int) {
    val cur = shiftDays()
    hpSet("shiftDays" to (if (day in cur) cur - day else cur + day).sorted().joinToString(","))
}

/** The one-time seeds of the web app (seedShift), each on its own flag. */
internal fun seedSettings(h: JSONObject): JSONObject? {
    val flags = listOf("shiftSeeded", "dislikesSeeded", "breadSeeded", "teaSeeded")
    if (flags.all { h.has(it) }) return null
    var out = h
    if (!out.has("shiftSeeded")) {
        if (out.keys().asSequence().none { it.startsWith("shift|") }) out = out.with("shift|2026-11-23" to "evening", "shiftDays" to (if (out.has("shiftDays")) out.getString("shiftDays") else "1,2,3,4,5"))
        out = out.with("shiftSeeded" to 1)
    }
    if (!out.has("dislikesSeeded")) out = out.with("dislikes" to (if (out.has("dislikes")) out.getString("dislikes") else "cabbage"), "dislikesSeeded" to 1)
    if (!out.has("breadSeeded")) out = out.with("bread" to (if (out.has("bread")) out.getString("bread") else "durum"), "breadSeeded" to 1)
    if (!out.has("teaSeeded")) {
        val d = out.optString("dislikes").split(',').filter { it.isNotEmpty() }
        out = out.with("dislikes" to (if ("tea" in d) d else d + "tea").joinToString(","), "teaSeeded" to 1)
    }
    return out
}
