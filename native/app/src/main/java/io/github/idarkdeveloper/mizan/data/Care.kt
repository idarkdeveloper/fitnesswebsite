package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.LocalDate

/** One care routine, e.g. the evening skin routine: when, what, the steps and the products it uses. */
data class CareRoutine(val id: String, val at: String, val title: String, val sub: String, val kind: String, val steps: List<Pair<String, String>>,
    /** Ids of the products one run of this routine uses (care-products.js PF_PRODUCT_USES). */ val uses: List<String>,
    /** The web app's note box under the steps, or empty. */ val note: String = "",
    /** In words, for a day it is not on: "Before work". Empty when [at] already is one. */ val word: String = "",
    /** The kind the day timeline and the Care tabs go by (teeth, hair, cleaning or skin): the web app's CARE_KIND. */ val timelineKind: String = "skin") {
    /** What to show for it: its time in [times] (see careTimes), or in words when it is for another kind of day. */
    fun whenText(times: Map<String, String>): String = times[id] ?: word.ifEmpty { at }

    /** The step mask with every step ticked. */
    val full: Int get() = (1 shl steps.size) - 1
}

/** One entry of the product catalogue (care-products.js PF_PRODUCTS): [size] is a full pack, [perUse] what one routine takes. */
data class CareProduct(val id: String, val name: String, val brand: String, val size: Double, val unit: String, val perUse: Double, val kind: String)

/**
 * Skin, teeth, hair and home routines. Which ones a day has depends on [shiftOn] that day (see Shift.kt);
 * on a Saturday or Sunday without a shift the weekly jobs are added.
 */
class Care(private val store: Store, json: JSONObject) {
    private val all: Map<String, CareRoutine> = json.getJSONObject("care").let { o ->
        o.keys().asSequence().associateWith { id ->
            val r = o.getJSONObject(id); val steps = r.getJSONArray("steps"); val uses = r.getJSONArray("uses")
            CareRoutine(id, r.optString("at"), r.getString("title"), r.optString("sub"), r.optString("kind"),
                (0 until steps.length()).map { steps.getJSONArray(it).let { s -> s.getString(0) to s.optString(1) } }, (0 until uses.length()).map { uses.getString(it) },
                r.optString("note"), r.optString("when"), r.optString("timelineKind", "skin"))
        }
    }

    /** The catalogue, in the web app's order. */
    val products: Map<String, CareProduct> = json.getJSONObject("products").let { o ->
        o.keys().asSequence().associateWith { id ->
            val p = o.getJSONObject(id)
            CareProduct(id, p.getString("name"), p.optString("brand"), p.getDouble("size"), p.getString("unit"), p.getDouble("perUse"), p.getString("kind"))
        }
    }

    fun routine(id: String): CareRoutine? = all[id]

    /** Every routine of one Care tab, in the web app's order. */
    fun ofKind(kind: String): List<CareRoutine> = all.values.filter { it.timelineKind == kind }

    /** The titles of the routines that use a product. */
    fun usedIn(pid: String): List<String> = all.values.filter { pid in it.uses }.map { it.title }.distinct()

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

    /** The order of the "Other days" list: by time of day, the small hours last (the web app's rank). */
    fun rank(r: CareRoutine): Int = Regex("^(\\d\\d):(\\d\\d)").find(r.at)?.let { m ->
        val h = m.groupValues[1].toInt(); (if (h < 3) h + 24 else h) * 60 + m.groupValues[2].toInt()
    } ?: mapOf("Morning" to 480, "Late morning" to 630, "Midday" to 750, "Afternoon" to 900, "Evening" to 1140, "Bedtime" to 1320)[r.at] ?: 720
}
