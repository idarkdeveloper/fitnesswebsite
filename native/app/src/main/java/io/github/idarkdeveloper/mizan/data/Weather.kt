package io.github.idarkdeveloper.mizan.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/*
 * The weather outside (app.js "Weather outside"): Open-Meteo, free, no account. It uses the place set for prayer times,
 * rounded to about a kilometre; fetched at most every 30 minutes and kept for offline use. Anything that goes wrong
 * simply leaves the weather out. The cache is Store.weatherCache, in the web app's shape:
 *   { at, where, cur: { t, code }, hours: [[time, temperature, chance of rain, code], ...] }
 */

private const val FRESH_MS = 30 * 60_000L
private const val NOW_MS = 2 * 3600_000L
private const val FORECAST_MS = 6 * 3600_000L

private val WMO = mapOf(0 to "clear", 1 to "mostly clear", 2 to "partly cloudy", 3 to "cloudy", 45 to "fog", 48 to "fog", 51 to "light drizzle", 53 to "drizzle", 55 to "heavy drizzle",
    56 to "freezing drizzle", 57 to "freezing drizzle", 61 to "light rain", 63 to "rain", 65 to "heavy rain", 66 to "freezing rain", 67 to "freezing rain", 71 to "light snow", 73 to "snow",
    75 to "heavy snow", 77 to "snow grains", 80 to "light showers", 81 to "showers", 82 to "heavy showers", 85 to "snow showers", 86 to "snow showers", 95 to "thunderstorm", 96 to "thunderstorm", 99 to "thunderstorm")

fun wmoText(code: Int): String = WMO[code].orEmpty()

/** The rounded place the forecast is for ("52.52,13.41"), or null when no place is set. */
fun Store.weatherPlace(): String? {
    val c = prayerCfg() ?: return null
    val lat = c.optDouble("lat"); val lon = c.optDouble("lon")
    return if (lat.isNaN() || lon.isNaN()) null else "%.2f,%.2f".format(Locale.ROOT, lat, lon)
}

fun weatherUrl(where: String): String {
    val (lat, lon) = where.split(',')
    return "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&hourly=temperature_2m,precipitation_probability,weather_code&forecast_days=2&timezone=auto"
}

/** Open-Meteo's answer as the cache entry, or null when it is not one. */
fun parseWeather(body: String, where: String, at: Long): JSONObject? = runCatching {
    val j = JSONObject(body); val cur = j.getJSONObject("current"); val h = j.getJSONObject("hourly")
    val time = h.getJSONArray("time"); val temp = h.getJSONArray("temperature_2m"); val prob = h.getJSONArray("precipitation_probability"); val code = h.getJSONArray("weather_code")
    val hours = JSONArray((0 until time.length()).map { JSONArray(listOf(time.getString(it), temp.opt(it), prob.opt(it), code.opt(it))) })
    obj("at" to at, "where" to where, "cur" to obj("t" to cur.getDouble("temperature_2m"), "code" to cur.getInt("weather_code")), "hours" to hours)
}.getOrNull()

private fun download(url: String): String? = runCatching {
    val c = URL(url).openConnection() as HttpURLConnection
    try {
        c.connectTimeout = 10_000; c.readTimeout = 10_000
        if (c.responseCode == 200) c.inputStream.bufferedReader().use { it.readText() } else null
    } finally { c.disconnect() }
}.getOrNull()

/** Fetch the forecast if there is a place and what is kept is older than 30 minutes or for somewhere else. */
suspend fun Store.weatherLoad(now: Long = System.currentTimeMillis(), fetch: (String) -> String? = ::download) {
    val where = weatherPlace() ?: return
    weatherCache?.let { if (it.str("where") == where && now - it.optLong("at") < FRESH_MS) return }
    val body = withContext(Dispatchers.IO) { fetch(weatherUrl(where)) } ?: return
    parseWeather(body, where, now)?.let { changeWeather(it) }
}

/** "4°, cloudy" while the last answer is under two hours old, else empty. */
fun Store.weatherNow(now: Long = System.currentTimeMillis()): String {
    val w = weatherCache ?: return ""
    if (now - w.optLong("at") >= NOW_MS) return ""
    val cur = w.optJSONObject("cur") ?: return ""
    return "${Math.round(cur.optDouble("t"))}°, ${wmoText(cur.optInt("code"))}"
}

/** One sentence (with a leading space) for the walk at [min] minutes of [day], or empty when the forecast is not known. */
fun Store.walkWeather(day: String, min: Int, now: Long = System.currentTimeMillis()): String {
    val w = weatherCache ?: return ""
    if (now - w.optLong("at") > FORECAST_MS) return ""
    val m = ((min % 1440) + 1440) % 1440
    val date = if (min >= 1440) java.time.LocalDate.parse(day).plusDays(1).toString() else day
    val key = "%sT%02d:00".format(Locale.ROOT, date, m / 60)
    val hours = w.optJSONArray("hours") ?: return ""
    val h = (0 until hours.length()).asSequence().map { hours.getJSONArray(it) }.firstOrNull { it.optString(0) == key } ?: return ""
    val t = h.optDouble(1); val prob = h.optInt(2, 0); val code = h.optInt(3)
    if (t.isNaN()) return ""
    val wet = (code >= 51 && code != 71 && code != 77) || prob >= 60
    val icy = code == 56 || code == 57 || code == 66 || code == 67
    val falling = if (code in listOf(71, 73, 75, 77, 85, 86)) "snow" else "rain"
    val what = "Outside at ${rtClock(min)}: ${Math.round(t)}°, ${wmoText(code)}${if (prob >= 30) ", $prob% chance of $falling" else ""}."
    val tip = when {
        code >= 95 || icy || t <= -8 || t >= 33 -> "Walk indoors today: around the flat, on the spot or the stairs."
        wet -> "Walk indoors, or outside with a rain jacket."
        t < 5 -> "Good for outside: jacket and gloves."
        else -> "Good for a walk outside."
    }
    return " $what $tip"
}
