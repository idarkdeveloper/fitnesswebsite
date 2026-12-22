package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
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
import androidx.compose.ui.test.performTextInput
import io.github.idarkdeveloper.mizan.data.HalalRules
import io.github.idarkdeveloper.mizan.data.Lookup
import io.github.idarkdeveloper.mizan.data.addFood
import io.github.idarkdeveloper.mizan.data.foodOn
import io.github.idarkdeveloper.mizan.data.halalCheck
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.hpSet
import io.github.idarkdeveloper.mizan.data.logPlanned
import io.github.idarkdeveloper.mizan.data.nutReference
import io.github.idarkdeveloper.mizan.data.objects
import io.github.idarkdeveloper.mizan.data.planLogged
import io.github.idarkdeveloper.mizan.data.readProduct
import io.github.idarkdeveloper.mizan.data.recentFoods
import io.github.idarkdeveloper.mizan.data.removeFood
import io.github.idarkdeveloper.mizan.data.repeatDay
import io.github.idarkdeveloper.mizan.data.restoreFood
import io.github.idarkdeveloper.mizan.data.seedFoods
import io.github.idarkdeveloper.mizan.data.shiftDays
import io.github.idarkdeveloper.mizan.data.targets
import io.github.idarkdeveloper.mizan.data.topUps
import io.github.idarkdeveloper.mizan.data.unlogPlanned
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.isDone
import java.time.LocalDate
import org.junit.Assert.assertTrue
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

    @Test fun targetsAndTopUpsMatchTheWebApp() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        val cases = web.getJSONArray("targets")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val where = "case $i"
            store.reset()
            val hp = c.getJSONObject("hp")
            for (k in hp.keys()) if (k == "goalWeight") store.changeGoalWeight(hp.getDouble(k).toFloat()) else store.hpSet(k to hp.get(k))
            c.optJSONObject("hlog")?.let { log -> for (k in log.keys()) store.set(k.substringBefore('|'), k.substringAfter('|'), log.getDouble(k).toFloat()) }
            c.optJSONArray("meals")?.let { store.changeMealLog(it.objects()) }
            val t = store.targets("2026-12-22")
            if (c.isNull("out")) { assertNull(where, t); continue }
            val w = c.getJSONObject("out")
            assertEquals(where, w.getInt("kcal"), t!!.kcal); assertEquals(where, w.getInt("protein"), t.protein)
            assertEquals(where, w.getDouble("tdee"), t.tdee, 1.0); assertEquals(where, w.getDouble("formula"), t.formula, 1.0)
            assertEquals(where, w.getBoolean("adaptive"), t.learned != null)
            val ref = c.getJSONObject("ref"); nutReference(t).forEach { (k, v) -> assertEquals("$where $k", ref.getInt(k), v) }
            val top = c.getJSONArray("top")
            assertEquals(where, (0 until top.length()).map { top.getJSONArray(it).let { p -> p.getString(0) to p.getDouble(1) } },
                topUps(content.meals("2026-12-22", store), t, content.dishes).map { it.first.id to it.second })
        }
    }

    @Test fun halalCheckMatchesTheWebApp() {
        val rules = HalalRules(Content(rule.activity).halal)
        val cases = web.getJSONArray("halal")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i); val out = c.getJSONObject("out")
            val mine = halalCheck(c.getJSONObject("product"), rules)
            assertEquals("product $i", out.getString("level"), mine.level); assertEquals("product $i", out.getString("text"), mine.text)
        }
    }

    @Test fun readsAnOpenFoodFactsAnswer() {
        val rules = HalalRules(Content(rule.activity).halal)
        val found = readProduct(JSONObject("""{"status":1,"product":{"brands":"Milbona, Lidl","product_name_de":"Skyr","serving_quantity":"150",
            "nutriments":{"energy-kcal_100g":63,"proteins_100g":11,"fat_100g":0.2,"sugars_100g":4,"salt_100g":0.1},"ingredients_text_de":"Magermilch"}}"""), "4001724819905", rules)
        val p = (found as Lookup.Found).product
        assertEquals("Milbona Skyr", p.name); assertEquals(63.0, p.kcal, 0.0); assertEquals(150.0, p.grams, 0.0); assertEquals(0.2, p.nut.getDouble("fat"), 0.0)
        assertTrue(readProduct(JSONObject("""{"status":0}"""), "1", rules) is Lookup.Problem)
        assertTrue(readProduct(JSONObject("""{"status":1,"product":{"product_name":"X","nutriments":{}}}"""), "1", rules) is Lookup.Problem)
    }

    @Test fun loggingAPlannedMealAndTakingItBack() {
        val store = Store(rule.activity); val content = Content(rule.activity); val day = "2026-12-22"
        val lunch = content.meals(day, store).first { it.slot == "Lunch" }
        store.logPlanned(day, lunch)
        val saved = Store(rule.activity).foodOn(day).single()
        assertEquals("Lunch: ${lunch.title}".take(120), saved.getString("name"))
        assertEquals(lunch.kcal, saved.getInt("kcal")); assertEquals(lunch.nutrients()!!.getDouble("fat"), saved.getDouble("fat"), 0.0)
        assertTrue(store.planLogged(day, "Lunch")); assertEquals(1f, store.get(day, "rt:meal:Lunch")); assertTrue(isDone(store, day, "meal:Lunch"))
        store.unlogPlanned(day, "Lunch")
        assertEquals(0, store.foodOn(day).size); assertNull(store.get(day, "rt:meal:Lunch")); assertEquals(false, isDone(store, day, "meal:Lunch"))

        // a food of your own added as a meal ticks it too; deleting and undoing keep the tick in step
        val id = store.addFood(day, "Dinner: Biryani", 700.0, 35.0)
        assertTrue(isDone(store, day, "meal:Dinner"))
        val (at, gone) = store.removeFood(id)!!
        assertEquals(false, isDone(store, day, "meal:Dinner"))
        store.restoreFood(at, gone)
        assertTrue(isDone(store, day, "meal:Dinner"))
        assertEquals(1, store.repeatDay("2026-12-23").size); assertEquals(700, store.foodOn("2026-12-23").single().getInt("kcal"))
        assertEquals(0, store.recentFoods().size)                      // meals from the plan slots are not "recent foods"
    }

    @Test fun starterFoodsAndTheAccountsFoodAreKept() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        store.seedFoods(content.quickFoods)
        assertEquals(31, store.savedFoods.size); assertEquals(110, store.savedFoods.getValue("q-roti").getInt("kcal"))
        store.foodPut("q-roti", null); store.seedFoods(content.quickFoods)
        assertNull(store.savedFoods["q-roti"])                        // removed stays removed
        store.addFood("2026-12-20", "Mine", 100.0)
        val doc = JSONObject("""{"hprofile":{"sex":"male","age":33,"height":178,"rate":1,"shift|2026-11-23":"morning","shiftDays":"1,2"},
            "meals":[{"id":"mabc","day":"2026-12-21","at":"2026-12-21T12:00:00.000Z","name":"Lunch: Dal","kcal":400,"protein":20}],
            "foods":{"f1":{"name":"Web food","kcal":250}}}""")
        store.importCloud(doc); store.importCloud(doc)
        val again = Store(rule.activity)
        assertEquals(2, again.mealLog.size); assertTrue(again.planLogged("2026-12-21", "Lunch"))
        assertEquals("Web food", again.savedFoods.getValue("f1").getString("name"))
        assertEquals("male", again.hp().getString("sex")); assertEquals("morning", again.shiftForWeek("2026-11-23")); assertEquals(listOf(1, 2), again.shiftDays())
    }

    @Test fun foodScreens() {
        val store = Store(rule.activity); val content = Content(rule.activity); val day = todayKey()
        store.set(day, "weight", 112.7f); store.changeGoalWeight(85f); store.hpSet("sex" to "male", "age" to 33, "height" to 178, "rate" to 1)
        store.addFood(LocalDate.parse(day).minusDays(1).toString(), "Döner kebab", 650.0, 35.0)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.mainClock.advanceTimeBy(3000)
        rule.onNodeWithText("All nutrients").performScrollTo()
        shot("food-today-card")
        rule.onNodeWithText("Lunch").performScrollTo().performClick()
        assertTrue(store.planLogged(day, "Lunch"))
        rule.onNodeWithText("Today's food (1)").performScrollTo()
        shot("food-today-card-logged")

        rule.onNodeWithContentDescription("Add food").performScrollTo().performClick()
        shot("food-add")
        rule.onNodeWithText("Search foods and dishes: pizza, kulcha, dal…").performTextInput("chicken curry")
        rule.onNodeWithText("Chicken curry (1 bowl) · 300").performScrollTo().performClick()
        rule.onNodeWithContentDescription("More servings").performScrollTo().performClick()
        shot("food-add-pick")
        rule.onNodeWithText("Add to today").performScrollTo().performClick()
        assertEquals("1.5 × Chicken curry (1 bowl)", store.foodOn(day).last().getString("name"))
        assertEquals(450, store.foodOn(day).last().getInt("kcal"))
        shot("food-added-message")
        rule.mainClock.advanceTimeBy(8000)          // the message goes away by itself

        rule.onNodeWithContentDescription("Add food").performScrollTo().performClick()
        rule.onNodeWithText("Other food").performScrollTo().performClick()
        rule.onNodeWithText("Food").performScrollTo().performTextInput("Quark bowl")
        rule.onNode(hasText("Snack") and hasClickAction()).performScrollTo().performClick()
        rule.onNodeWithText("Calories (kcal)").performScrollTo().performTextInput("200")
        shot("food-add-other")
        rule.onAllNodesWithText("Add to today")[0].performScrollTo().performClick()
        assertEquals("Snack: Quark bowl", store.foodOn(day).last().getString("name"))
        assertTrue(store.savedFoods.values.any { it.optString("name") == "Quark bowl" })
        rule.mainClock.advanceTimeBy(8000)

        rule.onNodeWithText("All nutrients").performScrollTo().performClick()
        shot("food-nutrients")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Barcode").performScrollTo().performClick()
        shot("food-barcode")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("Today's food (3)").performScrollTo().performClick()
        shot("food-list")
        rule.onNodeWithContentDescription("Delete Snack: Quark bowl").performClick()
        assertEquals(2, store.foodOn(day).size)
        rule.onNodeWithContentDescription("Back").performClick()
        rule.mainClock.advanceTimeBy(8000)

        rule.onNodeWithText("Meal").performClick()
        shot("meal-food")
        rule.onNodeWithText("History").performScrollTo().performClick()
        shot("food-history")
        rule.onNodeWithContentDescription("Back").performClick()
        rule.onNodeWithText("More").performClick()
        rule.onNodeWithText("Profile & settings").performScrollTo().performClick()
        rule.onNodeWithText("Targets & body profile").performScrollTo().performClick()
        shot("food-targets")
    }
}
