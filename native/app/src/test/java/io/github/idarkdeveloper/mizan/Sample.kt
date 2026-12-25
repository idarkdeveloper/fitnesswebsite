package io.github.idarkdeveloper.mizan

import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.hpSet
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.todayKey
import org.json.JSONArray
import java.time.LocalDate

/** The made-up person the fixtures are written for (tools/native-*-fixtures.js): works shifts, trains with dumbbells, leaves two foods out. */
internal fun Store.asSample(): Store = apply {
    hpSet("dislikes" to "cabbage,tea", "bread" to "durum", "shift|2026-11-23" to "evening", "shiftDays" to "1,2,3,4,5")
    lifePut("tr", obj("routineId" to "dumbbell-full", "trainingDays" to JSONArray(listOf(2, 4, 6))))
}

/** A 14-week weight plan in its second week. */
internal fun Store.withPlan(): Store = apply {
    val phase = obj("name" to "Easy start", "from" to 1, "to" to 14, "steps" to 8000, "strength" to "Three sessions.", "cardio" to JSONArray(listOf("Sunday: brisk walk.")), "focus" to "Learn the lifts.")
    lifePut("goalplan", obj("start" to LocalDate.parse(mondayOfDay(todayKey())).minusWeeks(1).toString(), "weeks" to 14, "startKg" to 112, "goalKg" to 80, "recovery" to 9,
        "targets" to JSONArray((0 until 14).map { 111 - it * 0.5 }), "trainingDays" to JSONArray(listOf(2, 4, 6)), "phases" to JSONArray(listOf(phase)), "by" to "by spring", "later" to "next year", "food" to "Eat to your target."))
}
