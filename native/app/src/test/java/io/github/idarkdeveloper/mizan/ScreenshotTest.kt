package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
        store.rename("Affaf")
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
        rule.mainClock.advanceTimeBy(4000)
        shot("today-after")
        assertEquals(250f, Store(rule.activity).get(day, "water"))

        // Exercise: train every day (so today has a session), do the whole workout, and it is saved
        rule.onNodeWithText("Exercise").performClick()
        val training = content.training(store)
        (1..7).filter { it !in training.days }.forEach { training.toggleDay(it) }
        shot("exercise")
        rule.onNodeWithText("Start workout").performScrollTo().performClick()
        shot("workout")
        var guard = 0
        while (!Store(rule.activity).let { it.life("w:$day") != null } && guard++ < 40) {
            rule.onNodeWithText("Set done").performScrollTo().performClick()
            runCatching { rule.onNodeWithText("Skip rest").performClick() }
        }
        shot("workout-done")
        assertEquals(1f, Store(rule.activity).get(day, "rt:workout"))
        rule.onNodeWithText("Back to Exercise").performClick()
        rule.onNodeWithText("Pushups").performScrollTo().performClick()
        shot("ladder")
        rule.onNodeWithContentDescription("Back").performClick()

        // Meals: tick breakfast, open its recipe, then the grocery list
        rule.onNodeWithText("Meal").performClick()
        shot("meals")
        rule.onNodeWithContentDescription("Mark Breakfast eaten").performClick()
        assertEquals(1f, Store(rule.activity).get(day, "rt:meal:Breakfast"))
        rule.onNodeWithText("Breakfast").performClick()
        shot("meal-recipe")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Grocery list for this week").performScrollTo().performClick()
        shot("grocery")
        rule.onNodeWithContentDescription("Back").performClick()

        // Care: pick a shift and tick the first routine of the day
        rule.onNodeWithText("Care").performClick()
        rule.onNodeWithText("Morning shift").performClick()
        val first = content.care(store).forDay(day).first()
        rule.onNodeWithContentDescription("${first.title}, not done").performScrollTo().performClick()
        shot("care")
        assertEquals(1f, Store(rule.activity).get(day, "rt:care:${first.id}"))

        // Routine: the day in order, with the meal already ticked
        rule.onNodeWithText("Routine").performClick()
        rule.onNodeWithText("Wake up").performClick()
        shot("routine")
        assertEquals(1f, Store(rule.activity).get(day, "rt:wake"))

        // More and the planner screens behind it
        rule.onNodeWithText("More").performClick()
        shot("more")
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

        // Profile: switch to the Light theme, which is remembered
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Profile & settings").performScrollTo().performClick()
        rule.onNodeWithText("Light").performScrollTo().performClick()
        shot("profile-light")
        assertEquals("light", Store(rule.activity).theme)
        rule.onNodeWithText("Today").performClick()
        shot("today-light")
        rule.runOnUiThread { io.github.idarkdeveloper.mizan.ui.Garden.use("garden") }
    }
}
