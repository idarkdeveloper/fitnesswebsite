package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.foodOn
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.prayerCfg
import io.github.idarkdeveloper.mizan.data.search
import io.github.idarkdeveloper.mizan.data.setShift
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.PrayerView
import io.github.idarkdeveloper.mizan.ui.RoutineScreen
import io.github.idarkdeveloper.mizan.ui.isDone
import io.github.idarkdeveloper.mizan.ui.myDay
import io.github.idarkdeveloper.mizan.ui.nextItem
import io.github.idarkdeveloper.mizan.ui.savePrayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalTime

/** The Routine tab: screenshots of the three kinds of day, ticking, and "what is next". */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class RoutineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }
    private val day = todayKey()

    private fun show(shift: String): Pair<Store, Content> {
        val store = Store(rule.activity); val content = Content(rule.activity)
        store.setShift(mondayOfDay(day), shift)
        store.hpSetAllDays()
        rule.setContent { MizanTheme { RoutineScreen(store, content, now = LocalTime.of(10, 0)) } }
        return store to content
    }

    /** Work every day, so the shift shows whatever weekday the test runs on. */
    private fun Store.hpSetAllDays() = lifePut("hp", hp().put("shiftDays", "0,1,2,3,4,5,6"))

    @Test fun dayOff() {
        val (store, content) = show("off")
        shot("routine-off")
        rule.onNodeWithText("Day off: wake 07:00, sleep 22:00", substring = true).assertExists()
        rule.onNodeWithText("Wake up").performClick()
        assertEquals(1f, store.get(day, "rt:wake"))

        // A routine unfolds into its steps; ticking them all ticks the routine, and unticking it clears them
        val care = content.care(store).routine(content.care(store).ids(null, day).first())!!
        rule.onNodeWithText(care.title).performScrollTo().performClick()
        care.steps.forEach { (name, _) -> rule.onAllNodesWithText(name)[0].performScrollTo().performClick() }
        assertEquals(1f, store.get(day, "care:${care.id}"))
        shot("routine-care-open")
        rule.onNodeWithContentDescription("${care.title}: done, tap to undo").performScrollTo().performClick()
        assertEquals(null, store.get(day, "care:${care.id}")); assertEquals(null, store.get(day, "cs:${care.id}"))

        // A meal row logs the meal into the food log
        rule.onNodeWithContentDescription("Log breakfast").performScrollTo().performClick()
        assertEquals(1, store.foodOn(day).size)
        assertTrue(isDone(store, day, "meal:Breakfast"))
        rule.onNodeWithContentDescription("Breakfast: logged").assertExists()

        rule.onNodeWithText("Wake & sleep time on days off").performScrollTo()
        shot("routine-off-end")

        // Another kind of day is read-only
        rule.onNodeWithText("Early").performScrollTo().performClick()
        rule.onNodeWithText("Early shift: wake 03:00, sleep 20:30 · preview").assertExists()
        rule.onNodeWithContentDescription("Log breakfast").assertDoesNotExist()
        shot("routine-preview")
        rule.onNodeWithText("This day").performClick()

        rule.onNodeWithContentDescription("Previous day").performScrollTo().performClick()
        rule.onNodeWithText("Back to today").assertExists()
    }

    @Test fun morningShift() {
        show("morning")
        shot("routine-morning")
        rule.onNodeWithText("Early shift: wake 03:00, sleep 20:30", substring = true).assertExists()
        rule.onNodeWithText("Get tomorrow ready").performScrollTo()
        shot("routine-morning-end")
    }

    @Test fun eveningShift() {
        show("evening")
        shot("routine-evening")
        rule.onNodeWithText("Cook a double portion").performScrollTo()
        rule.onAllNodesWithText("Recipe steps")[0].performScrollTo().performClick()
        shot("routine-evening-recipe")
    }

    /** The same cases as tools/test-plus.js. */
    @Test fun placesByPostcodeOrName() {
        val places = Content(rule.activity).places
        fun find(q: String) = places.search(q).map { "${it.place.name} | ${it.note}" }
        for (q in listOf("50667", "D-50667 Köln")) assertEquals(q, listOf("Köln | 50667, North Rhine-Westphalia"), find(q))
        for (q in listOf("köln", "Koeln", "koln", "COLOGNE")) assertEquals(q, "Köln | North Rhine-Westphalia", find(q).first())
        assertEquals("Delhi | India", find("delhi").first()); assertEquals("Makkah | Saudi Arabia", find("mecca").first())
        for (q in listOf("k", "99999", "Xyzzy")) assertEquals(q, emptyList<String>(), find(q))
    }

    @Test fun prayerTimesScreenAndRows() {
        val store = Store(rule.activity); val content = Content(rule.activity); var left = false
        assertFalse(savePrayer(store, null, "mwl", "hanafi"))        // no place yet
        content.places
        rule.setContent { MizanTheme { androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) { PrayerView(store, content) { left = true } } } }
        val field = rule.onNode(hasSetTextAction())
        fun save() { rule.onNodeWithText("Save").performScrollTo().performClick(); rule.waitForIdle() }
        fun type(t: String, shown: String) { field.performTextReplacement(t); rule.waitUntil(5000) { rule.onAllNodesWithText(shown).fetchSemanticsNodes().isNotEmpty() } }
        save(); rule.onNodeWithText("Type your postcode or city, or use your location.").assertExists(); field.assertIsFocused()
        type("qqqq", "No place found. Check the spelling, try the postcode, or use your location.")
        type("Neustadt", "Neustadt"); save(); rule.onNodeWithText("Tap your place in the list.").assertExists(); assertFalse(left)
        type("8033", "80331, Bavaria"); shot("prayer-city-search")
        rule.onNodeWithText("80331, Bavaria").performScrollTo().performClick()
        rule.onNodeWithText("München, Bavaria. Tap Save to use it.").assertExists(); save()
        val c = store.prayerCfg()!!
        assertTrue(left); assertEquals("München", c.getString("place")); assertEquals(48.15, c.getDouble("lat"), 0.0001); assertTrue(c.getBoolean("on"))
        assertTrue(savePrayer(store, null, "diyanet", "standard"))    // the place stays
        assertEquals("München", store.prayerCfg()!!.getString("place")); assertEquals("diyanet", store.prayerCfg()!!.getString("method"))
        rule.waitForIdle(); field.performScrollTo(); shot("routine-prayer-settings")
        rule.onNodeWithText("Use my location").assertExists()
    }

    @Test fun nextFollowsTheClock() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        store.setShift(mondayOfDay(day), "off")
        assertEquals("Wake up", nextItem(store, content, day, LocalTime.of(7, 0))!!.title)
        assertEquals("Wind down", nextItem(store, content, day, LocalTime.of(21, 30))!!.title)
        // information rows are not counted
        val (done, total) = myDay(store, content, day)
        assertEquals(0, done); assertTrue(total > 8)
    }

    /** Sign-in import brings the web app's routine settings in. */
    @Test fun importsRoutineSettings() {
        val store = Store(rule.activity)
        store.importCloud(org.json.JSONObject("""{"hprofile":{"wake":"08:15","sleepAt":"23:10","prayer":{"on":true,"lat":50.11,"lon":8.682,"place":"Frankfurt","method":"isna","asr":"hanafi"}}}"""))
        val again = Store(rule.activity)
        assertEquals("08:15", again.hp().getString("wake")); assertEquals("23:10", again.hp().getString("sleepAt"))
        assertEquals("Frankfurt", again.prayerCfg()!!.getString("place"))
    }
}
