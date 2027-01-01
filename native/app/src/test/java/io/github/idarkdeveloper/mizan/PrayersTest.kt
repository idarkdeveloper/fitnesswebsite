package io.github.idarkdeveloper.mizan

import android.app.AlarmManager
import android.app.NotificationManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.MADE_UP
import io.github.idarkdeveloper.mizan.data.MISSED
import io.github.idarkdeveloper.mizan.data.PRAYED
import io.github.idarkdeveloper.mizan.data.PRAYERS
import io.github.idarkdeveloper.mizan.data.ReminderReceiver
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.nextPrayer
import io.github.idarkdeveloper.mizan.data.nextPrayerCall
import io.github.idarkdeveloper.mizan.data.prayerTimes
import io.github.idarkdeveloper.mizan.data.prayedTheRest
import io.github.idarkdeveloper.mizan.data.prayerCount
import io.github.idarkdeveloper.mizan.data.prayerMark
import io.github.idarkdeveloper.mizan.data.prayerName
import io.github.idarkdeveloper.mizan.data.prayerStreak
import io.github.idarkdeveloper.mizan.data.prayersOwed
import io.github.idarkdeveloper.mizan.data.setPrayer
import io.github.idarkdeveloper.mizan.data.setPrayerMark
import io.github.idarkdeveloper.mizan.data.syncedPath
import io.github.idarkdeveloper.mizan.data.tapPrayer
import io.github.idarkdeveloper.mizan.data.tracksPrayers
import io.github.idarkdeveloper.mizan.ui.Feel
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.MealPage
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.PrayerCard
import io.github.idarkdeveloper.mizan.ui.PrayersScreen
import io.github.idarkdeveloper.mizan.ui.isDone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/** The daily prayer tracker: its rules, the card on Today and the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h1500dp-xxhdpi")
class PrayersTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val zone = ZoneId.of("Europe/Berlin")
    private val today = "2027-02-10"          // a Wednesday
    private val content by lazy { Content(rule.activity) }
    private lateinit var store: Store

    @Before fun setUp() { store = Store(rule.activity); store.reset(); store.rename("Sam"); Garden.use("garden") }

    private fun place() = store.setPrayer("lat" to 52.52, "lon" to 13.405, "place" to "Berlin", "method" to "mwl", "asr" to "hanafi")
    private fun shot(name: String) { rule.waitForIdle(); rule.onRoot().captureRoboImage("build/outputs/roborazzi/prayers-$name.png") }

    @Test fun oneRecordWithRoutine() {
        store.tapPrayer(today, "fajr", PRAYED); assertTrue(isDone(store, today, "pray:fajr"))
        store.tapPrayer(today, "fajr", PRAYED); assertNull(store.prayerMark(today, "fajr"))
        store.tapPrayer(today, "fajr", MISSED); assertFalse(isDone(store, today, "pray:fajr"))
        store.setPrayerMark(today, "fajr", MADE_UP); assertTrue(isDone(store, today, "pray:fajr"))
        store.tapPrayer(today, "fajr", PRAYED); assertNull("made up is cleared the same way", store.prayerMark(today, "fajr"))
        assertTrue(syncedPath("hlog.$today|rt:pray:fajr"))
    }

    @Test fun owedAndFullDays() {
        store.setPrayerMark("2027-02-08", "dhuhr", MISSED); store.setPrayerMark(today, "dhuhr", MISSED)
        store.prayedTheRest("2027-02-08"); assertEquals(4, store.prayerCount("2027-02-08"))
        assertEquals(listOf("2027-02-08", today), store.prayersOwed()["dhuhr"]); assertEquals(0, store.prayerStreak(today))
        store.setPrayerMark("2027-02-08", "dhuhr", MADE_UP); store.prayedTheRest("2027-02-09")
        assertEquals("today is still open", 2, store.prayerStreak(today))
        PRAYERS.forEach { store.setPrayerMark(today, it, PRAYED) }; assertEquals(3, store.prayerStreak(today))
    }

    @Test fun timesAndNames() {
        assertFalse(store.tracksPrayers(today)); assertEquals("0 of 5 prayed", store.nextPrayer(content, today, 700, zone))
        place(); assertTrue(store.tracksPrayers(today))
        assertEquals("Asr in 2 h 18 min", store.nextPrayer(content, today, 13 * 60, zone))      // as on the website
        assertEquals("0 of 5 prayed", store.nextPrayer(content, today, 23 * 60, zone))
        assertEquals("Isha after midnight still comes", true, store.nextPrayer(content, "2027-06-20", 23 * 60 + 30, zone).startsWith("Isha in"))
        assertEquals("Jumu'ah", prayerName(content, "2027-02-12", "dhuhr")); assertEquals("Dhuhr", prayerName(content, today, "dhuhr"))
    }

    @Test fun cardOnToday() {
        place(); var opened = 0; var ticks = 0; Feel.tick = { ticks++ }
        rule.setContent { MizanTheme { Column { PrayerCard(store, content, today, { opened++ }, { LocalTime.of(13, 0) }, zone) } } }
        rule.onNodeWithText("Asr in 2 h 18 min").assertExists()
        rule.onNodeWithContentDescription("Fajr, 05:37: mark prayed").performClick(); assertEquals(PRAYED, store.prayerMark(today, "fajr"))
        shot("card")
        rule.onNodeWithContentDescription("Fajr, 05:37: prayed, tap to undo").performClick(); assertNull(store.prayerMark(today, "fajr"))
        assertEquals("a tick is felt once, taking it back is not", 1, ticks); Feel.tick = {}
        rule.onNodeWithText("Prayers").performClick(); assertEquals(1, opened)
    }

    @Test fun nextCall() {
        fun next(at: String) = store.nextPrayerCall(content, LocalDateTime.parse(at), zone)?.let { "${it.day} ${it.prayer} ${it.at}" }
        place(); assertNull("off until switched on", next("2027-02-10T13:00"))
        store.changePrayerAlerts(true); assertTrue(Store(rule.activity).prayerAlerts)
        assertEquals("2027-02-10 asr 2027-02-10T15:18", next("2027-02-10T13:00"))
        assertEquals("not twice at the same minute", "2027-02-10 maghrib 2027-02-10T17:09", next("2027-02-10T15:18"))
        store.setPrayerMark(today, "asr", PRAYED); assertEquals("2027-02-10 maghrib 2027-02-10T17:09", next("2027-02-10T13:00"))
        assertTrue("tomorrow's Fajr after Isha", next("2027-02-10T23:00")!!.startsWith("2027-02-11 fajr"))
        // midsummer: the Isha of the 20th begins on the 21st and still belongs to the 20th
        val isha = store.nextPrayerCall(content, LocalDateTime.parse("2027-06-21T00:01"), zone)!!
        val late = store.prayerTimes(content, "2027-06-20", zone)!!.getValue("isha")
        if (late > 1441) assertEquals("2027-06-20" to "isha", isha.day to isha.prayer) else assertEquals("fajr", isha.prayer)
        store.reset(); assertFalse(store.prayerAlerts); store.changePrayerAlerts(true); assertNull("no city", next("2027-02-10T13:00"))
    }

    @Test fun notifiesWithAPrayedButton() {
        val manager = shadowOf(rule.activity.getSystemService(NotificationManager::class.java))
        val alarms = shadowOf(rule.activity.getSystemService(AlarmManager::class.java))
        fun alert(prayer: String, at: String) = Reminders.prayer(rule.activity, store, content, today, prayer, LocalDateTime.parse(at), zone)
        place(); alert("asr", "2027-02-10T15:18"); assertEquals("switched off", 0, manager.size())
        store.changePrayerAlerts(true)
        alert("asr", "2027-02-10T17:00"); assertEquals("far too late", 0, manager.size())
        alert("asr", "2027-02-10T15:21"); assertEquals(1, manager.size())
        val note = manager.allNotifications.single()
        assertEquals("Time for Asr", note.extras.getString("android.title")); assertEquals("15:18 in Berlin", note.extras.getString("android.text"))
        assertEquals("Prayed", note.actions.single().title)
        val pressed = shadowOf(note.actions.single().actionIntent).savedIntent
        ReminderReceiver().onReceive(rule.activity, pressed)
        assertEquals(PRAYED, Store(rule.activity).prayerMark(today, "asr")); assertEquals("answered", 0, manager.size())
        // the alarm for the next prayer is set, and taken away with the switch
        val prayerAlarms = { alarms.scheduledAlarms.count { shadowOf(it.operation).savedIntent.action!!.endsWith("PRAYER_TIME") } }
        Reminders.schedule(rule.activity, store, content); assertEquals(1, prayerAlarms())
        store.changePrayerAlerts(false); Reminders.schedule(rule.activity, store, content); assertEquals(0, prayerAlarms())
    }

    @Test fun switchOnTheScreen() {
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { MealPage { PrayersScreen(store, content, {}, today, zone) } } } }
        rule.onNodeWithText("Prayer time notifications").performScrollTo().performClick()
        assertTrue(store.prayerAlerts)
        rule.onNodeWithText("Or type a postcode or city").assertExists()          // no city yet, so it asks for one
        place(); rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rule.onNodeWithText("Prayer time notifications").performScrollTo(); shot("alerts")
        rule.onNodeWithText("Prayer time notifications").performClick(); assertFalse(store.prayerAlerts)
    }

    @Test fun tappedNotificationOpensThePage() {
        rule.setContent { MizanTheme { MizanApp(store, content, "prayers") } }
        rule.onNodeWithText("Prayers to make up").assertExists()
    }

    @Test fun screen() {
        place(); store.prayedTheRest("2027-02-08")
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { MealPage { PrayersScreen(store, content, {}, today, zone) } } } }
        rule.onNodeWithContentDescription("Fajr: prayed").performClick(); rule.onNodeWithContentDescription("Dhuhr: missed").performClick()
        rule.onNodeWithText("1 of 5 today. Mark all five to start a run of full days.").assertExists()
        rule.onNodeWithContentDescription("Tue 9 Feb: not marked").performScrollTo().performClick()
        rule.onNodeWithText("Tuesday 9 February").assertExists()
        rule.onNodeWithText("Mark the rest prayed").performClick(); assertEquals(2, store.prayerStreak(today))
        rule.onNodeWithText("Back to today").performClick(); shot("screen")
        rule.onNodeWithContentDescription("I made up one Dhuhr").performScrollTo().performClick(); assertEquals(MADE_UP, store.prayerMark(today, "dhuhr"))
        rule.onNodeWithText("Nothing owed. A prayer you leave unmarked is not counted.").assertExists()
        rule.onNodeWithContentDescription("Month before").performClick(); rule.onNodeWithText("January 2027").assertExists()
    }

    @Test @Config(qualifiers = "w320dp-h1500dp-xhdpi", fontScale = 1.3f) fun narrowWithLargeText() {
        place(); store.setPrayerMark("2027-02-12", "fajr", PRAYED); store.setPrayerMark("2027-02-12", "dhuhr", MISSED); Garden.use("light")
        rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { MealPage {
            PrayerCard(store, content, "2027-02-12", {}, { LocalTime.of(13, 0) }, zone); PrayersScreen(store, content, {}, "2027-02-12", zone) } } } }
        shot("narrow"); Garden.use("garden")
    }
}
