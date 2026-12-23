package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the app on the build machine, saves pictures to build/outputs/roborazzi, and checks the basics work.
 * Dialogs are not opened here: in this test environment an open dialog never settles, so forms are filled by
 * writing to the Store instead.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }

    @Test fun app() {
        val day = todayKey()
        val store = Store(rule.activity)
        store.rename("Sam")
        store.set(day, "weight", 112.7f); store.changeGoalWeight(85f)
        store.set(day, "steps", 4200f); store.set(day, "mood", 3f)
        store.lifePut("g:g1", obj("title" to "Read 24 books", "why" to "Less scrolling", "target" to 24, "value" to 3, "unit" to "books", "at" to 1))
        store.lifePut("ev:e1", obj("title" to "Dentist", "day" to day, "start" to "14:00", "end" to "15:00"))
        store.lifePut("m:m1", obj("label" to "Groceries", "amount" to 20.0, "kind" to "out", "day" to day))
        store.lifePut("cfg", obj("budget" to 300.0))
        store.lifePut("j:$day", obj("mood" to 3, "text" to "A calm day."))
        store.lifePut("hab:h1", obj("name" to "Read 20 pages"))
        val content = Content(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.mainClock.advanceTimeBy(3000)
        shot("today-top")

        // adding a glass saves 250 ml and survives a fresh Store (i.e. an app restart)
        rule.onNodeWithContentDescription("Add a glass of water, 250 millilitres").performScrollTo().performClick()
        rule.waitForIdle()                                                  // the message has to be on screen before its 5 s can pass
        rule.mainClock.advanceTimeBy(5200)                                  // the "Water: ..." message goes after 5 s
        shot("today-after")
        assertEquals(250f, Store(rule.activity).get(day, "water"))

        // Exercise: train every day (so today has a session); "Start workout" on Today opens the workout
        val training = content.training(store)
        rule.runOnUiThread { (1..7).filter { it !in training.days }.forEach { training.toggleDay(it) } }
        rule.onNodeWithText("TODAY'S WORKOUT").performScrollTo()
        Thread.sleep(1200); shot("today-workout-card")
        rule.onNodeWithText("Start workout").performScrollTo()
        Thread.sleep(1200); shot("today-workout")
        rule.onNodeWithText("Breakfast").performScrollTo().performClick()            // tick a meal on Today
        assertEquals(1f, Store(rule.activity).get(day, "rt:meal:Breakfast"))
        rule.mainClock.advanceTimeBy(5200)                                           // let the "Added" message go: it covers the buttons under it
        shot("today-food")
        rule.onNodeWithText("Start workout").performScrollTo().performClick()
        shot("workout")
        var guard = 0
        fun there(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        rule.onNodeWithText("Skip").performClick()                                   // the warm-up
        while (Store(rule.activity).lifeList("wo:").isEmpty() && guard++ < 80) {
            when {
                there("· Skip") -> rule.onNodeWithText("· Skip", substring = true).performScrollTo().performClick()
                there("Set done") -> rule.onNodeWithText("Set done").performScrollTo().performClick()
                else -> rule.onNodeWithText("✓ Finish workout").performScrollTo().performClick()
            }
        }
        shot("workout-done")
        assertEquals(1f, Store(rule.activity).get(day, "rt:workout"))
        rule.onNodeWithText("Done").performScrollTo().performClick()                 // back to Today, as in the web app
        rule.onNodeWithText("Exercise").performClick()
        rule.onNodeWithTag("ladder-pushups").performScrollTo()
        Thread.sleep(1500); shot("exercise-grid")                                   // photos load off the main thread
        assertEquals(true, content.hasPicture("pushups"))
        rule.onNodeWithTag("ladder-pushups").performClick()
        Thread.sleep(800); shot("ladder")
        rule.onNodeWithContentDescription("Back").performClick()

        // Meals: tick breakfast, open its recipe, then the grocery list
        rule.onNodeWithText("Meal").performClick()
        shot("meals")
        rule.onNodeWithContentDescription("Breakfast logged. Remove it").performScrollTo().assertExists()     // ticked on Today
        rule.onAllNodesWithText(content.meals(day, store).first().title.substringBefore(" + "))[0].performScrollTo().performClick()
        shot("meal-recipe")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Grocery ·", substring = true).performScrollTo().performClick()
        shot("grocery")

        // Care: pick a shift and tick the first routine of the day
        rule.onNodeWithText("Care").performClick()
        rule.onNodeWithText("Morning shift").performClick()
        val first = content.care(store).forDay(day).first()
        rule.onNodeWithContentDescription("${first.title}, not done").performScrollTo().performClick()
        shot("care")
        assertEquals(1f, Store(rule.activity).get(day, "care:${first.id}"))                 // the same key the web app uses
        assertEquals(false, content.dishes.values.any { d -> d.steps.any { content.step(it).contains("{") } })   // no raw placeholders in recipes

        // Routine: the day in order, with the meal already ticked
        rule.onNodeWithText("Routine").performClick()
        rule.onNodeWithText("Wake up").performClick()
        shot("routine")
        assertEquals(1f, Store(rule.activity).get(day, "rt:wake"))

        // More and the planner screens behind it
        rule.onNodeWithText("More").performClick()
        shot("more")
        rule.mainClock.advanceTimeBy(5200)                                           // let the "Done" message go: it covers the row under it
        rule.onNodeWithText("Goals").performScrollTo().performClick()
        rule.onNodeWithContentDescription("One more").performClick()
        rule.onNodeWithText("4 of 24 books").assertExists()
        shot("goals")
        assertEquals(4, Store(rule.activity).life("g:g1")!!.optInt("value"))

        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("My habits").performScrollTo().performClick()
        rule.onNodeWithText("Read 20 pages").performClick()                 // tick it for today
        shot("habits")
        assertEquals(1f, Store(rule.activity).get(day, "rt:hab:h1"))

        for (screen in listOf("Journal", "Calendar", "Library", "Money", "Vision board", "Notes", "Sunday reset", "Life areas", "Breathe")) {
            rule.onNodeWithContentDescription("Back").performClick()
            rule.onNodeWithText(screen).performScrollTo().performClick()
            shot(screen.lowercase().replace(' ', '-'))
        }

        // Account data: a document shaped like the web app's sync document is brought in, and nothing local is lost
        val (logs, entries) = store.importCloud(org.json.JSONObject("""{"profile":{"name":"Sam R","theme":"garden"},"hprofile":{"waterGoal":3000,"stepGoal":7000,"goalWeight":85},
            "hlog":{"2026-12-01|weight":113.4,"2026-12-01|water":1500},"life":{"n:x1":{"title":"From the web","body":"hello","at":5}},
            "current":{"pushups":2},"levels":{"wall-pushups":3},"routineId":"full-body","trainingDays":[0,2,4]}"""))
        assertEquals(2 to 1, logs to entries)
        assertEquals(3000f, store.waterGoal); assertEquals("Sam R", store.name)
        assertEquals(113.4f, Store(rule.activity).get("2026-12-01", "weight"))
        assertEquals("From the web", Store(rule.activity).life("n:x1")!!.optString("title"))
        assertEquals(listOf(2, 4, 7), content.training(store).days)                  // the web's Sunday (0) becomes 7
        assertEquals("full-body", content.training(store).plan.id)
        assertEquals(4, Store(rule.activity).life("g:g1")!!.optInt("value"))          // what was only on this phone is kept

        // Profile: switch to the Light theme, which is remembered
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Profile & settings").performScrollTo().performClick()
        shot("profile")
        rule.onNodeWithText("Sam R").performScrollTo().performClick()           // the account card
        rule.onNodeWithText("Sign in").performScrollTo().performClick()
        shot("account")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Light").performScrollTo().performClick()
        shot("profile-light")
        assertEquals("light", Store(rule.activity).theme)
        rule.onNodeWithText("Today").performClick()
        shot("today-light")
        rule.runOnUiThread { io.github.idarkdeveloper.mizan.ui.Garden.use("garden") }
    }
}
