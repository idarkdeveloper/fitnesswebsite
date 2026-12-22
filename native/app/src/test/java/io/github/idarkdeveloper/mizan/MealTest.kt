package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.setShift
import io.github.idarkdeveloper.mizan.data.shiftForWeek
import io.github.idarkdeveloper.mizan.data.shiftOn
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.toggleShiftDay
import io.github.idarkdeveloper.mizan.ui.MealsScreen
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Meal side against what the web app computes (src/test/resources/web-meals.json, from tools/native-fixtures.js). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MealTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val web by lazy { JSONObject(javaClass.classLoader!!.getResource("web-meals.json")!!.readText()) }
    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }

    @Test fun shiftsRotateLikeTheWebApp() {
        val store = Store(rule.activity)
        assertEquals("evening", store.shiftForWeek("2026-11-23"))       // the seeded week
        assertEquals("morning", store.shiftForWeek("2026-11-30"))
        assertNull(store.shiftForWeek("2026-11-16"))                    // nothing before the first set week
        assertNull(store.shiftOn("2026-11-28"))                         // a Saturday
        val case = web.getJSONObject("shiftCase")
        store.setShift("2026-12-07", "off"); store.setShift("2027-01-04", "morning")
        listOf(2, 3, 4, 5, 6).forEach { if (it == 2 || it == 4 || it == 5) store.toggleShiftDay(it) }
        store.toggleShiftDay(6)                                         // work Monday, Wednesday, Saturday
        val weeks = case.getJSONObject("weeks"); for (w in weeks.keys()) assertEquals(w, weeks.optString(w).takeIf { !weeks.isNull(w) }, store.shiftForWeek(w))
        val days = case.getJSONObject("days"); for (d in days.keys()) assertEquals(d, days.optString(d).takeIf { !days.isNull(d) }, store.shiftOn(d))
    }

    @Test fun plansMatchTheWebApp() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        val days = web.getJSONArray("days")
        for (i in 0 until days.length()) {
            val d = days.getJSONObject(i); val day = d.getString("day")
            val mine = content.meals(day, store); val theirs = d.getJSONArray("meals")
            assertEquals("$day shift", d.optString("shift").takeIf { !d.isNull("shift") }, store.shiftOn(day))
            assertEquals("$day meals", theirs.length(), mine.size)
            mine.forEachIndexed { j, m ->
                val t = theirs.getJSONObject(j); val where = "$day ${m.slot}"
                assertEquals(where, t.getString("slot"), m.slot)
                val items = t.getJSONArray("items")
                assertEquals(where, (0 until items.length()).map { items.getJSONArray(it).let { p -> p.getString(0) to p.getDouble(1) } }, m.dishes.map { it.first.id to it.second })
                assertEquals(where, t.getString("text"), m.title)
                assertEquals(where, t.getInt("kcal"), m.kcal); assertEquals(where, t.getInt("protein"), m.protein)
                assertEquals(where, t.optString("at").takeIf { !t.isNull("at") }, m.at)
                assertEquals(where, t.getBoolean("pack"), m.pack); assertEquals(where, t.getString("note"), m.note)
                val nut = t.getJSONObject("nut"); for (k in nut.keys()) assertEquals("$where $k", nut.getDouble(k), m.nutrients()!!.getDouble(k), 0.001)
            }
            assertEquals("$day total", d.getInt("kcal"), mine.sumOf { it.kcal })
        }
    }

    @Test fun mealScreen() {
        val store = Store(rule.activity); val content = Content(rule.activity); val day = todayKey()
        rule.setContent { MizanTheme { MealsScreen(store, content) } }
        shot("meal-week")
        rule.onNodeWithText("Meal plan").performScrollTo()
        shot("meal-day")
        val dish = content.meals(day, store).first().title.substringBefore(" + ")
        rule.onAllNodesWithText(dish)[0].performScrollTo().performClick()
        shot("meal-recipe-view")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Next week", substring = true).performScrollTo().performClick()
        shot("meal-next-week")
        rule.onNodeWithText("Grocery ·", substring = true).performScrollTo().performClick()
        shot("meal-grocery")
        rule.onNodeWithText("Meals").performScrollTo().performClick()
        rule.onNodeWithText("meals timed around it", substring = true).performScrollTo().performClick()
        shot("meal-shift")
    }
}
