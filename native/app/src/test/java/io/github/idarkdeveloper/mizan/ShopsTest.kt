package io.github.idarkdeveloper.mizan

import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.Shops
import io.github.idarkdeveloper.mizan.data.nextPlan
import io.github.idarkdeveloper.mizan.data.planText
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

/** Shopping around Sundays and public holidays (data/Shops.kt). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ShopsTest {
    private fun check(a: JSONArray, shops: Shops, land: String) {
        val k = "$land ${a.getString(0)}"; val d = LocalDate.parse(a.getString(0))
        assertEquals("$k closed", a.getInt(1) == 1, shops.closed(d)); assertEquals("$k week", a.getInt(2), shops.week(d))
        assertEquals("$k reminder", a.getString(3), (0..6).joinToString("") { shops.remindIdx(d, it).toString() })
        assertEquals("$k banner", a.getString(4), (0..6).joinToString("") { if (shops.stays(d, it)) "1" else "0" })
        assertEquals("$k text", a.getString(5), shops.advice(d))
    }

    /** Every day, with no state and with each one: the fixtures list, per state, only the days that differ. */
    @Test fun everyDayMatchesTheWebApp() {
        val web = JSONObject(javaClass.getResource("/web-shops.json")!!.readText())
        val days = web.getJSONArray("days"); val names = web.getJSONObject("names"); val lands = web.getJSONObject("lands")
        assertEquals(3288, days.length())
        assertEquals(names.keys().asSequence().map { it to names.getString(it) }.toMap(), Shops.LANDS.toMap())
        for (land in listOf("", "XX") + Shops.LANDS.keys) {
            val other = lands.optJSONArray(land)?.let { l -> (0 until l.length()).associate { l.getJSONArray(it).getString(0) to l.getJSONArray(it) } }.orEmpty()
            assertEquals(land, land in Shops.LANDS, other.isNotEmpty())
            val shops = Shops(land)
            for (i in 0 until days.length()) check(days.getJSONArray(i).let { other[it.getString(0)] ?: it }, shops, land)
        }
    }

    /** The dates of 2027 and 2026, written out by hand. */
    @Test fun holidaysOfTheStates() {
        val extra = { land: String, year: Int -> generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == year }
            .filter { Shops(land).closed(it) && !Shops().closed(it) }.joinToString(" ") { it.toString().drop(5) } }
        assertEquals("01-06 05-27 11-01", extra("BY", 2027)); assertEquals("01-06 06-04 08-15", extra("BYA", 2026))
        assertEquals("05-27 11-01", extra("NW", 2027)); assertEquals("05-27", extra("HE", 2027)); assertEquals("03-08", extra("BE", 2027))
        assertEquals("10-31 11-18", extra("SN", 2026)); assertEquals("11-17", extra("SN", 2027)); assertEquals("09-20", extra("TH", 2027)); assertEquals("10-31", extra("HH", 2026))
        // Saturday 31 October 2026: the reminder moves from Friday to Thursday there, and nowhere else
        val friday = ReminderSettings.Plan(true, 5, "18:00"); val monday = LocalDateTime.parse("2026-10-26T09:00")
        assertEquals("2026-10-29T18:00", nextPlan(monday, friday, Shops("HH")).toString()); assertEquals("2026-10-30T18:00", nextPlan(monday, friday).toString())
        assertEquals("Next week's meal plan is ready. Shop tomorrow: shops are closed after that until Monday.", planText(LocalDate.parse("2026-10-29"), Shops("HH")))
    }

    @Test fun christmas2026() {
        val friday = ReminderSettings.Plan(true, 5, "18:00")
        assertEquals("before the shops close, not on Christmas Day", "2026-12-23T18:00", nextPlan(LocalDateTime.parse("2026-12-19T09:00"), friday).toString())
        assertEquals("then Fridays again", "2027-01-08T18:00", nextPlan(LocalDateTime.parse("2027-01-02T09:00"), friday).toString())
        assertEquals("Next week's meal plan is ready. Shop tomorrow: shops are closed after that until Monday. Many close around 14:00 on 24 December.", planText(LocalDate.parse("2026-12-23")))
        assertEquals("Shops are closed until Monday, so shop then.", Shops().advice(LocalDate.parse("2026-12-25")))
        assertEquals("This week's meal plan is ready. Shops are open again today.", planText(LocalDate.parse("2026-12-28")))
    }
}
