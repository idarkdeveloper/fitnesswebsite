package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.rtClock
import io.github.idarkdeveloper.mizan.data.rtMin
import io.github.idarkdeveloper.mizan.data.careTimes
import io.github.idarkdeveloper.mizan.data.prayerTimes
import io.github.idarkdeveloper.mizan.data.setShift
import io.github.idarkdeveloper.mizan.data.shownFood
import io.github.idarkdeveloper.mizan.data.shownMeals
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.countdown
import io.github.idarkdeveloper.mizan.data.dayTimeline
import io.github.idarkdeveloper.mizan.data.dryAt
import io.github.idarkdeveloper.mizan.data.fastMark
import io.github.idarkdeveloper.mizan.data.fastSpan
import io.github.idarkdeveloper.mizan.data.fastTimes
import io.github.idarkdeveloper.mizan.data.fastsOwed
import io.github.idarkdeveloper.mizan.data.isFast
import io.github.idarkdeveloper.mizan.data.nextWater
import io.github.idarkdeveloper.mizan.data.ramadanOn
import io.github.idarkdeveloper.mizan.data.ramadanShift
import io.github.idarkdeveloper.mizan.data.setFast
import io.github.idarkdeveloper.mizan.data.setPrayer
import io.github.idarkdeveloper.mizan.data.setRamadan
import io.github.idarkdeveloper.mizan.data.shiftOn
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.FastCard
import io.github.idarkdeveloper.mizan.ui.FastingScreen
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.MealPage
import io.github.idarkdeveloper.mizan.ui.MealsScreen
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.MoreSection
import io.github.idarkdeveloper.mizan.ui.RoutineScreen
import io.github.idarkdeveloper.mizan.ui.TodayScreen
import io.github.idarkdeveloper.mizan.ui.Toasts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** Ramadan and fasting: the rules that are not in the timeline fixtures, the water reminders and the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class FastingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val zone = ZoneId.of("Europe/Berlin")
    private val content by lazy { Content(rule.activity) }
    private lateinit var store: Store

    @Before fun setUp() {
        store = Store(rule.activity); store.reset(); store.rename("Sam")
        store.setPrayer("lat" to 52.52, "lon" to 13.405, "place" to "Berlin", "method" to "mwl", "asr" to "hanafi")
        Toasts.clear()
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun whatCountsAsAFastingDay() {
        assertFalse(store.isFast("2027-02-10"))
        store.setRamadan("on" to true)
        assertTrue(store.isFast("2027-02-10")); assertTrue(store.isFast("2027-02-08")); assertTrue(store.isFast("2027-03-08"))
        assertFalse(store.isFast("2027-02-07")); assertFalse(store.isFast("2027-03-09"))
        store.setFast("2027-02-10", 2); assertFalse(store.isFast("2027-02-10")); assertNull(store.fastTimes(content, "2027-02-10", zone))
        store.setFast("2027-04-05", 3); assertTrue(store.isFast("2027-04-05"))
        store.setRamadan("on" to false); store.setFast("2027-02-11", 1)
        assertTrue(store.isFast("2027-02-11")); assertFalse(store.isFast("2027-02-12"))
    }

    @Test fun missedDaysAndCountdown() {
        store.setFast("2027-02-10", 2); store.setFast("2027-02-11", 2); store.setFast("2027-03-15", 3); store.setFast("2027-03-22", 3)
        assertEquals(2, store.fastsOwed("2027-03-10"))        // planned make-up days do not count yet
        assertEquals(1, store.fastsOwed("2027-03-15"))
        assertEquals(0, store.fastsOwed("2027-04-01"))
        store.setRamadan("on" to true)
        val t = store.fastTimes(content, "2027-02-09", zone)!!
        assertEquals("Suhoor ends in ${fastSpan(t.fajr - 60)}", t.countdown(60))
        assertEquals("Iftar in ${fastSpan(t.maghrib - t.fajr)}", t.countdown(t.fajr))
        assertEquals("Fast complete for today", t.countdown(t.maghrib))
        assertEquals("1 h 5 min", fastSpan(65)); assertEquals("45 min", fastSpan(45))
    }

    @Test fun iftarAndTheStartOfTheFastStayPut() {
        store.setRamadan("on" to true)
        val items = dayTimeline(store, content, "2027-02-10", zone = zone)
        val iftar = items.first { it.key == "iftar" }; val maghrib = items.first { it.key == "pray:maghrib" }
        assertEquals(maghrib.min, iftar.min, 0.0)
        assertEquals(store.fastTimes(content, "2027-02-10", zone)!!.maghrib.toDouble(), iftar.min, 0.0)
    }

    @Test fun mealsHaveRoutinesNamesOnAFastingDay() {
        store.setRamadan("on" to true)
        val day = "2027-02-10"
        val routine = dayTimeline(store, content, day, zone = zone).filter { it.meal != null }.map { it.title to rtClock(it.min) }
        val shown = shownMeals(store, content, day, zone = zone)
        assertEquals(routine, shown.map { it.name to it.whenText })
        assertTrue(shown.first().name == "Suhoor" && shown.any { it.name == "Iftar meal" })
        assertEquals("Suhoor: Oats", shownFood(store, content, day, "Breakfast: Oats", zone))
        assertEquals("Kebab", shownFood(store, content, day, "Kebab", zone))
        // any other day keeps the plan's own names, order and times
        assertEquals(content.meals("2027-03-20", store).map { it.slot to it.whenText }, shownMeals(store, content, "2027-03-20", zone = zone).map { it.name to it.whenText })
        assertEquals("Breakfast: Oats", shownFood(store, content, "2027-03-20", "Breakfast: Oats", zone))
    }

    /** Meal, Daily log and Care show the time Routine shows, on every shift day, and a prayer is only "in your break" when the break is inside its time. */
    @Test fun oneTimeForEverythingAndHonestPrayerAdvice() {
        store.setShift("2027-01-04", "evening"); store.setPrayer("on" to true, "lat" to 52.52, "lon" to 13.405, "place" to "Berlin", "method" to "mwl", "asr" to "hanafi")
        val care = content.care(store); var shiftDays = 0; var inBreak = 0; var outside = 0
        generateSequence(java.time.LocalDate.parse("2027-01-04")) { it.plusDays(3) }.takeWhile { it.year == 2027 }.forEach { d ->
            val day = d.toString(); val line = dayTimeline(store, content, day).associateBy { it.key }
            assertEquals(day, care.ids(store.shiftOn(day), day).associateWith { rtClock(line.getValue("care:$it").min) }, careTimes(store, content, day))
            val shift = store.shiftOn(day)?.let { content.shifts.getValue(it) } ?: return@forEach; shiftDays++
            shownMeals(store, content, day).forEach { m -> assertEquals("$day ${m.name}", rtClock(line.getValue("meal:${m.meal.slot}").min), m.time); assertTrue(m.whenText.startsWith(m.time)) }
            val (b0, b1) = shift.pause.split('–').map { rtMin(it)!! }
            val t = store.prayerTimes(content, day, java.time.ZoneId.systemDefault())!!; val next = mapOf("fajr" to "sunrise", "dhuhr" to "asr", "asr" to "maghrib", "maghrib" to "isha")
            t.keys.filter { "pray:$it" in line }.forEach { k ->
                val it = line.getValue("pray:$k"); if (!it.sub.contains("during your shift", ignoreCase = true)) return@forEach
                var end = next[k]?.let { n -> t.getValue(n) } ?: 9999; while (end < it.min) end += 1440
                val fits = minOf(b1.toDouble(), end.toDouble()) - maxOf(b0.toDouble(), it.min) >= 10
                assertEquals("$day $k: ${it.sub}", fits, "in your break" in it.sub); if (fits) inBreak++ else outside++
            }
        }
        assertTrue("$shiftDays $inBreak $outside", shiftDays > 50 && inBreak > 0 && outside > 0)
    }

    @Test fun noWaterReminderInsideTheFast() {
        store.setRamadan("on" to true)
        val water = ReminderSettings.Water(enabled = true, every = 2.0, from = "05:00", to = "21:00")
        val day = LocalDate.of(2027, 2, 10)
        val t = store.fastTimes(content, "2027-02-10", zone)!!
        fun dry(at: LocalDateTime) = store.dryAt(content, at.toLocalDate().toString(), at.hour * 60 + at.minute, zone)
        // 05:00 is before Fajr; the next one after it is the first after Maghrib
        assertTrue(t.fajr in 301..419 && t.maghrib in 1020..1139)
        assertEquals(day.atTime(5, 0), nextWater(day.atTime(4, 0), water, false, ::dry))
        assertEquals(day.atTime(19, 0), nextWater(day.atTime(5, 0), water, false, ::dry))
        // the boundaries: dry from Fajr, free again at Maghrib
        assertTrue(store.dryAt(content, "2027-02-10", t.fajr, zone)); assertFalse(store.dryAt(content, "2027-02-10", t.fajr - 1, zone))
        assertFalse(store.dryAt(content, "2027-02-10", t.maghrib, zone))
        // "can't fast today" brings them back
        store.setFast("2027-02-10", 2)
        assertEquals(day.atTime(7, 0), nextWater(day.atTime(5, 0), water, false, ::dry))
        // every reminder of the whole month inside the fast: the first one after it is still found
        val noon = ReminderSettings.Water(enabled = true, every = 1.0, from = "10:00", to = "14:00")
        store.setFast("2027-02-10", null)
        assertEquals(LocalDateTime.of(2027, 3, 9, 10, 0), nextWater(LocalDate.of(2027, 2, 8).atTime(9, 0), noon, false, ::dry))
    }

    @Test fun theFastingScreen() {
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { MealPage { FastingScreen(store, content, {}, today = "2027-02-12", zone = zone) } } } }
        rule.onNodeWithText("Day 5 of 29. 0 fasts kept so far.").assertExists()
        rule.onNodeWithText("8 February 2027 to 8 March 2027, 29 days, by the calculated calendar.").assertExists()
        rule.onNodeWithText("Ramadan mode").performClick()
        assertTrue(store.ramadanOn())
        rule.onNodeWithText("Ramadan mode").assertIsOn()
        rule.onNodeWithText("A day later").performClick()
        assertEquals(1, store.ramadanShift())
        rule.onNodeWithText("As calculated").performClick()
        Toasts.clear()
        // the grid: fasted, not fasted, clear
        val first = "Day 1, Mon 8 Feb: "
        rule.onNodeWithContentDescription(first + "not marked").performScrollTo().performClick()
        assertEquals(1, store.fastMark("2027-02-08"))
        rule.onNodeWithContentDescription(first + "Fasted").performClick()
        assertEquals(2, store.fastMark("2027-02-08"))
        rule.onNodeWithContentDescription(first + "Not fasted").performClick()
        assertNull(store.fastMark("2027-02-08"))
        rule.onNodeWithContentDescription("Day 6, Sat 13 Feb: not marked").assertIsNotEnabled()
        store.setFast("2027-02-08", 1); store.setFast("2027-02-09", 1); store.setFast("2027-02-10", 2); store.setFast("2027-02-11", 1)
        rule.onNodeWithText("Day 5 of 29. 3 fasts kept so far.").assertExists()
        rule.onNodeWithText("Fast today").assertDoesNotExist()           // inside Ramadan there is nothing to add
        rule.onNodeWithText("Day 5 of 29. 3 fasts kept so far.").performScrollTo()
        shot("fasting-screen")
        rule.onNodeWithText("Days to make up").performScrollTo()
        rule.onNodeWithText("Ill, travelling", substring = true).performScrollTo()
        shot("fasting-screen-bottom")
        rule.onNodeWithText("Change city or method").performScrollTo().performClick()
        rule.onNodeWithText("Use my location").assertExists()
    }

    @Test fun anExtraFastAndTheMoreRow() {
        rule.setContent { MizanTheme { MoreSection(store, content, "fasting", {}, {}) } }
        rule.onNodeWithText("Fast today").performScrollTo().performClick()
        assertEquals(3, store.fastMark(todayKey()))
        rule.onNodeWithText("Fasting today").assertExists()
        rule.onNodeWithText("Fasting today").performClick()
        assertNull(store.fastMark(todayKey()))
    }

    @Test fun moreListsFasting() {
        rule.setContent { MizanTheme { MoreSection(store, content, "more", {}, {}) } }
        rule.onNodeWithText("Ramadan and fasting").assertExists()
        rule.onNodeWithText("Suhoor, iftar and days to make up").assertExists()
    }

    @Test fun theCardOnToday() {
        store.setRamadan("on" to true)
        var day by mutableStateOf("2027-02-12")
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { MealPage { FastCard(store, content, day, {}, {}, now = { LocalTime.of(12, 0) }, zone = zone) } } } }
        rule.onNodeWithText("Ramadan, day 5").assertExists()
        rule.onNodeWithText("Iftar in ", substring = true).assertExists()
        rule.onNodeWithText("I fasted").performClick()
        assertEquals(1, store.fastMark(day))
        shot("fasting-card")
        rule.onNodeWithText("I can't fast today").performClick()
        assertEquals(2, store.fastMark(day))
        rule.onNodeWithText("Not fasting today").assertExists()
        rule.onNodeWithText("Undo").performClick()
        assertNull(store.fastMark(day))
        rule.onNodeWithText("Ramadan, day 5").assertExists()
        // the heads-up shows only while nothing is set up, in the two weeks before
        store.lifePut("hp", store.life("hp")!!.apply { remove("ramadan") })
        day = "2027-01-25"
        rule.onNodeWithText("Ramadan starts in 14 days.", substring = true).assertExists()
        day = "2027-02-07"
        rule.onNodeWithText("Ramadan starts tomorrow.", substring = true).assertExists()
        shot("fasting-banner")
        day = "2027-01-24"
        rule.onAllNodesWithText("Ramadan starts", substring = true).fetchSemanticsNodes().let { assertEquals(0, it.size) }
    }

    @Test fun todayShowsTheFast() {
        store.setFast(todayKey(), 3)
        rule.setContent { MizanTheme { TodayScreen(store, content, {}, {}, {}) } }
        rule.onNodeWithText("Make-up fast").performScrollTo()
        rule.onNodeWithText("Suhoor until").assertExists()
        shot("fasting-today")
    }

    @Test fun theNoteOnTheMealPlan() {
        store.setFast(todayKey(), 3)
        var opened = false
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { MealsScreen(store, content) { opened = true } } } }
        rule.onNodeWithText("Fasting day. Suhoor until", substring = true).performScrollTo()
        shot("fasting-meal-note")
        rule.onNodeWithText("Fasting day. Suhoor until", substring = true).performClick()
        assertTrue(opened)
    }

    @Test fun routineOnAFastingEarlyShiftDay() {
        store.asSample(); store.setRamadan("on" to true)
        // the first early-shift day on or before today, shown as a fasting day
        val today = LocalDate.now()
        val day = (0L..30L).map { today.minusDays(it).toString() }.first { store.shiftOn(it) == "morning" }
        store.setFast(day, 1)
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { RoutineScreen(store, content, now = LocalTime.of(12, 0)) } } }
        repeat(40) { if (rule.onAllNodesWithText(io.github.idarkdeveloper.mizan.ui.shortDate(day)).fetchSemanticsNodes().isEmpty()) rule.onNodeWithContentDescription("Previous day").performClick() }
        rule.onNodeWithText("Suhoor").performScrollTo()
        rule.onNodeWithText("Iftar meal").assertExists()
        shot("fasting-routine")
        rule.onNodeWithText("Iftar meal").performScrollTo()
        shot("fasting-routine-iftar")
    }
}
