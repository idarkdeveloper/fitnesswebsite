package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.blockedFor
import io.github.idarkdeveloper.mizan.data.breadKind
import io.github.idarkdeveloper.mizan.data.dislikes
import io.github.idarkdeveloper.mizan.data.clearGrocery
import io.github.idarkdeveloper.mizan.data.groceryList
import io.github.idarkdeveloper.mizan.data.groceryRecord
import io.github.idarkdeveloper.mizan.data.groceryStatus
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.saveGrocery
import io.github.idarkdeveloper.mizan.data.stillNeeds
import io.github.idarkdeveloper.mizan.data.subsFor
import io.github.idarkdeveloper.mizan.data.tickGrocery
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.ui.MealsScreen
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * The plan generator, grocery list, stand-ins and recipes against what the web app's own code computes
 * (src/test/resources/web-meal-parity.json, from tools/native-meal-fixtures.js), and the screens they show on.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MealParityTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val web by lazy { JSONObject(javaClass.classLoader!!.getResource("web-meal-parity.json")!!.readText()) }
    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }
    private fun JSONArray.objs() = (0 until length()).map { getJSONObject(it) }
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }

    @Test fun generatorMatchesTheWebApp() {
        val content = Content(rule.activity)
        val cases = web.getJSONArray("plans").objs()
        assertTrue(cases.size >= 6)
        for (c in cases) {
            val weeks = c.getJSONObject("weeks")
            assertTrue(weeks.length() >= 4)
            val dislikes = c.getString("dislikes").split(',').filter { it.isNotEmpty() }
            for (w in weeks.keys()) {
                val theirs = weeks.getJSONArray(w).let { days ->
                    (0 until days.length()).map { i ->
                        val day = days.getJSONArray(i)
                        (0 until day.length()).map { s ->
                            val slot = day.getJSONArray(s); val items = slot.getJSONArray(1)
                            slot.getString(0) to (0 until items.length()).map { k -> items.getJSONArray(k).let { it.getString(0) to it.getDouble(1) } }
                        }
                    }
                }
                assertEquals("$dislikes ${c.getString("bread")} $w", theirs, content.planner.weekPlan(w, dislikes, c.getString("bread")))
            }
        }
    }

    /** A store holding exactly this profile, log and grocery record (no seeded settings left over). */
    private fun storeFor(hp: JSONObject, log: JSONObject, records: JSONObject): Store {
        val store = Store(rule.activity)
        store.reset()
        var mine = obj("shiftSeeded" to 1, "dislikesSeeded" to 1, "breadSeeded" to 1, "teaSeeded" to 1, "rate" to 1)
        for (k in hp.keys()) if (k == "goalWeight") store.changeGoalWeight(hp.getDouble(k).toFloat()) else mine.put(k, hp.get(k))
        store.lifePut("hp", mine)
        for (k in log.keys()) store.set(k.substringBefore('|'), k.substringAfter('|'), log.getDouble(k).toFloat())
        for (k in records.keys()) store.groceryPut(k, records.get(k))
        return store
    }

    @Test fun groceryListAndStandInsMatchTheWebApp() {
        val content = Content(rule.activity)
        for (c in web.getJSONArray("grocery").objs()) {
            val store = storeFor(c.getJSONObject("hp"), c.getJSONObject("hlog"), c.getJSONObject("records"))
            for (w in c.getJSONArray("weeks").objs()) {
                val wk = w.getString("week"); val where = "${c.getString("label")} $wk"
                val subs = w.optJSONObject("subs")?.let { s -> s.keys().asSequence().associateWith { s.getString(it) } }
                assertEquals("$where stand-ins", subs, content.subsFor(store, wk))
                assertEquals("$where blocked", w.getJSONArray("blocked").strings(), content.blockedFor(store, wk))
                w.getJSONArray("needs").let { n -> (0..6).forEach { i -> assertEquals("$where day $i still needs", n.getJSONArray(i).strings(), content.stillNeeds(store, wk, content.meals(java.time.LocalDate.parse(wk).plusDays(i.toLong()).toString(), store))) } }
                val mine = content.groceryList(store, wk)
                assertEquals("$where top-ups", w.getBoolean("withTopUps"), mine.withTopUps)
                val sections = w.getJSONArray("sections").objs()
                assertEquals(where, sections.map { it.getString("name") }, mine.sections.map { it.first })
                sections.forEachIndexed { i, s ->
                    val rows = s.getJSONArray("items").objs()
                    assertEquals("$where ${s.getString("name")}", rows.map { it.getString("id") }, mine.sections[i].second.map { it.id })
                    rows.forEachIndexed { j, t ->
                        val m = mine.sections[i].second[j]; val at = "$where ${m.id}"
                        assertEquals(at, t.getString("name"), m.name)
                        assertEquals(at, t.getString("qty"), m.qty); assertEquals(at, t.getString("packs"), m.packs)
                        assertEquals(at, t.getDouble("need"), m.need, 0.001); assertEquals(at, t.getDouble("have"), m.have, 0.001)
                        assertEquals(at, t.getBoolean("covered"), m.covered)
                        assertEquals(at, t.getString("status"), content.groceryStatus(store, m.id, wk))
                    }
                }
                val days = w.getJSONArray("days")
                for (i in 0..6) {
                    val meals = content.meals(LocalDate.parse(wk).plusDays(i.toLong()).toString(), store)
                    val theirs = days.getJSONArray(i).objs()
                    assertEquals("$where day $i", theirs.size, meals.size)
                    theirs.forEachIndexed { j, t ->
                        val m = meals[j]; val at = "$where day $i ${m.slot}"
                        assertEquals(at, t.getString("slot"), m.slot); assertEquals(at, t.getString("text"), m.title)
                        assertEquals(at, t.getInt("kcal"), m.kcal); assertEquals(at, t.getInt("protein"), m.protein)
                        val nut = t.getJSONObject("nut"); for (k in nut.keys()) assertEquals("$at $k", nut.getDouble(k), m.nutrients()!!.getDouble(k), 0.001)
                    }
                }
            }
        }
    }

    @Test fun recipesMatchTheWebApp() {
        val content = Content(rule.activity)
        val owner = obj("dislikes" to "cabbage,tea", "bread" to "durum", "shift|2026-11-23" to "evening", "shiftDays" to "1,2,3,4,5")
        for (c in web.getJSONArray("recipeCases").objs()) {
            val store = storeFor(owner, JSONObject(), c.getJSONObject("records"))
            val subs = content.subsFor(store, "2026-12-21")
            for (t in c.getJSONArray("recipes").objs()) {
                val n = t.getInt("n"); val where = "${c.getString("label")} ${t.getString("id")} x$n"
                val r = content.recipe(t.getString("id"), n.toDouble(), subs)!!
                assertEquals(where, t.getString("name"), r.dish.name)
                val count = "%,d".format(java.util.Locale.US, r.dish.kcal * n)
                val serving = if (n > 1) "$n servings, ${r.dish.serving} each" else r.dish.serving
                assertEquals(where, t.getString("meta"), "$serving · $count kcal · ${r.dish.protein * n} g protein · about ${r.time} min")
                assertEquals(where, t.getString("swaps"), r.swaps.joinToString(", "))
                assertEquals(where, t.getJSONArray("lines").strings(), r.lines.map { "${it.amount} ${it.name}" + if (it.cut.isEmpty()) "" else ", ${it.cut}" })
                assertEquals(where, t.getJSONArray("steps").strings(), r.steps)
                assertEquals(where, t.getString("tip"), r.tip)
            }
        }
    }

    @Test fun groceryIsStoredInTheWebAppsShape() {
        val store = Store(rule.activity); store.reset()
        val wk = "2026-12-21"
        store.tickGrocery(wk, "eggs", true)
        store.saveGrocery(wk, "spinach", 0.5, "kale", 250.0)
        store.saveGrocery(wk, "chicken", null, "turkey", null)
        store.saveGrocery(wk, "carrot", null, "other", 300.0, "Methi", 49.0, 4.4)
        store.saveGrocery(wk, "rice", 1000.0, null, null)
        fun same(json: String, ing: String) = assertEquals(ing, io.github.idarkdeveloper.mizan.data.SyncCore.stable(JSONObject("{\"v\":$json}").get("v")), io.github.idarkdeveloper.mizan.data.SyncCore.stable(store.groceryRecord(wk, ing)))
        same("1", "eggs"); same("""{"b":0.5,"sub":"kale","sb":250}""", "spinach"); same("""{"b":0,"sub":"turkey"}""", "chicken")
        same("""{"b":0,"sub":"other","cn":"Methi","ck":49,"cp":4.4,"sb":300}""", "carrot"); same("""{"b":1000}""", "rice")
        assertNotNull(Store(rule.activity).groceryRecord(wk, "eggs"))      // kept after a restart
        store.saveGrocery(wk, "rice", null, null, null)
        assertNull(store.groceryRecord(wk, "rice"))
        store.clearGrocery(wk)
        assertEquals(0, store.grocery.length())
    }

    @Test fun oldTicksMoveToTheWebShape() {
        val first = Store(rule.activity); first.reset()
        first.lifePut("gro:2026-12-21", obj("eggs" to true, "rice" to true))
        val store = Store(rule.activity)
        assertEquals(1, store.groceryRecord("2026-12-21", "eggs"))
        assertEquals(1, store.groceryRecord("2026-12-21", "rice"))
        assertNull(store.life("gro:2026-12-21"))
    }

    @Test fun accountGroceryNeverUndoesWhatYouChangedHere() {
        val store = Store(rule.activity); store.reset()
        fun account(json: String) { store.importCloud(JSONObject("{\"grocery\":$json}")) }
        account("""{"2026-12-21|eggs":1,"2026-12-21|rice":{"b":1000}}""")
        store.tickGrocery("2026-12-21", "eggs", false); store.saveGrocery("2026-12-21", "rice", 500.0, null, null)
        account("""{"2026-12-21|eggs":1,"2026-12-21|rice":{"b":1000}}""")         // unchanged there: yours stay
        assertNull(store.groceryRecord("2026-12-21", "eggs"))
        assertEquals(500, (store.groceryRecord("2026-12-21", "rice") as JSONObject).getInt("b"))
        account("""{"2026-12-21|rice":{"b":2000},"2026-12-21|dal":1}""")          // changed there: theirs come in
        assertEquals(2000, (store.groceryRecord("2026-12-21", "rice") as JSONObject).getInt("b"))
        assertEquals(1, store.groceryRecord("2026-12-21", "dal"))
        account("""{"2026-12-21|rice":{"b":2000}}""")                                // removed there
        assertNull(store.groceryRecord("2026-12-21", "dal"))
    }

    @Test fun dislikesAndBreadChangeThePlan() {
        val store = Store(rule.activity).asSample(); val content = Content(rule.activity)
        rule.setContent { MizanTheme { MealsScreen(store, content) } }
        rule.onNodeWithText("Foods you don't eat").performScrollTo().performClick()
        shot("parity-dislikes")
        rule.onNodeWithText("Chicken breast, halal").performScrollTo().performClick()
        rule.onNodeWithText("Home-made roti").performScrollTo().performClick()
        assertEquals("cabbage,tea,chicken", store.hp().optString("dislikes"))
        assertEquals("roti", store.hp().optString("bread"))
        val monday = content.mondayOf(todayKey())
        val eaten = (0..6).flatMap { content.meals(LocalDate.parse(monday).plusDays(it.toLong()).toString(), store) }.flatMap { m -> m.dishes.map { it.first } }
        assertTrue(eaten.none { "chicken" in it.ing || it.id == "durum" })
        rule.onNodeWithContentDescription("Back").performClick()
        shot("parity-week-after-dislikes")
    }

    /** A dish ruled out goes from every week, and only the meals that had it change. */
    @Test fun aDishYouDoNotWant() {
        val store = Store(rule.activity).asSample(); val content = Content(rule.activity)
        fun week(w: String) = content.planner.weekPlan(w, store.dislikes(), store.breadKind()).flatMap { d -> d.map { it.second } }
        val weeks = generateSequence(LocalDate.parse("2026-11-30")) { it.plusDays(7) }.takeWhile { it.year < 2028 }.map { it.toString() }.toList()
        val before = weeks.map(::week)
        assertTrue(before.any { w -> w.any { m -> m.any { it.first == "lemonrice" } } })
        rule.setContent { MizanTheme { MealsScreen(store, content) } }
        rule.onNodeWithText("Foods you don't eat").performScrollTo().performClick()
        rule.onNodeWithText("Dishes").performClick()
        rule.onNodeWithText("Lemon rice with peanuts").performScrollTo().performClick()
        rule.onNodeWithText("Not for me: Lemon rice with peanuts").assertExists(); shot("parity-dislikes-dish")
        assertEquals("cabbage,tea,dish:lemonrice", store.hp().optString("dislikes"))
        weeks.forEachIndexed { k, w -> week(w).forEachIndexed { i, m ->
            assertTrue(w, m.none { it.first == "lemonrice" })
            if (before[k][i].none { it.first == "lemonrice" }) assertEquals("$w $i", before[k][i], m)
        } }
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick(); rule.onNodeWithText("Left out", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Lemon rice with peanuts", substring = true).assertExists()       // named on the row of the Meal page
        val groups = web.getJSONArray("dishGroups")
        assertEquals((0 until groups.length()).map { i -> groups.getJSONArray(i).let { it.getString(0) to it.getJSONArray(1).strings() } }, content.planner.dishGroups { content.dishes.getValue(it).name })
    }

    @Test fun typeAFoodToLeaveItOut() {
        val store = Store(rule.activity).asSample(); val content = Content(rule.activity)
        rule.setContent { MizanTheme { MealsScreen(store, content) } }
        rule.onNodeWithText("Foods you don't eat").performScrollTo().performClick()
        fun type(s: String) = rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performTextReplacement(s)
        type("lemon"); rule.onNodeWithText("Lemons").assertExists(); shot("parity-dislikes-search")
        rule.onNodeWithText("Lemon rice with peanuts").performClick()
        assertEquals("cabbage,tea,dish:lemonrice", store.hp().optString("dislikes"))
        rule.onNodeWithContentDescription("Bring back Lemon rice with peanuts").assertExists(); shot("parity-dislikes-left-out")
        type("olives"); rule.onNodeWithText("Nothing in your meal plan has “olives”", substring = true).assertExists()
        type("onion"); rule.onNodeWithText("Onions: in almost every meal", substring = true).assertExists()
        type("peanuts"); rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performImeAction()      // two matches: Done only closes the keyboard
        assertEquals("cabbage,tea,dish:lemonrice", store.hp().optString("dislikes"))
        type("cashew"); type("okra"); type("bhindi masala"); rule.onNode(androidx.compose.ui.test.hasSetTextAction()).performImeAction()
        assertEquals("cabbage,tea,dish:lemonrice,dish:bhindi", store.hp().optString("dislikes"))
        for (i in 0 until web.getJSONArray("finds").length()) web.getJSONArray("finds").getJSONArray(i).let { assertEquals(it.getString(0), it.getJSONArray(1).strings(), content.planner.findLeaveOut(it.getString(0)).map { x -> x.id }) }
        for (i in 0 until web.getJSONArray("stuck").length()) web.getJSONArray("stuck").getJSONArray(i).let { assertEquals(it.getJSONArray(1).strings(), content.planner.nothingLeft(it.getJSONArray(0).strings(), "roti")) }
    }

    @Test fun groceryScreens() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        val wk = content.mondayOf(todayKey()); val last = LocalDate.parse(wk).minusDays(7).toString()
        store.saveGrocery(last, "rice", 3000.0, null, null)
        store.saveGrocery(wk, "cauliflower", 0.0, null, null)
        store.saveGrocery(wk, "spinach", 0.0, "kale", 400.0)
        val eggs = content.groceryList(store, wk).items.first { it.id == "eggs" }
        rule.setContent { MizanTheme { MealsScreen(store, content) } }
        shot("parity-week-swapped")
        rule.onNodeWithText("Grocery ·", substring = true).performScrollTo().performClick()
        if (LocalDate.parse(todayKey()).dayOfWeek.value >= 5) rule.onNodeWithText("This week").performClick()
        shot("parity-grocery")
        rule.onNodeWithContentDescription("Bought ${eggs.name}").performScrollTo().performClick()
        assertEquals(1, store.groceryRecord(wk, "eggs"))
        shot("parity-grocery-ticked")
        rule.onNodeWithText(eggs.name).performClick()
        shot("parity-item")
        rule.onNodeWithText("Other…").performScrollTo().performClick()
        shot("parity-item-other")
        rule.onNodeWithText("Paneer").performScrollTo().performClick()
        rule.onNodeWithText("Save").performScrollTo().performClick()
        assertEquals("paneer", (store.groceryRecord(wk, "eggs") as JSONObject).getString("sub"))
        rule.mainClock.advanceTimeBy(5200)
        shot("parity-grocery-saved")
    }

    @Test fun swappedRecipeScreen() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        val wk = content.mondayOf(todayKey())
        store.saveGrocery(wk, "chicken", 0.0, "turkey", null)
        val (day, dish) = (0..6).firstNotNullOf { i ->
            content.meals(LocalDate.parse(wk).plusDays(i.toLong()).toString(), store).flatMap { it.dishes }.firstOrNull { "turkey" in it.first.ing && "chicken" in content.dishes.getValue(it.first.id).ing }?.let { i to it }
        }
        rule.setContent { MizanTheme { MealsScreen(store, content) } }
        rule.onNodeWithContentDescription(java.time.DayOfWeek.of(day + 1).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK) + ",", substring = true).performScrollTo().performClick()
        rule.onAllNodesWithText(io.github.idarkdeveloper.mizan.data.qtyName(dish.second, dish.first.name))[0].performScrollTo().performClick()
        rule.onNodeWithText("from what you bought", substring = true).assertExists()
        shot("parity-recipe-swapped")
    }
}
