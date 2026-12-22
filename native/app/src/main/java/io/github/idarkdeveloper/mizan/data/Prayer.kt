package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/*
 * Prayer times, worked out on the phone from the date and a location (no network). A line-by-line port of the web
 * app's prayer.js (astronomy after the PrayTimes.org method by Hamid Zarrabi-Zadeh, LGPL): sun position -> solar
 * noon, then the hour angle for each prayer's sun angle. The calculation methods and the city list are not typed
 * in here: tools/export-native.js writes them from prayer.js into content.json.
 *
 * Settings are the web app's hprofile.prayer, kept in the "hp" entry: { on, lat, lon, place, method, asr }.
 */

/** A way of calculating: the sun angles for Fajr and Isha, or Isha as minutes after Maghrib ([ishaMin]). */
data class PrayerMethod(val id: String, val name: String, val fajr: Double, val isha: Double?, val ishaMin: Double?)

data class City(val name: String, val lat: Double, val lon: Double)

/** The five prayers (and the names shown), the methods and the cities for a quick pick. */
class PrayerData(json: JSONObject) {
    val methods: List<PrayerMethod> = json.getJSONArray("methods").objects().map {
        PrayerMethod(it.getString("id"), it.getString("name"), it.getDouble("fajr"), if (it.has("isha")) it.getDouble("isha") else null, if (it.has("ishaMin")) it.getDouble("ishaMin") else null)
    }
    val cities: List<City> = json.getJSONArray("cities").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { c -> City(c.getString(0), c.getDouble(1), c.getDouble(2)) } } }
    /** fajr, dhuhr, asr, maghrib, isha, in order, with their names. */
    val names: List<Pair<String, String>> = json.getJSONArray("names").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { n -> n.getString(0) to n.getString(1) } } }

    fun method(id: String) = methods.firstOrNull { it.id == id } ?: methods.first { it.id == "mwl" }

    /**
     * fajr, sunrise, dhuhr, asr, maghrib, isha of [date] as minutes after local midnight, or null without a location.
     * [cfg] is hprofile.prayer; [zone] is the phone's time zone (it follows summer time).
     */
    fun times(date: LocalDate, cfg: JSONObject, zone: ZoneId = ZoneId.systemDefault()): Map<String, Int>? {
        val lat = cfg.optDouble("lat"); val lon = cfg.optDouble("lon")
        if (lat.isNaN() || lon.isNaN() || lat.isInfinite() || lon.isInfinite()) return null
        val m = method(cfg.optString("method")); val asrFactor = if (cfg.optString("asr") == "hanafi") 2.0 else 1.0
        val tz = zone.rules.getOffset(date.atTime(12, 0)).totalSeconds / 3600.0
        val jd = julian(date.year, date.monthValue, date.dayOfMonth) - lon / (15 * 24)

        fun noon(t: Double) = fix(12 - sun(jd + t).second, 24.0)
        fun angleTime(angle: Double, t: Double, before: Boolean): Double {
            val decl = sun(jd + t).first
            val h = acosd((-sind(angle) - sind(decl) * sind(lat)) / (cosd(decl) * cosd(lat))) / 15
            return noon(t) + (if (before) -h else h)
        }
        fun asrTime(t: Double): Double {
            val decl = sun(jd + t).first
            return angleTime(-deg(atan(1 / (asrFactor + tand(abs(lat - decl))))), t, false)
        }

        var fajr = angleTime(m.fajr, 5.0 / 24, true)
        val sunrise = angleTime(0.833, 6.0 / 24, true)
        var dhuhr = noon(12.0 / 24)
        val asr = asrTime(13.0 / 24)
        val maghrib = angleTime(0.833, 18.0 / 24, false)
        var isha = if (m.ishaMin != null && m.ishaMin != 0.0) maghrib + m.ishaMin / 60 else angleTime(m.isha!!, 18.0 / 24, false)

        // Summer nights in Germany: the sun may never reach 18° below the horizon. Then Fajr/Isha use
        // the "angle-based" rule: at most angle/60 of the night before sunrise / after sunset.
        val night = fix(sunrise - maghrib, 24.0)
        val fajrMax = (m.fajr / 60) * night
        if (!fajr.isFinite() || fix(sunrise - fajr, 24.0) > fajrMax) fajr = sunrise - fajrMax
        if (m.ishaMin == null || m.ishaMin == 0.0) {
            val ishaMax = (m.isha!! / 60) * night
            if (!isha.isFinite() || fix(isha - maghrib, 24.0) > ishaMax) isha = maghrib + ishaMax
        }
        dhuhr += 1.0 / 60   // a minute after the sun passes noon

        return listOf("fajr" to fajr, "sunrise" to sunrise, "dhuhr" to dhuhr, "asr" to asr, "maghrib" to maghrib, "isha" to isha)
            .associate { (k, v) -> k to (Math.round(fix(v + tz - lon / 15, 24.0) * 60) % 1440).toInt() }
    }

    private fun rad(d: Double) = (d * Math.PI) / 180
    private fun deg(r: Double) = (r * 180) / Math.PI
    private fun sind(d: Double) = sin(rad(d))
    private fun cosd(d: Double) = cos(rad(d))
    private fun tand(d: Double) = tan(rad(d))
    private fun acosd(x: Double) = deg(acos(x))
    private fun fix(a: Double, b: Double): Double { val r = a - b * floor(a / b); return if (r < 0) r + b else r }

    private fun julian(year: Int, month: Int, day: Int): Double {
        val y = if (month <= 2) year - 1 else year; val mo = if (month <= 2) month + 12 else month
        val a = floor(y / 100.0); val b = 2 - a + floor(a / 4)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (mo + 1)) + day + b - 1524.5
    }

    /** The sun on Julian day [jd]: its declination and the equation of time. */
    private fun sun(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fix(357.529 + 0.98560028 * d, 360.0); val q = fix(280.459 + 0.98564736 * d, 360.0)
        val l = fix(q + 1.915 * sind(g) + 0.020 * sind(2 * g), 360.0); val e = 23.439 - 0.00000036 * d
        val ra = fix(deg(atan2(cosd(e) * sind(l), cosd(l))) / 15, 24.0)
        return deg(asin(sind(e) * sind(l))) to (q / 15 - ra)
    }
}

/** The web app's hprofile.prayer, or null until it has been set up. */
fun Store.prayerCfg(): JSONObject? = hp().optJSONObject("prayer")

/** Save some prayer settings over the current ones (defaults: shown, Muslim World League, Hanafi Asr). */
fun Store.setPrayer(vararg patch: Pair<String, Any?>) {
    val cur = obj("on" to true, "method" to "mwl", "asr" to "hanafi")
    prayerCfg()?.let { c -> for (k in c.keys()) cur.put(k, c.get(k)) }
    hpSet("prayer" to cur.with(*patch))
}
