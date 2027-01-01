package io.github.idarkdeveloper.mizan.data

import org.json.JSONObject
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin

/* The sky over the Today garden, ported from the web app's garden.js and app.js (sunTimes); keep the two the same. */

/** The four skies whose colours are mixed. */
enum class Light { NIGHT, DAWN, DAY, DUSK }

/**
 * The sky at a moment: [from] turned into [to] by [t] (0-1). [dark]: 0 by day, 1 at night. [sun] and [moon]: how far along their way they are (0 rising,
 * 0.5 highest, 1 setting), or null; the sun is a little before 0 and after 1 while it is just under the horizon.
 */
data class SkyState(val from: Light, val to: Light, val t: Float, val dark: Float, val sun: Float?, val moon: Float?)

/** [now], [rise] and [set] are minutes after midnight. */
fun skyAt(now: Int, rise: Int, set: Int): SkyState {
    val day = (set - rise + 1440).mod(1440).toFloat(); val night = 1440 - day; val t = (now - rise + 1440).mod(1440).toFloat()
    val fade = minOf(70f, day / 3); val dim = minOf(60f, night / 3)
    if (t <= day) return when {
        t < fade -> SkyState(Light.DAWN, Light.DAY, t / fade, 0f, t / day, null)
        t > day - fade -> SkyState(Light.DAY, Light.DUSK, (t - day + fade) / fade, 0f, t / day, null)
        else -> SkyState(Light.DAY, Light.DAY, 0f, 0f, t / day, null)
    }
    val gone = t - day; val left = 1440 - t
    return when {
        gone < dim -> SkyState(Light.DUSK, Light.NIGHT, gone / dim, gone / dim, 1 + gone / dim, gone / night)
        left < dim -> SkyState(Light.DAWN, Light.NIGHT, left / dim, left / dim, -left / dim, gone / night)
        else -> SkyState(Light.NIGHT, Light.NIGHT, 0f, 1f, null, gone / night)
    }
}

/** [angle]: 0 new, 90 first quarter, 180 full, 270 last quarter. [lit]: the lit part of the disc (0-1). */
data class MoonPhase(val angle: Double, val lit: Double, val name: String)

private val PHASES = listOf("New moon", "Waxing crescent", "First quarter", "Waxing gibbous", "Full moon", "Waning gibbous", "Last quarter", "Waning crescent")

/** The moon at a moment (milliseconds). Meeus, Astronomical Algorithms, 48.4: right to well under a degree. */
fun moonAt(ms: Long): MoonPhase {
    val t = (ms / 864e5 + 2440587.5 - 2451545) / 36525
    fun sind(d: Double) = sin(d * PI / 180)
    val d = 297.8501921 + 445267.1114034 * t; val m = 357.5291092 + 35999.0502909 * t; val n = 134.9633964 + 477198.8675055 * t
    val angle = (d + 6.289 * sind(n) - 2.1 * sind(m) + 1.274 * sind(2 * d - n) + 0.658 * sind(2 * d) + 0.214 * sind(2 * n) + 0.11 * sind(d)).mod(360.0)
    val near = round(angle / 90) * 90
    // new, full and the quarters are named within about half a day of the moment, like in a calendar
    val name = PHASES[if (abs(angle - near) <= 7) (near / 45).toInt() % 8 else 2 * floor(angle / 90).toInt() + 1]
    return MoonPhase(angle, (1 - cos(angle * PI / 180)) / 2, name)
}

/** Sunrise and sunset in minutes: for the prayer city in [cfg], or else a guess from the phone's time zone. */
fun PrayerData.sunTimes(date: LocalDate, cfg: JSONObject?, zone: ZoneId = ZoneId.systemDefault()): Pair<Int, Int> {
    val (jan, jul) = listOf(1, 7).map { zone.rules.getOffset(LocalDate.of(date.year, it, 1).atStartOfDay()).totalSeconds / 60 }
    val at = cfg?.takeIf { it.has("lat") } ?: JSONObject().put("lat", if (jan == jul) 20 else if (jan < jul) 50 else -35).put("lon", minOf(jan, jul) / 4.0)
    val t = runCatching { times(date, at, zone) }.getOrNull()
    return if (t == null) 360 to 1080 else t.getValue("sunrise") to t.getValue("maghrib")
}
