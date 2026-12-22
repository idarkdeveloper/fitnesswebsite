package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.LocalDate

/** One care routine, e.g. the evening skin routine: when, what, the steps and the products it uses. */
data class CareRoutine(val id: String, val at: String, val title: String, val sub: String, val kind: String, val steps: List<Pair<String, String>>, val products: List<String>,
    /** The kind the day timeline goes by (teeth, hair, cleaning or skin): the web app's CARE_KIND. */ val timelineKind: String = "skin")

/**
 * Skin, teeth, hair and home routines. Which ones a day has depends on [shiftOn] that day (see Shift.kt);
 * on a Saturday or Sunday without a shift the weekly jobs are added.
 */
class Care(private val store: Store, json: JSONObject) {
    private val all: Map<String, CareRoutine> = json.getJSONObject("care").let { o ->
        o.keys().asSequence().associateWith { id ->
            val r = o.getJSONObject(id); val steps = r.getJSONArray("steps"); val products = r.getJSONArray("products")
            CareRoutine(id, r.optString("at"), r.getString("title"), r.optString("sub"), r.optString("kind"),
                (0 until steps.length()).map { steps.getJSONArray(it).let { s -> s.getString(0) to s.optString(1) } }, (0 until products.length()).map { products.getString(it) }, r.optString("timelineKind", "skin"))
        }
    }

    fun routine(id: String): CareRoutine? = all[id]

    /** Which routines a day with this shift has (care.js forDay), in the web app's order. */
    fun ids(shift: String?, day: String): List<String> {
        val d = LocalDate.parse(day); val dow = d.dayOfWeek.value   // 6 = Saturday, 7 = Sunday
        return when {
            shift == "morning" -> listOf("m-am", "m-teeth", "m-pm", "m-hair", "teeth-night")
            shift == "evening" -> listOf("e-am", "e-teeth", "e-hair", "e-pm", "teeth-night")
            dow == 6 -> listOf("off-am", "teeth-am", "off-hair", "laundry", "floors", "bathroom", "sat-bha", "teeth-night")
            dow == 7 -> listOf("sun-am", "teeth-am", "whiten", "sun-hair", "kitchen") + (if (d.dayOfMonth <= 7) listOf("monthly") else emptyList()) + listOf("sun-beard", "off-pm", "teeth-night")
            else -> listOf("off-am", "teeth-am", "off-hair", "off-pm", "teeth-night")
        }
    }

    /** The routines of [day], in time order (the same rules as the web app). */
    fun forDay(day: String): List<CareRoutine> {
        val order = mapOf("Morning" to "07:30", "Midday" to "12:30", "Afternoon" to "15:30", "Evening" to "20:00", "Bedtime" to "23:30")
        return ids(store.shiftOn(day), day).mapNotNull { all[it] }.sortedBy { order[it.at] ?: it.at }
    }
}
