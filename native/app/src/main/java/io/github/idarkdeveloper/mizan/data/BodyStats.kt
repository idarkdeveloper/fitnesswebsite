package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Every logged value of one field up to [to], by day (the web app's series()). */
fun Store.series(field: String, days: Int, to: LocalDate): List<Pair<LocalDate, Float>> =
    (days - 1 downTo 0).mapNotNull { i -> val d = to.minusDays(i.toLong()); get(d.toString(), field)?.let { d to it } }

/** Mean of the weigh-ins in the 7 days ending on [day] (smooths daily water swings). */
fun average7(weights: Map<LocalDate, Float>, day: LocalDate): Float? =
    (0L..6L).mapNotNull { weights[day.minusDays(it)] }.takeIf { it.isNotEmpty() }?.average()?.toFloat()

/** Weekly change from a least-squares line over the last 4 weeks; needs 3+ weigh-ins over 7+ days. */
fun weeklyRate(weights: Map<LocalDate, Float>, day: LocalDate): Float? {
    val s = weights.filterKeys { !it.isAfter(day) && !it.isBefore(day.minusDays(27)) }.toSortedMap().toList()
    if (s.size < 3) return null
    val xs = s.map { ChronoUnit.DAYS.between(s[0].first, it.first).toDouble() }
    if (xs.last() < 7) return null
    val mx = xs.average(); val my = s.map { it.second.toDouble() }.average()
    var num = 0.0; var den = 0.0
    xs.forEachIndexed { i, x -> num += (x - mx) * (s[i].second - my); den += (x - mx) * (x - mx) }
    return if (den == 0.0) null else (num / den * 7).toFloat()
}

/** Every weigh-in by day. */
fun Store.weighIns(): Map<LocalDate, Float> = series("weight", "0000", "9999").associate { LocalDate.parse(it.first) to it.second }

/** The latest value of [field] on or before [upTo], and the first one ever: (day, value). */
fun Store.latestOn(field: String, upTo: String): Pair<String, Float>? = series(field, "0000", upTo).lastOrNull()
fun Store.firstOf(field: String): Pair<String, Float>? = series(field, "0000", "9999").firstOrNull()

/** The sentence under the weight card (the web app's trackWeightCard). [toGo] is current weight minus goal. */
fun weightTrend(rate: Float?, toGo: Float?, day: LocalDate): String {
    if (rate == null) return "Weigh in on 3 or more days across a week to see your trend."
    if (kotlin.math.abs(rate) < 0.05f) return "Holding steady this month."
    var text = "${if (rate < 0) "Losing" else "Gaining"} about ${"%.2f".format(Locale.UK, kotlin.math.abs(rate))} kg a week (last 4 weeks)."
    if (toGo != null && toGo > 0 && rate < -0.05f) {
        val eta = day.plusDays(Math.round((toGo / -rate * 7).toDouble()))
        text += " At this rate you reach your goal around ${eta.format(java.time.format.DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK))}."
    }
    return text
}

/* ---------- Body composition and tape measurements: the web app's hlog fields (app.js COMP, COMP_MORE, MEASURES) ---------- */

/** One number from a smart scale: the hlog [key], its unit and limits; [lowerIsBetter] colours the change. */
data class CompField(val key: String, val label: String, val unit: String, val min: Float, val max: Float, val lowerIsBetter: Boolean) {
    /** Whole numbers: visceral rating, BMR and metabolic age. */
    val whole get() = key == "visceral" || key == "bmr" || key == "metage"
}

/** Where on the body figure (60 x 160) a measurement is marked. */
data class Band(val x1: Float, val x2: Float, val y: Float)

data class BodyFields(
    val comp: List<CompField>, val compMore: List<CompField>,
    /** (hlog key, long label), in the web app's order. Values are cm. */
    val measures: List<Pair<String, String>>,
    val labels: Map<String, String>, val hints: Map<String, String>, val start: Map<String, Float>, val short: Map<String, String>,
    val left: List<String>, val right: List<String>, val band: Map<String, Band>, val figure: String,
) {
    companion object {
        fun from(o: JSONObject): BodyFields {
            fun comp(key: String) = o.getJSONArray(key).let { a -> (0 until a.length()).map { a.getJSONArray(it).let { f -> CompField(f.getString(0), f.getString(1), f.getString(2), f.getDouble(3).toFloat(), f.getDouble(4).toFloat(), f.getBoolean(6)) } } }
            fun strings(key: String) = o.getJSONObject(key).let { m -> m.keys().asSequence().associateWith { m.getString(it) } }
            fun list(key: String) = o.getJSONArray(key).let { a -> (0 until a.length()).map { a.getString(it) } }
            val band = o.getJSONObject("band")
            return BodyFields(
                comp("comp"), comp("compMore"),
                o.getJSONArray("measures").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { m -> m.getString(0) to m.getString(1) } } },
                strings("labels"), strings("hints"),
                o.getJSONObject("start").let { m -> m.keys().asSequence().associateWith { m.getDouble(it).toFloat() } },
                strings("short"), list("left"), list("right"),
                band.keys().asSequence().associateWith { band.getJSONArray(it).let { b -> Band(b.getDouble(0).toFloat(), b.getDouble(1).toFloat(), b.getDouble(2).toFloat()) } },
                o.getString("figure"),
            )
        }
    }
}

/** Fat mass = body fat % × the weight on the same day (or the latest weight before it). Not stored: worked out. */
fun Store.fatMass(reading: Pair<String, Float>?): Pair<String, Float>? {
    val (day, pct) = reading ?: return null
    val w = get(day, "weight") ?: latestOn("weight", day)?.second ?: return null
    return day to w * pct / 100f
}

/** Waist ÷ hip with the WHO limits for [female] or male: (ratio, healthy below, high from). */
data class WaistHip(val ratio: Float, val raised: Float, val high: Float) {
    val band get() = if (ratio < raised) "Healthy" else if (ratio < high) "Raised" else "High"
}

fun waistHip(waist: Float, hips: Float, female: Boolean) = WaistHip(waist / hips, if (female) 0.80f else 0.90f, if (female) 0.85f else 1.0f)
