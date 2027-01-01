package io.github.idarkdeveloper.mizan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.media.ExifInterface
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.sunTimes
import io.github.idarkdeveloper.mizan.data.skyAt
import io.github.idarkdeveloper.mizan.data.moonAt
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Draft
import io.github.idarkdeveloper.mizan.data.DraftEntry
import io.github.idarkdeveloper.mizan.data.Photos
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.hp
import io.github.idarkdeveloper.mizan.data.Workout
import io.github.idarkdeveloper.mizan.data.WorkoutEntry
import io.github.idarkdeveloper.mizan.data.addDays
import io.github.idarkdeveloper.mizan.data.addWorkout
import io.github.idarkdeveloper.mizan.data.beats
import io.github.idarkdeveloper.mizan.data.bestSet
import io.github.idarkdeveloper.mizan.data.est1
import io.github.idarkdeveloper.mizan.data.mondayOfDay
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.objects
import io.github.idarkdeveloper.mizan.data.records
import io.github.idarkdeveloper.mizan.data.recordsPage
import io.github.idarkdeveloper.mizan.data.reportReady
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.volume
import io.github.idarkdeveloper.mizan.data.weekData
import io.github.idarkdeveloper.mizan.data.weekFocus
import io.github.idarkdeveloper.mizan.data.WeekGoals
import io.github.idarkdeveloper.mizan.data.weekReport
import io.github.idarkdeveloper.mizan.data.workouts
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.GardenHero
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.PhotosScreen
import io.github.idarkdeveloper.mizan.ui.RecordsScreen
import io.github.idarkdeveloper.mizan.ui.ReportBanner
import io.github.idarkdeveloper.mizan.ui.Toasts
import io.github.idarkdeveloper.mizan.ui.WeekReportScreen
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * The weekly report, strength records and progress photos. The first two against what the web app's plus.js itself
 * produces (src/test/resources/web-plus.json, from tools/native-plus-fixtures.js, pinned to Europe/Berlin).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class PlusTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val web by lazy { JSONObject(javaClass.classLoader!!.getResource("web-plus.json")!!.readText()) }
    private val zoneBefore = TimeZone.getDefault()
    @Before fun berlin() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
    @After fun back() { TimeZone.setDefault(zoneBefore); Toasts.clear() }

    private val store by lazy { Store(rule.activity).also { it.reset() } }
    private val content by lazy { Content(rule.activity) }
    private val training by lazy { content.training(store) }

    private fun show(screen: @Composable () -> Unit) = rule.setContent { MizanTheme { androidx.compose.material3.Surface(color = Garden.Bg) { screen() } } }
    private fun shot(name: String) { rule.mainClock.advanceTimeBy(700); rule.onRoot().captureRoboImage("build/outputs/roborazzi/plus-$name.png") }
    private fun JSONObject.numberOrNull(k: String): Double? = if (isNull(k)) null else getDouble(k)
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }
    private fun same(what: String, web: Double?, mine: Double?) {
        if (web == null || mine == null) assertEquals(what, web, mine) else assertEquals(what, web, mine, 1e-9)
    }

    /* ---------- Weekly report ---------- */

    private fun load(c: JSONObject) {
        store.reset()
        val g = c.getJSONObject("goals")
        store.changeGoals(water = g.getInt("waterGoal").toFloat(), steps = g.getInt("stepGoal").toFloat(), sleep = g.getInt("sleepGoal").toFloat())
        val days = c.getJSONArray("trainingDays")
        store.lifePut("tr", obj("routineId" to "dumbbell-full", "trainingDays" to JSONArray((0 until days.length()).map { days.getInt(it).let { d -> if (d == 0) 7 else d } })))
        val log = c.getJSONObject("log")
        for (k in log.keys()) store.set(k.substringBefore('|'), k.substringAfter('|'), log.getDouble(k).toFloat())
        val life = c.getJSONObject("life")
        for (k in life.keys()) store.lifePut(k, life.getJSONObject(k))
        store.changeMealLog(c.getJSONArray("food").objects())
        c.getJSONArray("workouts").objects().forEach { store.addWorkout(Workout.from(it)!!) }
    }

    @Test fun weeklyReportsMatchTheWebApp() {
        val cases = web.getJSONArray("reports")
        assertTrue(cases.length() >= 6)
        for (c in cases.objects()) {
            val name = c.getString("name"); val today = c.getString("today"); val off = c.getInt("off")
            load(c)
            val planned = { d: String -> training.session(d).isNotEmpty() }
            val w = c.getJSONObject("week")
            val mine = weekData(store, addDays(mondayOfDay(today), off * 7L), today, planned)
            assertEquals("$name mon", w.getString("mon"), mine.mon)
            assertEquals("$name n", w.getInt("n"), mine.n)
            assertEquals("$name over", w.getBoolean("over"), mine.over)
            listOf("weight" to mine.weight, "steps" to mine.steps, "sleep" to mine.sleep, "water" to mine.water, "kcal" to mine.kcal, "protein" to mine.protein, "mood" to mine.mood)
                .forEach { (k, v) -> same("$name $k", w.numberOrNull(k), v) }
            val logged = w.getJSONObject("logged")
            for (k in logged.keys()) assertEquals("$name logged $k", logged.getInt(k), mine.logged[k])
            val bars = w.getJSONObject("bars")
            for (k in bars.keys()) bars.getJSONArray(k).let { a -> (0 until 7).forEach { same("$name bar $k $it", if (a.isNull(it)) null else a.getDouble(it), mine.bars.getValue(k)[it]) } }
            assertEquals("$name habits", w.getJSONArray("habits").objects().map { it.getString("name") to it.getInt("n") }, mine.habits.map { it.name to it.n })
            assertEquals("$name trained", w.getInt("trained"), mine.trained)
            assertEquals("$name planned", w.getInt("planned"), mine.planned)
            assertEquals("$name fasts", w.getInt("fasts"), mine.fasts)
            assertEquals("$name prayers", w.getInt("prayers"), mine.prayers)
            val goals = WeekGoals(store.stepGoal.toDouble(), store.sleepGoal.toDouble(), store.waterGoal.toDouble())
            assertEquals("$name focus", if (w.isNull("focus")) null else w.getString("focus"), weekFocus(mine, goals))
            assertEquals("$name banner", c.getBoolean("banner"), reportReady(store, today, planned))

            val page = c.getJSONObject("page")
            val r = weekReport(store, today, off, planned)
            assertEquals(name, listOf("heading", "range", "rangeNote", "focusTitle", "focusText").map(page::getString), listOf(r.heading, r.range, r.rangeNote, r.focusTitle, r.focusText))
            assertEquals(
                "$name cards",
                page.getJSONArray("cards").objects().joinToString("\n") { "${it.getString("title")} | ${it.getString("big")} | ${it.getString("sub")} | ${it.getString("spoken")}" },
                r.cards.joinToString("\n") { "${it.title} | ${it.big} | ${it.sub} | ${it.bars?.spoken.orEmpty()}" },
            )
        }
    }

    /* ---------- Strength records ---------- */

    @Test fun recordsMatchTheWebApp() {
        web.getJSONArray("est1").objects().forEach { same("est1 ${it}", it.numberOrNull("v"), est1(it.getDouble("kg"), it.getInt("reps"))) }
        val zone = ZoneId.of(web.getString("zone"))
        for (c in web.getJSONArray("records").objects()) {
            val name = c.getString("name"); val today = c.getString("today")
            val list = c.getJSONArray("workouts").objects().map { Workout.from(it)!! }
            val r = records(list, training::find)
            assertEquals("$name news", c.getJSONArray("news").objects().map { "${it.getString("progId")} ${it.getInt("v")} ${it.getInt("was")} ${Instant.parse(it.getString("at"))}" },
                r.news.map { "${it.step.id} ${it.v} ${it.was} ${it.at}" })
            val best = c.getJSONArray("best").objects()
            assertEquals("$name exercises", best.map { it.getString("cat") to it.getString("top") }, r.best.map { it.ladder.id to it.top.id })
            best.forEachIndexed { i, b ->
                val by = b.getJSONObject("by")
                assertEquals("$name by ${b.getString("cat")}", by.keys().asSequence().associateWith(by::getInt), r.best[i].by.mapValues { it.value.v })
                same("$name est ${b.getString("cat")}", b.numberOrNull("est"), r.best[i].est?.kg)
            }
            val vol = volume(list, training::find, today, zone = zone)
            c.getJSONArray("volume").objects().forEachIndexed { i, v -> assertEquals("$name week", v.getString("mon"), vol[i].mon); same("$name kg ${vol[i].mon}", v.getDouble("kg"), vol[i].kg) }
            for (s in c.getJSONArray("sets").objects()) {
                val id = s.getString("id")
                assertEquals("$name best $id", if (s.isNull("best")) null else s.getInt("best"), bestSet(list, id))
                s.getJSONArray("beats").let { a -> (0 until a.length()).forEach { i -> val p = a.getJSONArray(i); assertEquals("$name beats $id ${p.getInt(0)}", if (p.isNull(1)) null else p.getInt(1), beats(list, id, p.getInt(0))) } }
            }
            val page = c.getJSONObject("page"); val mine = recordsPage(list, training::find, today, zone)
            assertEquals("$name empty", page.getBoolean("empty"), mine.empty)
            assertEquals("$name latest", page.getJSONArray("news").objects().map { listOf(it.getString("name"), it.getString("sub"), it.getString("big")) }, mine.news.map { listOf(it.name, it.sub, it.big) })
            val moved = page.optJSONObject("moved")
            assertEquals("$name moved", moved?.let { listOf(it.getString("title"), it.getString("big"), it.getString("sub"), it.getString("spoken")) }, mine.moved?.let { listOf(it.title, it.big, it.sub, it.spoken) })
            listOf("dumbbells" to mine.dumbbells, "bodyweight" to mine.bodyweight).forEach { (key, lines) ->
                assertEquals("$name $key", page.getJSONArray(key).objects().map { listOf("progId", "name", "sub", "big", "max").map(it::getString) },
                    lines.map { listOf(it.progId, it.name, it.sub, it.big, it.max.orEmpty()) })
            }
        }
    }

    /* ---------- A sample history, "today" being the real today ---------- */

    private var ids = 0
    private fun train(daysAgo: Long, vararg sets: Pair<String, List<Int>>) = store.addWorkout(
        Workout("t${ids++}", LocalDate.parse(todayKey()).minusDays(daysAgo).atTime(18, 0).atZone(ZoneId.systemDefault()).toInstant(), "Full body", sets.map { WorkoutEntry(it.first, 1, it.second, false) }),
    )
    private fun history() {
        train(36, "db-bench-5" to listOf(8, 8, 8), "wall-pushups" to listOf(10, 10))
        train(21, "db-bench-7-5" to listOf(8, 8), "db-row-5" to listOf(10, 10))
        train(9, "db-bench-7-5" to listOf(10, 9), "wall-pushups" to listOf(14, 12))
        train(2, "db-bench-10" to listOf(8, 8), "db-row-5" to listOf(12, 12), "wheel-bridges" to listOf(30))
    }

    @Test fun recordsScreen() {
        history()
        var opened = ""
        show { RecordsScreen(training, { opened = it }, { }) { } }
        rule.onNodeWithText("Latest records").assertExists()
        shot("records")
        rule.onNodeWithText("Dumbbell Bench Press").performScrollTo().performClick()
        assertEquals("db-bench-10", opened)
        rule.onNodeWithText("\"Max\" is an estimate", substring = true).performScrollTo()
        shot("records-end")
    }

    /** The same cases as tools/test-plus.js. */
    @Test fun theSkyFollowsTheSunAndTheMoon() {
        fun at(now: Int) = skyAt(now, 480, 1000).let { s -> listOf(s.dark, s.sun, s.moon).map { v -> v?.let { Math.round(it * 100) / 100.0 } } }
        assertEquals(listOf(0.0, 0.0, null), at(480)); assertEquals(listOf(0.0, 0.5, null), at(740)); assertEquals(listOf(0.0, 1.0, null), at(1000))
        assertEquals(listOf(0.5, 1.5, 0.03), at(1030)); assertEquals(listOf(1.0, null, 0.5), at(20)); assertEquals(listOf(0.5, -0.5, 0.97), at(450))
        assertEquals(listOf("Full moon 100", "Waning crescent 30", "New moon 0", "First quarter 50", "Waxing gibbous 90", "Full moon 100"),
            listOf("2026-12-24T01:28", "2027-01-01T20:00", "2027-01-07T20:24", "2027-01-15T20:34", "2027-01-19T20:00", "2027-01-22T12:17").map { t ->
                moonAt(java.time.Instant.parse("$t:00Z").toEpochMilli()).let { "${it.name} ${Math.round(it.lit * 100)}" } })
        val berlin = java.time.ZoneId.of("Europe/Berlin"); val day = java.time.LocalDate.of(2027, 1, 1); val prayer = Content(rule.activity).prayer
        val a = prayer.sunTimes(day, org.json.JSONObject("""{"lat":52.52,"lon":13.405}"""), berlin); val b = prayer.sunTimes(day, null, berlin)
        assertEquals(497 to 963, a); assertTrue(Math.abs(a.first - b.first) < 30 && Math.abs(a.second - b.second) < 30)
    }

    @Test fun gardenSkies() {
        val zone = java.time.ZoneId.of("Europe/Berlin")
        var t by androidx.compose.runtime.mutableStateOf("2027-01-22T08:45")
        show { androidx.compose.runtime.key(t) { GardenHero("Sam", listOf("Workout", "Food", "Water", "Steps", "Sleep", "Care").map { it to 0.5f }, 3, { }, { }, "Outside 3.8°, 99% humidity", { }, 500 to 1010) { java.time.LocalDateTime.parse(t).atZone(zone) } } }
        rule.mainClock.advanceTimeBy(2500); shot("sky-sunrise")
        for ((name, at) in listOf("midday" to "2027-01-22T12:50", "sunset" to "2027-01-22T16:45", "full-moon" to "2027-01-23T00:50", "waxing" to "2027-01-13T22:00", "waning" to "2027-01-31T04:00")) {
            t = at; rule.mainClock.advanceTimeBy(2500); shot("sky-$name")
        }
        rule.onNode(androidx.compose.ui.test.hasContentDescription("In the sky: waning crescent", substring = true)).assertExists()
    }

    @Test fun gardenWithManyPlantsKeepsEveryNameApart() {
        val names = listOf("Workout", "Food", "Water", "Steps", "Sleep", "Care", "Meditate", "Quran", "Stretch")
        show { GardenHero("Sam", names.map { it to 0.5f }, 0, { }, { }, "", { }) }
        shot("garden-nine")
        val at = names.map { n -> rule.onNodeWithText(n, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot }
        val width = rule.onRoot().fetchSemanticsNode().boundsInRoot.width
        at.forEachIndexed { i, a ->
            assertTrue("${names[i]} is inside the card", a.left >= 0 && a.right <= width)
            at.drop(i + 1).forEachIndexed { j, b -> assertTrue("${names[i]} and ${names[i + 1 + j]} overlap", !a.deflate(1f).overlaps(b.deflate(1f))) }
        }
    }

    @Test fun emptyRecords() {
        var train: Boolean? = null
        show { RecordsScreen(training, { }, { train = it }) { } }
        rule.onNodeWithText("Finish a workout and your best sets appear here.").assertExists()
        val now = training.session(todayKey()).isNotEmpty()
        rule.onNodeWithText(if (now) "Start workout" else "Choose an exercise").performClick(); assertEquals(now, train)
    }

    @Test fun weeklyReportScreen() {
        val case = web.getJSONArray("reports").objects().first { it.getString("name") == "full week" }
        load(case)
        show { WeekReportScreen(store, content, case.getString("today")) { } }
        rule.onNodeWithText("Last week").assertExists()
        rule.onNodeWithContentDescription("Steps by day: Monday 4,000", substring = true).assertExists()
        shot("report")
        rule.onNodeWithText("Marked as fasted this week.").performScrollTo()
        shot("report-end")
        rule.onNodeWithContentDescription("Week before").performScrollTo().performClick()
        rule.onNodeWithText("Week report").assertExists()
        rule.onNodeWithContentDescription("Week after").performClick()
        rule.onNodeWithContentDescription("Week after").performClick()
        rule.onNodeWithText("This week").assertExists()
    }

    @Test fun bannerOnSundayAndMondayOnly() {
        store.set("2027-02-02", "steps", 5000f); store.set("2027-02-03", "steps", 5000f)
        // Monday 8 to Sunday 14 Feb are about the week of 1 Feb on Monday, and about their own week on Sunday
        assertTrue(reportReady(store, "2027-02-08") { false })
        assertFalse(reportReady(store, "2027-02-09") { false })
        assertTrue(reportReady(store, "2027-02-07") { false })
        assertFalse(reportReady(store, "2027-02-14") { false })
        var opened = false
        show { ReportBanner(store, training, "2027-02-08") { opened = true } }
        rule.onNodeWithText("Your weekly report is ready").performClick()
        assertTrue(opened)
    }

    @Test fun moreLeadsToTheThreeScreens() {
        store.rename("Sam")
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.onNodeWithText("More").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Your progress").assertExists()
        shot("more")
        rule.onNodeWithText("Strength records").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Finish a workout and your best sets appear here.").assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Weekly report").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Nothing logged in this week.").assertExists()
        rule.onNodeWithText("Open daily log").performClick(); rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Nothing logged in this week.").assertDoesNotExist()
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithContentDescription("Back").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Progress photos").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("No front photos yet.", substring = true).assertExists()
        shot("photos-empty")
    }

    @Test fun theStateForPublicHolidaysIsChosenUnderProfile() {
        show { io.github.idarkdeveloper.mizan.ui.ProfileScreen(store, content, {}, {}) }
        rule.onNodeWithText("Choose your state").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(600)
        shot("holidays")
        rule.onNodeWithText("Saxony").performScrollTo().performClick()
        assertEquals("SN", store.hp().getString("land"))
        rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Saxony").assertExists()
    }

    @Test fun recordsAreLinkedFromProgressAndOpenTheExercise() {
        history()
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        // from Progress, Strength
        rule.onNodeWithText("Exercise").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Progress").performClick()
        rule.waitUntil(5000) { rule.onAllNodesWithText("Your strength records").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText("Your strength records").performScrollTo()
        shot("progress-link")
        rule.onNodeWithText("Your strength records").performClick()
        rule.onNodeWithText("Latest records").assertExists()
        rule.onNodeWithContentDescription("Back").performClick()
        // and from More, where a line opens the exercise in its tab
        rule.onNodeWithText("More").performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Strength records").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Dumbbell Bench Press").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(900)
        rule.onNodeWithText("Bench Press · 10 kg", substring = true).assertExists()
        rule.onNodeWithText("Latest records").assertDoesNotExist()
    }

    @Test fun aSetThatBeatsYourBestIsSaidOnce() {
        history()
        store.changeVoice(false); store.changeWarmup(false)
        val day = todayKey()
        store.changeDraft(Draft(day, listOf(DraftEntry("db-bench-7-5", listOf(12, 13), listOf(false, false))), System.currentTimeMillis()).json())
        rule.mainClock.autoAdvance = false
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Exercise").performClick()
        rule.mainClock.advanceTimeBy(900)
        rule.onNodeWithText("· best 10", substring = true).assertExists()
        rule.onNodeWithText("Set done").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        assertEquals("New record: 12 reps, was 10", Toasts.current?.text)
        shot("workout-record")
        Toasts.clear()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Rest ", substring = true, useUnmergedTree = false).assertExists()
        rule.onNodeWithText("Skip", substring = true).performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        rule.onNodeWithText("Set done").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(300)
        assertNull("once per exercise", Toasts.current)
        rule.onNodeWithText("✓ Finish workout").performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(900)
        rule.onNodeWithText("New record: 13 reps, was 10.", substring = true).assertExists()
        shot("workout-summary")
    }

    /* ---------- Progress photos ---------- */

    /** A drawn person, so that the screenshots show which way up and how big the pictures are. */
    private fun drawing(w: Int, h: Int, tone: Int): Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b); val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(tone); p.color = Color.WHITE
        c.drawCircle(w / 2f, h * 0.2f, w * 0.14f, p)
        c.drawRect(w * 0.34f, h * 0.32f, w * 0.66f, h * 0.7f, p)
        c.drawRect(w * 0.36f, h * 0.7f, w * 0.46f, h * 0.95f, p); c.drawRect(w * 0.54f, h * 0.7f, w * 0.64f, h * 0.95f, p)
    }
    private fun jpeg(b: Bitmap) = ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 90, it) }.toByteArray()

    @Test fun photosAreMadeSmallerTurnedAndStripped() {
        val file = File(rule.activity.cacheDir, "in.jpg")
        file.writeBytes(jpeg(drawing(2400, 1200, Color.DKGRAY)))
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            setAttribute(ExifInterface.TAG_GPS_LATITUDE, "52/1,31/1,0/1"); setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF, "N")
            setAttribute(ExifInterface.TAG_MODEL, "Phone")
            saveAttributes()
        }
        assertNotNull(ExifInterface(file.path).getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        val out = Photos.encode { file.inputStream() }!!
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(out, 0, out.size, it) }
        assertEquals(640 to 1280, size.outWidth to size.outHeight)
        val exif = ExifInterface(out.inputStream())
        assertNull(exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE))
        assertNull(exif.getAttribute(ExifInterface.TAG_MODEL))
        // a small picture is not made bigger, and something that is not a picture is refused
        val small = Photos.encode { jpeg(drawing(300, 400, Color.DKGRAY)).inputStream() }!!
        BitmapFactory.decodeByteArray(small, 0, small.size).let { assertEquals(300 to 400, it.width to it.height) }
        assertNull(Photos.encode { "not a picture".byteInputStream() })
    }

    @Test fun photosStayOnThePhoneAndGoWithAReset() {
        val photos = store.photos
        val bytes = jpeg(drawing(300, 400, Color.DKGRAY))
        val late = photos.add(bytes, "front", "2027-02-10", "2027-02-10T10:00:00Z")
        val early = photos.add(bytes, "front", "2027-02-10", "2027-02-10T09:00:00Z")
        val file = photos.file(late)
        assertTrue(file.path.startsWith(rule.activity.noBackupFilesDir.path))
        assertEquals(listOf(early.id, late.id), photos.list().map { it.id })
        assertFalse("not a day still to come", photos.redate(late.id, "2027-02-12", "2027-02-11"))
        assertTrue(photos.redate(late.id, "2027-01-01", "2027-02-11"))
        assertEquals(listOf(late.id, early.id), photos.list().map { it.id })
        // nothing about photos in what is exported or synced
        val data = store.export() + store.lifeEntries().toString() + store.logEntries().toString()
        assertFalse(data.contains(late.id) || data.contains("photo", ignoreCase = true))
        // and another Store (the app opened again) finds them
        assertEquals(2, Store(rule.activity).photos.list().size)
        photos.delete(early.id)
        assertEquals(listOf(late.id), photos.list().map { it.id })
        val left = photos.captureFile()
        store.reset()
        assertTrue(store.photos.list().isEmpty())
        assertFalse(file.exists() || left.exists())
    }

    @Test fun photosScreenAndOnePhoto() {
        val today = todayKey()
        store.set(addDays(today, -28), "weight", 92.4f); store.set(today, "weight", 89.5f)
        val tones = listOf(Color.rgb(90, 70, 110), Color.rgb(70, 100, 90), Color.rgb(120, 80, 60), Color.rgb(60, 80, 120))
        listOf(-28L, -14L, -7L, 0L).forEachIndexed { i, d -> store.photos.add(jpeg(drawing(600, 800, tones[i])), "front", addDays(today, d), "${addDays(today, d)}T08:00:00Z") }
        show { PhotosScreen(store) { } }
        rule.onNodeWithText("28 days apart").assertExists()
        rule.onNodeWithText("89.5 kg", substring = true).assertExists()
        shot("photos")
        rule.onAllNodesWithContentDescription("Photo of ", substring = true).onLast().performScrollTo()
        shot("photos-grid")
        // the newest is first in the grid; use it as "before"
        rule.onAllNodesWithContentDescription("Photo of ", substring = true).onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Save date").assertExists()
        shot("photo-one")
        rule.onNodeWithText("Use as before").performScrollTo().performClick()
        rule.onNodeWithText("Same day").assertDoesNotExist()      // before and after are now the same photo: no comparison
        rule.onNodeWithText("28 days apart").assertDoesNotExist()
        rule.onAllNodesWithContentDescription("Photo of ", substring = true).onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Delete photo").performScrollTo().performClick()
        rule.onNodeWithText("It is only on this device, so it cannot be brought back.").performScrollTo()
        shot("photo-delete")
        rule.onNodeWithText("Keep it").performScrollTo().performClick()
        assertEquals(4, store.photos.list().size)
        rule.onNodeWithText("Delete photo").performScrollTo().performClick()
        rule.onNodeWithText("Delete photo").performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals(3, store.photos.list().size)
        assertEquals("Photo deleted", Toasts.current?.text)
        rule.onNodeWithText("All front photos").assertExists()
    }
}
