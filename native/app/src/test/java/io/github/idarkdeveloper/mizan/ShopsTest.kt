package io.github.idarkdeveloper.mizan

import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.Shops
import io.github.idarkdeveloper.mizan.data.nextPlan
import io.github.idarkdeveloper.mizan.data.planText
import org.json.JSONArray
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
    @Test fun everyDayMatchesTheWebApp() {
        val days = JSONArray(javaClass.getResource("/web-shops.json")!!.readText())
        assertEquals(3288, days.length())
        for (i in 0 until days.length()) {
            val a = days.getJSONArray(i); val k = a.getString(0); val d = LocalDate.parse(k)
            assertEquals("$k closed", a.getInt(1) == 1, Shops.closed(d)); assertEquals("$k week", a.getInt(2), Shops.week(d))
            assertEquals("$k reminder", a.getString(3), (0..6).joinToString("") { Shops.remindIdx(d, it).toString() })
            assertEquals("$k banner", a.getString(4), (0..6).joinToString("") { if (Shops.stays(d, it)) "1" else "0" })
            assertEquals("$k text", a.getString(5), Shops.advice(d))
        }
    }

    @Test fun christmas2026() {
        val friday = ReminderSettings.Plan(true, 5, "18:00")
        assertEquals("before the shops close, not on Christmas Day", "2026-12-23T18:00", nextPlan(LocalDateTime.parse("2026-12-19T09:00"), friday).toString())
        assertEquals("then Fridays again", "2027-01-08T18:00", nextPlan(LocalDateTime.parse("2027-01-02T09:00"), friday).toString())
        assertEquals("Next week's meal plan is ready. Shop tomorrow: shops are closed after that until Monday. Many close around 14:00 on 24 December.", planText(LocalDate.parse("2026-12-23")))
        assertEquals("Shops are closed until Monday, so shop then.", Shops.advice(LocalDate.parse("2026-12-25")))
        assertEquals("This week's meal plan is ready. Shops are open again today.", planText(LocalDate.parse("2026-12-28")))
    }
}
