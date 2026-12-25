package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Ramadan
import io.github.idarkdeveloper.mizan.data.ramadanCalc
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.dayTimeline
import io.github.idarkdeveloper.mizan.data.dayTimes
import io.github.idarkdeveloper.mizan.data.hpSet
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.shiftOn
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId

/**
 * The day timeline against what the web app's dayTimeline produces (src/test/resources/web-timeline.json, from
 * tools/native-timeline-fixtures.js). The fixtures are pinned to Europe/Berlin for the prayer times.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TimelineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val web by lazy { JSONObject(javaClass.classLoader!!.getResource("web-timeline.json")!!.readText()) }
    private val zone by lazy { ZoneId.of(web.getString("zone")) }

    @Test fun prayerTimesMatchTheWebApp() {
        val prayer = Content(rule.activity).prayer
        val cases = web.getJSONArray("prayer")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val cfg = c.getJSONObject("cfg"); val theirs = c.getJSONObject("times")
            val mine = prayer.times(LocalDate.parse(c.getString("day")), cfg, zone)!!
            for (k in theirs.keys()) assertEquals("${c.getString("day")} $cfg $k", theirs.getInt(k), mine[k])
        }
    }

    /** HijrahDate against the browser's islamic-umalqura calendar, for every day of 2024 to 2035. */
    @Test fun ramadanDatesMatchTheWebApp() {
        val list = web.getJSONArray("calendar").let { a -> (0 until a.length()).map { a.getJSONArray(it).let { r -> Ramadan(r.getString(0), r.getString(1), r.getInt(2)) } } }
        var day = LocalDate.of(2024, 1, 1)
        while (day.year <= 2035) {
            assertEquals(day.toString(), list.first { it.end >= day.toString() }, ramadanCalc(day.toString()))
            day = day.plusDays(1)
        }
    }

    @Test fun timelinesMatchTheWebApp() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        val cases = web.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val day = c.getString("day")
            val preview = if (c.isNull("preview")) null else c.getString("preview")
            val where = "${c.getString("name")} $day"
            setUp(store, c)
            assertEquals("$where shift", if (c.isNull("shift")) null else c.getString("shift"), store.shiftOn(day))
            val times = c.getJSONObject("times")
            assertEquals("$where times", times.getString("wake") to times.getString("sleep"), store.dayTimes(day, preview))

            val theirs = c.getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it) } }.map {
                line(it.getDouble("min"), it.getString("key"), it.getString("title"), it.getString("sub"), it.getString("icon"), it.getBoolean("info"),
                    it.optString("care"), it.optString("meal"), it.optInt("cookFor"))
            }
            val mine = dayTimeline(store, content, day, preview, zone).map {
                line(Math.round(it.min * 100) / 100.0, it.key, it.title, it.sub, it.icon, it.info, it.care.orEmpty(), it.meal.orEmpty(), it.cookFor)
            }
            assertEquals(where, theirs.joinToString("\n"), mine.joinToString("\n"))
        }
    }

    private fun line(min: Double, key: String, title: String, sub: String, icon: String, info: Boolean, care: String, meal: String, cookFor: Int) =
        "$min | $key | $title | $sub | $icon | $info | $care | $meal | $cookFor"

    /** Put the case's settings, training days, events and habits into an otherwise empty app. */
    private fun setUp(store: Store, c: JSONObject) {
        store.reset(); store.asSample()
        val hp = c.getJSONObject("hp")
        store.changeGoals(steps = hp.getInt("stepGoal").toFloat(), water = hp.optInt("waterGoal", 2500).toFloat())
        for (k in hp.keys()) store.hpSet(k to hp.get(k))
        val days = c.getJSONArray("trainingDays")
        store.lifePut("cfg", obj("trainingDays" to JSONArray((0 until days.length()).map { days.getInt(it).let { d -> if (d == 0) 7 else d } }.sorted())))
        val life = c.getJSONObject("life")
        for (k in life.keys()) store.lifePut(k, life.getJSONObject(k))
        c.optJSONObject("log")?.let { log -> for (k in log.keys()) store.set(k.substringBefore('|'), k.substringAfter('|'), log.getDouble(k).toFloat()) }   // fasting days
    }
}
