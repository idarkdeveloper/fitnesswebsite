package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.SyncCore
import io.github.idarkdeveloper.mizan.data.addProduct
import io.github.idarkdeveloper.mizan.data.careSet
import io.github.idarkdeveloper.mizan.data.dayTimeline
import io.github.idarkdeveloper.mizan.data.dmBought
import io.github.idarkdeveloper.mizan.data.dmList
import io.github.idarkdeveloper.mizan.data.dmText
import io.github.idarkdeveloper.mizan.data.isLow
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.onDmByHand
import io.github.idarkdeveloper.mizan.data.parseWeather
import io.github.idarkdeveloper.mizan.data.setPrayer
import io.github.idarkdeveloper.mizan.data.stockAdjust
import io.github.idarkdeveloper.mizan.data.stockEmpty
import io.github.idarkdeveloper.mizan.data.stockQty
import io.github.idarkdeveloper.mizan.data.stockRefill
import io.github.idarkdeveloper.mizan.data.stockRemove
import io.github.idarkdeveloper.mizan.data.str
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.usesLeft
import io.github.idarkdeveloper.mizan.data.walkWeather
import io.github.idarkdeveloper.mizan.data.weatherLoad
import io.github.idarkdeveloper.mizan.data.weatherNow
import io.github.idarkdeveloper.mizan.data.wmoText
import io.github.idarkdeveloper.mizan.ui.CareScreen
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.RoutineScreen
import io.github.idarkdeveloper.mizan.ui.ToastHost
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Care products, the dm list and the weather against what the web app's own code does
 * (web-care.json, written by tools/native-care-fixtures.js), and pictures of the Care screens.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class CareParityTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }
    private fun resource(name: String) = javaClass.classLoader!!.getResource(name)!!.readText()
    private val web by lazy { JSONObject(resource("web-care.json")) }

    @Test fun stockFollowsTheWebApp() {
        val store = Store(rule.activity).apply { reset() }
        val care = Content(rule.activity).care(store)
        val day = web.getString("day")
        val steps = web.getJSONArray("steps")
        for (i in 0 until steps.length()) {
            val s = steps.getJSONObject(i); val op = s.getString("op"); val args = s.getJSONArray("args")
            val id = args.optString(0)
            var toasts = emptyList<String>()
            when (op) {
                "add" -> store.addProduct(care.products.getValue(id))
                "addAll" -> care.products.values.forEach { store.addProduct(it) }
                "tick" -> {
                    val r = care.routine(id)!!
                    val low = store.careSet(day, r, if (args.getString(1) == "full") r.full else args.getInt(1)).low
                    if (low.isNotEmpty()) toasts = listOf("Running low: ${low.joinToString(", ")}")
                }
                "custom" -> store.stockPut(id, args.getJSONObject(1))
                "stock-adj" -> store.stockAdjust(id, args.getString(1).toDouble())
                "stock-refill" -> store.stockRefill(id)
                "stock-empty" -> store.stockEmpty(id)
                "stock-remove" -> store.stockRemove(id)
                "dm-toggle" -> store.careshopPut(id, !store.onDmByHand(id))
                "dm-bought" -> toasts = listOf("${store.dmBought(id, care.products)}: full pack")
                else -> error(op)
            }
            val where = "step $i $op $id"
            assertEquals(where, SyncCore.stable(s.getJSONObject("stock")), SyncCore.stable(store.stock))
            assertEquals(where, SyncCore.stable(s.getJSONObject("careshop")), SyncCore.stable(store.careshop))
            val dm = s.getJSONArray("dm")
            assertEquals(where, (0 until dm.length()).map { dm.getJSONObject(it).let { d -> "${d.getString("k")} ${d.getBoolean("low")} ${d.getBoolean("manual")}" } },
                store.dmList(care.products).map { "${it.id} ${it.low} ${it.byHand}" })
            assertEquals(where, s.getString("copied"), store.dmText(care.products))
            val expected = s.getJSONArray("toasts")
            assertEquals(where, (0 until expected.length()).map { expected.getString(it) }, toasts)
        }
        // It is still there after a restart.
        assertEquals(SyncCore.stable(store.stock), SyncCore.stable(Store(rule.activity).stock))
    }

    @Test fun amountsAndTheLowRuleMatchTheWebApp() {
        val qty = web.getJSONArray("qty")
        for (i in 0 until qty.length()) qty.getJSONArray(i).let { assertEquals(it.getString(1), stockQty(it.getDouble(0), "ml")) }
        val low = web.getJSONArray("low")
        for (i in 0 until low.length()) low.getJSONObject(i).let {
            assertEquals(it.toString(), if (it.isNull("uses")) null else it.getInt("uses"), usesLeft(it))
            assertEquals(it.toString(), it.getBoolean("low"), isLow(it))
        }
    }

    @Test fun theAccountsStockIsImported() {
        val store = Store(rule.activity).apply { reset() }
        store.stockPut("mine", obj("pid" to "mine", "name" to "Kept", "size" to 10, "unit" to "ml", "perUse" to 1, "kind" to "skin", "left" to 4))
        store.importCloud(JSONObject("""{"stock":{"niacinamide":{"pid":"niacinamide","name":"Balea Serum Niacinamide","brand":"Balea","size":30,"unit":"ml","perUse":0.2,"kind":"skin","left":12.4}},"careshop":{"niacinamide":1}}"""))
        assertEquals(setOf("mine", "niacinamide"), store.stock.keys().asSequence().toSet())
        assertEquals(12.4, store.stock.getJSONObject("niacinamide").getDouble("left"), 1e-9)
        assertTrue(store.onDmByHand("niacinamide"))
        assertTrue(store.removedPaths.none { it.startsWith("stock.") || it.startsWith("careshop.") })
        store.reset()
        assertEquals(0, store.stock.length() + store.careshop.length())
    }

    /** The saved sample answer, as if it had just arrived. */
    private fun Store.sampleWeather(at: Long = System.currentTimeMillis()) = changeWeather(parseWeather(resource("weather-sample.json"), "52.52,13.41", at))

    @Test fun weatherSentencesMatchTheWebApp() {
        val store = Store(rule.activity).apply { reset() }
        assertEquals("", store.weatherNow()); assertEquals("", store.walkWeather("2026-12-22", 600))
        store.sampleWeather()
        assertEquals(web.getString("now"), store.weatherNow())
        val walks = web.getJSONArray("walks")
        for (i in 0 until walks.length()) walks.getJSONObject(i).let { assertEquals(it.toString(), it.getString("text"), store.walkWeather(it.getString("day"), it.getInt("min"))) }
        val codes = web.getJSONArray("codes")
        for (i in 0 until codes.length()) assertEquals("code $i", codes.getString(i), wmoText(i))
        // Too old: nothing is said.
        store.sampleWeather(System.currentTimeMillis() - 3 * 3600_000L)
        assertEquals("", store.weatherNow()); assertTrue(store.walkWeather("2026-12-22", 600).isNotEmpty())
        store.sampleWeather(System.currentTimeMillis() - 7 * 3600_000L)
        assertEquals("", store.walkWeather("2026-12-22", 600))
    }

    @Test fun weatherIsFetchedForThePrayerPlaceAndFailsQuietly() = runBlocking {
        val store = Store(rule.activity).apply { reset() }
        val asked = mutableListOf<String>()
        val answer = { url: String -> asked += url; resource("weather-sample.json") }
        store.weatherLoad(1_000_000L, answer)
        assertEquals(0, asked.size)                                       // no place, no request
        store.setPrayer("lat" to 52.5200, "lon" to 13.405, "place" to "Berlin")
        store.weatherLoad(1_000_000L) { asked += it; null }               // offline
        assertNull(store.weatherCache)
        store.weatherLoad(1_000_000L) { asked += it; "<html>not json</html>" }
        assertNull(store.weatherCache)
        store.weatherLoad(1_000_000L, answer)
        assertEquals("52.52,13.41", store.weatherCache!!.str("where"))
        assertTrue(asked.last(), asked.last().startsWith("https://api.open-meteo.com/v1/forecast?latitude=52.52&longitude=13.41&current=temperature_2m,weather_code&hourly="))
        val n = asked.size
        store.weatherLoad(1_000_000L + 29 * 60_000L, answer)
        assertEquals(n, asked.size)                                       // still fresh
        store.weatherLoad(1_000_000L + 31 * 60_000L, answer)
        assertEquals(n + 1, asked.size)
    }

    @Test fun routineShowsTheWeather() {
        val store = Store(rule.activity).apply { reset() }
        val content = Content(rule.activity)
        store.setPrayer("lat" to 52.52, "lon" to 13.405, "place" to "Berlin", "on" to false)
        // The sample's hours are moved to today, so the walk has a forecast whatever day the test runs on.
        val today = todayKey(); val tomorrow = java.time.LocalDate.parse(today).plusDays(1).toString()
        val body = resource("weather-sample.json").replace("2026-12-23T", "${tomorrow}X").replace("2026-12-22T", "${today}T").replace("${tomorrow}X", "${tomorrow}T")
        store.changeWeather(parseWeather(body, "52.52,13.41", System.currentTimeMillis()))
        val walk = dayTimeline(store, content, today).first { it.key == "walk" }
        assertTrue(walk.sub, walk.sub.contains(" Outside at "))
        rule.setContent { MizanTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(io.github.idarkdeveloper.mizan.ui.Garden.Bg)) { RoutineScreen(store, content) } } }
        rule.onNodeWithText("· outside 4°, cloudy", substring = true).assertExists()
        shot("routine-weather")
        rule.onNodeWithText("Outside at ", substring = true).performScrollTo()
        shot("routine-weather-walk")
    }

    @Test fun careScreens() {
        val store = Store(rule.activity).apply { reset() }
        val content = Content(rule.activity); val care = content.care(store)
        val day = todayKey()
        rule.setContent {
            MizanTheme { androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.background(io.github.idarkdeveloper.mizan.ui.Garden.Bg)) { CareScreen(store, content); ToastHost(androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) } }
        }
        shot("care-skin")
        rule.onNodeWithText("Home").performClick()
        shot("care-home")

        rule.onNodeWithText("Products").performClick()
        shot("care-products-empty")
        rule.onNodeWithText("Add all ${care.products.size} from your dm orders").performClick()
        assertEquals(care.products.size, store.stock.length())
        rule.mainClock.advanceTimeBy(5200)

        // A routine opens with its steps and note; Done ticks it and takes its products off the packs
        rule.onNodeWithText("Skin").performClick()
        val r = care.ofKind("skin").first { it.note.isNotEmpty() && it.uses.isNotEmpty() }
        rule.onNodeWithText(r.title).performScrollTo().performClick()
        shot("care-routine")
        val used = care.products.getValue(r.uses.first())
        rule.onNodeWithText("Done").performScrollTo().performClick()
        assertEquals(1f, store.get(day, "care:${r.id}"))
        assertEquals(used.size - used.perUse, store.stock.getJSONObject(used.id).getDouble("left"), 1e-9)
        rule.mainClock.advanceTimeBy(5200)

        // Teeth whitening is nearly used up: it is on the dm list and under "Running low"
        store.stockAdjust("perl-strips", -3.0)
        rule.onNodeWithText("Products").performScrollTo().performClick()
        shot("care-products")
        rule.onNodeWithContentDescription("Bought Perlweiss Whitening Strips Intensiv Kur: refill to a full pack").assertExists()
        rule.onAllNodesWithContentDescription("Perlweiss Whitening Strips Intensiv Kur: 1 pcs left, about 1 uses, running low. Edit")[0].performScrollTo().performClick()
        shot("care-product")
        rule.onNodeWithText("New pack (full again)").performScrollTo().performClick()
        assertEquals(4.0, store.stock.getJSONObject("perl-strips").getDouble("left"), 0.0)
        rule.mainClock.advanceTimeBy(5200)

        // Your own product
        rule.onNodeWithText("+ Add product").performScrollTo().performClick()
        shot("care-add")
        rule.onNodeWithText("Name").performScrollTo().performTextInput("Nivea Men Shaving Gel")
        rule.onNodeWithText("Pack size").performScrollTo().performTextInput("200")
        rule.onNodeWithText("Add product").performScrollTo().performClick()
        val own = store.stock.keys().asSequence().first { it.startsWith("c-") }
        assertEquals("Nivea Men Shaving Gel", store.stock.getJSONObject(own).str("name"))
        assertEquals(200, store.stock.getJSONObject(own).getInt("left"))
    }
}
