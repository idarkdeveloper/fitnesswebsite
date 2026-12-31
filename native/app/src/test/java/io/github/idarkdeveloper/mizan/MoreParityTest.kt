package io.github.idarkdeveloper.mizan

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.AppUpdate
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.SleepSpan
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Workout
import io.github.idarkdeveloper.mizan.data.WorkoutEntry
import io.github.idarkdeveloper.mizan.data.addWorkout
import io.github.idarkdeveloper.mizan.data.exportRegs
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.sleepByDay
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.widgetData
import io.github.idarkdeveloper.mizan.data.youtubeId
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.Toasts
import io.github.idarkdeveloper.mizan.ui.averageMood
import io.github.idarkdeveloper.mizan.ui.cents
import io.github.idarkdeveloper.mizan.ui.dataUrlPicture
import io.github.idarkdeveloper.mizan.ui.drop
import io.github.idarkdeveloper.mizan.ui.euro
import io.github.idarkdeveloper.mizan.ui.eventProblem
import io.github.idarkdeveloper.mizan.ui.goalCount
import io.github.idarkdeveloper.mizan.ui.journalSet
import io.github.idarkdeveloper.mizan.ui.lateWorkout
import io.github.idarkdeveloper.mizan.ui.moneyProblem
import io.github.idarkdeveloper.mizan.ui.pictureDataUrl
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** The planner screens, focus routines and the rest of the parity items: their rules, and pictures of the screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class MoreParityTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/parity-$name.png") }
    private fun sessions(vararg s: String) = s.map { it.split(" ") }

    /** The expected values are what app.js focusRoutine() returns for the same choice. */
    @Test fun focusRoutinesAreTheWebApps() {
        val t = Content(rule.activity).training(Store(rule.activity))
        t.focusPlan(listOf("full"), "db").let {
            assertEquals("focus:full:db", it.id); assertEquals("Whole Body Mix", it.name)
            assertEquals("An even mix: legs, chest, back, stomach and shoulders every session. With your dumbbells and bench.", it.desc)
            assertEquals(sessions("squats pushups db-row crunches pike-pushups", "db-goblet db-bench supermans bicycle db-shoulder", "glute-kicks dips pullups planks db-lateral"), it.sessions)
        }
        t.focusPlan(listOf("arms", "legs"), "db").let {
            assertEquals("focus:legs+arms:db", it.id); assertEquals("Focus: Legs & Arms", it.name)
            assertEquals(sessions("squats db-curl db-goblet db-triceps glute-kicks dips db-row", "lunges pushups db-rdl db-curl wall-sits db-triceps bicycle", "db-hipthrust dips calf-raises pushups db-split db-curl db-lateral"), it.sessions)
        }
        t.focusPlan(listOf("core"), "bw").let {
            assertEquals("Focus: Stomach & core", it.name); assertEquals("Built around stomach & core. Bodyweight only.", it.desc)
            assertEquals(sessions("crunches bicycle planks leg-raises squats pushups", "russian-twists flutter-kicks mountain-climbers crunches dips pullups", "bicycle planks leg-raises russian-twists bridges pike-pushups"), it.sessions)
        }
        t.focusPlan(listOf("chest", "back", "core", "shoulders"), "bw").let {
            assertEquals("Focus: Core, Chest, Back & Shoulders", it.name)
            assertEquals(sessions("crunches pushups supermans pike-pushups bicycle dips", "planks pushups bridges pike-pushups leg-raises dips", "russian-twists pushups supermans pike-pushups flutter-kicks dips"), it.sessions)
        }
        assertEquals(sessions("squats glute-kicks lunges wall-sits pushups supermans", "calf-raises bridges squats glute-kicks pullups bicycle", "lunges wall-sits calf-raises bridges planks pike-pushups"), t.focusPlan(listOf("legs"), "bw").sessions)
        // six of the seven areas is the whole body
        assertEquals("focus:full:bw", t.focusPlan(listOf("core", "legs", "chest", "back", "shoulders", "arms"), "bw").id)

        // tapping parts, and switching the equipment
        t.toggleFocus("legs", "db"); assertEquals("focus:legs:db", t.plan.id)
        t.toggleFocus("arms", "db"); assertEquals("focus:legs+arms:db", t.plan.id)
        t.focusGear("bw"); assertEquals("focus:legs+arms:bw", t.plan.id)
        t.toggleFocus("legs", "bw"); assertEquals("focus:arms:bw", t.plan.id)
        t.toggleFocus("full", "bw"); assertEquals("focus:full:bw", t.plan.id)
    }

    @Test fun anAccountsFocusRoutineIsUsed() {
        val store = Store(rule.activity); val t = Content(rule.activity).training(store)
        fun account(id: String) = store.importCloud(JSONObject().put("routineId", id))
        account("focus:core:bw")
        assertEquals("focus:core:bw", t.plan.id); assertEquals("Focus: Stomach & core", t.plan.name)
        assertEquals("focus:core:bw", store.exportRegs()["routineId"])   // written back as the account had it
        // a choice made here stays while the account's has not changed...
        t.choosePlan("foundation"); account("focus:core:bw"); assertEquals("foundation", t.plan.id)
        // ...and a change made in the account wins
        account("focus:legs:db"); assertEquals("focus:legs:db", t.plan.id)
        account("full-body"); assertEquals("full-body", t.plan.id)
        t.toggleFocus("chest", "db"); account("full-body"); assertEquals("focus:chest:db", t.plan.id)
        // the last training day cannot be removed
        t.days.drop(1).forEach { assertTrue(t.toggleDay(it)) }
        assertFalse(t.toggleDay(t.days.single())); assertEquals(1, t.days.size)
    }

    @Test fun videos() {
        val store = Store(rule.activity); val t = Content(rule.activity).training(store)
        assertEquals("dQw4w9WgXcQ", youtubeId("https://youtu.be/dQw4w9WgXcQ?si=1"))
        assertEquals("dQw4w9WgXcQ", youtubeId("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=2"))
        assertEquals("dQw4w9WgXcQ", youtubeId("https://youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals("dQw4w9WgXcQ", youtubeId(" dQw4w9WgXcQ "))
        assertNull(youtubeId("https://example.com/video"))
        val id = t.ladder("pushups")!!.steps[0].id
        val suggested = t.videoId(id)!!
        t.setVideo(id, "dQw4w9WgXcQ")
        assertEquals("dQw4w9WgXcQ", t.videoId(id)); assertEquals("Your video", t.videoCredit(id))
        assertEquals("dQw4w9WgXcQ", store.life("videos")!!.getString(id))          // the web's state.videos
        t.setVideo(id, null)
        assertEquals(suggested, t.videoId(id))
        // demo clips are shared by every weight of the exercise, and shipped in the app
        val goblet = t.ladder("db-goblet")!!.steps.last().id
        assertEquals("video/db-goblet.mp4", t.clip(goblet))
        assertTrue(rule.activity.assets.open(t.clip(goblet)!!).use { it.available() } > 1000)
        assertNull(t.clip(id))
    }

    @Test fun plannerRules() {
        val store = Store(rule.activity); val day = todayKey()
        journalSet(store, day, "mood" to 3)
        journalSet(store, day, "mood" to null)
        assertNull(store.life("j:$day"))                                         // nothing left: the entry goes
        journalSet(store, day, "energy" to 7)
        assertEquals(7, store.life("j:$day")!!.getInt("energy"))                 // energy alone is kept, as in the web app
        journalSet(store, day, "good" to JSONArray(listOf("", "tea", "")))
        assertEquals("tea", store.life("j:$day")!!.getJSONArray("good").getString(1))

        val goal = obj("title" to "Run", "target" to 2, "value" to 19.5)
        assertEquals(20L, goalCount(goal, 1).get("value").toString().toLong())   // at most ten times the target
        assertEquals("0", goalCount(obj("target" to 5, "value" to 0), -1).get("value").toString())
        assertEquals("1.5", goalCount(obj("target" to 5, "value" to 2.5), -1).get("value").toString())

        assertEquals("No entries", averageMood(emptyList()))
        assertEquals("Good", averageMood(listOf(2, 3, 3)))                       // 2.67 rounds up
        assertEquals("Give the event a name.", eventProblem(" ", day, "09:00", "10:00"))
        assertEquals("Pick a day, a start and an end time.", eventProblem("Dentist", "", "09:00", "10:00"))
        assertEquals("The end time is before the start. Pick a later end time.", eventProblem("Dentist", day, "10:00", "10:00"))
        assertNull(eventProblem("Dentist", day, "09:00", "10:00"))
        assertEquals("Say what it was for.", moneyProblem("", "1", day, day))
        assertEquals("Enter an amount above zero.", moneyProblem("Tea", "0.001", day, day))
        assertEquals("Pick a day up to today.", moneyProblem("Tea", "2", LocalDate.parse(day).plusDays(1).toString(), day))
        assertNull(moneyProblem("Tea", "2,50", day, day))
        assertEquals(12.35, cents(12.345000001), 0.0001)
        assertEquals("-€1,250.50", euro(-1250.5))
    }

    @Test fun visionPictures() {
        val bytes = ByteArrayOutputStream().also { Bitmap.createBitmap(1600, 800, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        val url = pictureDataUrl(bytes)!!
        assertTrue(url.startsWith("data:image/jpeg;base64,"))
        val small = dataUrlPicture(url)!!
        assertEquals(420, small.width); assertEquals(210, small.height)
        assertNull(dataUrlPicture("data:image/jpeg;base64,!!"))
    }

    @Test fun bannersWidgetAndUpdate() {
        val daily = ReminderSettings.Daily(true, "18:00")
        assertTrue(lateWorkout(LocalTime.of(18, 0), daily, hasSession = true, trained = false))
        assertFalse(lateWorkout(LocalTime.of(17, 59), daily, true, false))
        assertFalse(lateWorkout(LocalTime.of(20, 0), daily, true, true))
        assertFalse(lateWorkout(LocalTime.of(20, 0), daily, false, false))
        assertFalse(lateWorkout(LocalTime.of(20, 0), daily.copy(enabled = false), true, false))

        assertEquals(57L, AppUpdate.buildOf("""{"name":"Mizan · build 57","draft":false}"""))
        assertNull(AppUpdate.buildOf("""{"name":"Mizan · build 57","draft":true}"""))
        assertNull(AppUpdate.buildOf("""{"name":"Mizan"}"""))
        assertNull(AppUpdate.buildOf("not json"))
        assertFalse(AppUpdate.newer(rule.activity))

        val store = Store(rule.activity); val content = Content(rule.activity); val t = content.training(store)
        val day = todayKey()
        (1..7).filter { it !in t.days }.forEach { t.toggleDay(it) }
        widgetData(store, content, day).let { assertEquals(0, it.streak); assertTrue(it.status.startsWith("Today: ")); assertEquals("", it.detail) }
        store.addWorkout(Workout("a", Instant.now(), "x", listOf(WorkoutEntry("wall-pushups", 1, listOf(10), true))))
        store.set(day, "steps", 4200f)
        widgetData(store, content, day).let {
            assertEquals(1, it.streak); assertEquals("Done today ✓", it.status); assertEquals("4,200 steps", it.detail)
            assertEquals("Mizan: 1 day streak. Done today ✓. 4,200 steps", it.said)
        }
    }

    @Test fun healthConnectKeepsWhatYouTyped() {
        val store = Store(rule.activity); val day = todayKey()
        store.setByHand(day, "weight", 90f)
        Health.put(store, day, "weight", 91f)
        assertEquals(90f, store.get(day, "weight"))
        Health.put(store, day, "steps", 100f); Health.put(store, day, "steps", 250f)
        assertEquals(250f, store.get(day, "steps"))
        // A number that came from the account (no mark): steps and sleep follow Health Connect when it has more
        store.set("2026-12-20", "steps", 2000f); store.set("2026-12-20", "sleep", 300f); store.set("2026-12-20", "weight", 88f)
        Health.put(store, "2026-12-20", "steps", 6400f); Health.put(store, "2026-12-20", "sleep", 280f); Health.put(store, "2026-12-20", "weight", 89f)
        assertEquals(6400f, store.get("2026-12-20", "steps")); assertEquals(300f, store.get("2026-12-20", "sleep")); assertEquals(88f, store.get("2026-12-20", "weight"))
        store.setByHand("2026-12-19", "steps", 5000f); Health.put(store, "2026-12-19", "steps", 9000f)
        assertEquals(5000f, store.get("2026-12-19", "steps"))
        val night = LocalDateTime.of(2026, 12, 22, 6, 0)
        val slept = sleepByDay(listOf(
            SleepSpan(night, 480, listOf(200L to true, 30L to false, 220L to true)),     // stages: the awake ones are left out
            SleepSpan(night.withHour(15), 40),                                           // a nap the same day is added
            SleepSpan(night.minusDays(1), 0),
        ))
        assertEquals(mapOf(night.toLocalDate() to 460L), slept)
    }

    private fun back() = rule.onNodeWithContentDescription("Back").performScrollTo().performClick()
    private fun open(row: String) = rule.onAllNodesWithText(row).onFirst().performScrollTo().performClick()

    @Test fun plannerScreens() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        val day = todayKey(); val d = LocalDate.parse(day)
        store.lifePut("j:$day", obj("mood" to 3, "energy" to 6, "good" to JSONArray(listOf("Sun on the balcony", "", "")), "text" to "A calm day."))
        for (i in 1..9) store.lifePut("j:${d.minusDays(i.toLong())}", obj("mood" to i % 5))
        store.lifePut("ev:e1", obj("title" to "Dentist", "day" to day, "start" to "14:00", "end" to "15:00"))
        store.lifePut("ev:e2", obj("title" to "Lunch with Sara", "day" to d.minusDays(3).toString(), "start" to "12:00", "end" to "13:00"))
        store.lifePut("hab:h1", obj("name" to "Read 20 pages", "at" to "21:00"))
        store.lifePut("g:g1", obj("title" to "Read 24 books", "why" to "Less scrolling", "area" to "Mind", "due" to "2027-03-03", "target" to 24, "value" to 3, "unit" to "books", "at" to 1))
        store.lifePut("g:g2", obj("title" to "Newsletter", "steps" to JSONArray().put(obj("t" to "Pick a name", "done" to true)).put(obj("t" to "Hit send", "done" to false)), "at" to 2))
        store.lifePut("b:b1", obj("title" to "Piranesi", "author" to "Susanna Clarke", "status" to "reading", "at" to 1))
        store.lifePut("m:m1", obj("label" to "Groceries", "amount" to 320.5, "kind" to "out", "day" to day))
        store.lifePut("m:m2", obj("label" to "Salary", "amount" to 2000, "kind" to "in", "day" to day))
        store.lifePut("cfg", obj("budget" to 300))
        val bytes = ByteArrayOutputStream().also { o -> Bitmap.createBitmap(600, 450, Bitmap.Config.ARGB_8888).apply { eraseColor(0xFF9EC5F5.toInt()) }.compress(Bitmap.CompressFormat.PNG, 100, o) }.toByteArray()
        store.lifePut("v:v1", obj("text" to "A week by the sea", "img" to pictureDataUrl(bytes), "at" to 1))
        store.lifePut("v:v2", obj("text" to "Run 5 km", "at" to 2))
        store.lifePut("n:n1", obj("title" to "Shopping", "body" to "Oats\nDates", "at" to 2))
        store.lifePut("n:n2", obj("title" to "", "body" to "Call the bank", "at" to 1))
        store.lifePut("areas", obj("Mind" to 8, "Money" to 3))
        store.changeReminders(ReminderSettings(daily = ReminderSettings.Daily(true, "00:00")))
        val t = content.training(store)
        (1..7).filter { it !in t.days }.forEach { t.toggleDay(it) }
        rule.setContent { MizanTheme { MizanApp(store, content) } }

        shot("today-banner")
        rule.onNodeWithText("It's past 00:00. Today's session is still waiting for you.").assertExists()
        // the journal opened from Today goes back to Today
        rule.onNodeWithText("Today's entry").performScrollTo().performClick()
        shot("journal")
        rule.onNodeWithContentDescription("Good thing 1", substring = false).assertExists()
        rule.onNodeWithText("Recent entries").performScrollTo(); shot("journal-month")
        back()
        rule.onNodeWithText("Today's entry").assertExists()

        rule.onNodeWithText("More").performClick()
        shot("more")
        open("Calendar"); shot("calendar"); rule.onNodeWithText("until 15:00").assertExists(); back()
        open("My habits"); shot("habits"); rule.onNodeWithText("at 21:00").assertExists(); back()
        open("Goals"); shot("goals"); rule.onNodeWithText("By 3 Mar 2027 · Mind").assertExists(); back()
        open("Library"); shot("library")
        rule.onNodeWithText("Susanna Clarke").assertExists(); back()
        open("Money"); shot("money"); rule.onNodeWithText("€320.50 of €300.00 spent. €20.50 over.").assertExists(); back()
        open("Vision board")
        // photos load off the main thread: this one has to arrive
        rule.waitUntil(10_000) { Thread.sleep(50); rule.onAllNodes(hasTestTag("vision-photo"), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        shot("vision")
        rule.onNodeWithText("+ Add a card").performClick()
        rule.onNodeWithText("Add card").performScrollTo().performClick()
        rule.onNodeWithText("Add a few words for the card.").assertExists()
        shot("vision-add"); back()
        open("Notes"); shot("notes"); rule.onNodeWithText("All notes").performScrollTo(); back()
        open("Sunday reset"); shot("sunday-reset")
        rule.onNodeWithText("Clear out your notes").performScrollTo().performClick()
        assertEquals(1, store.lifeList("r:").size); assertTrue(store.lifeList("r:")[0].second.getJSONObject("checks").getBoolean("2"))
        back()
        // a goal opened from Life areas goes back to Life areas
        open("Life areas"); shot("life-areas")
        rule.onNodeWithText("Goals: Read 24 books").assertExists()
        rule.onNodeWithText("Add a goal").performScrollTo().performClick()
        rule.onNodeWithText("Where you're headed").assertExists(); back()
        rule.onNodeWithText("Your wheel").assertExists(); back()
        open("Home screen widget"); shot("widget"); back()
        // tapping the tab you are on goes back to its top screen
        open("Goals")
        rule.onNodeWithText("More").performClick()
        shot("more-again")
        rule.onNodeWithText("Plan and reflect").assertExists()
    }

    @Test fun routineAndVideoScreens() {
        val store = Store(rule.activity); val content = Content(rule.activity); val t = content.training(store)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.onNodeWithText("Exercise").performClick()
        rule.onNodeWithText("Change").performScrollTo().performClick()
        shot("choose-routine")
        rule.onNodeWithText("Legs & glutes").performScrollTo().performClick()
        rule.onNodeWithText("Chest").performScrollTo().performClick()
        assertEquals("focus:legs+chest:db", t.plan.id)
        rule.onNodeWithText("Use this routine").performScrollTo(); shot("choose-routine-focus")
        rule.onNodeWithText("Use this routine").performClick()
        rule.onNodeWithText("Focus: Legs & Chest").assertExists()

        rule.onNodeWithTag("ladder-db-goblet").performScrollTo().performClick()
        rule.onAllNodesWithText("Stage 1 of", substring = true).onFirst().performScrollTo().performClick()
        rule.onNodeWithText("Watch how", substring = true).performScrollTo().performClick()
        shot("demo-clip")
        rule.onNodeWithText("Full tutorial (YouTube)").assertExists()
        rule.onNodeWithText("Use a different video").performScrollTo().performClick()
        rule.onNodeWithText("Use this video").performScrollTo(); shot("own-video")
        assertNotNull(t.videoId(t.ladder("db-goblet")!!.steps[0].id))
    }

    @Config(qualifiers = "w1280dp-h800dp-mdpi")
    @Test fun wideScreenUsesARail() {
        val store = Store(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, Content(rule.activity)) } }
        rule.onNodeWithText("More").performClick()
        shot("wide")
    }

    /** A tablet held upright gets the rail too, and the page's title is a heading for TalkBack. */
    @Config(qualifiers = "w800dp-h1280dp-mdpi")
    @Test fun tabletUsesARail() {
        val store = Store(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, Content(rule.activity)) } }
        rule.onNodeWithTag("rail").assertExists(); rule.onNodeWithTag("menu").assertDoesNotExist()
        shot("tablet")
        rule.onNodeWithText("Meal").performClick()
        rule.onAllNodes(hasText("Meal") and isHeading())[0].assertExists()
        shot("tablet-meal")
    }

    @Test fun undoPutsADeletedEntryBack() {
        val store = Store(rule.activity)
        for (key in listOf("g:x", "b:x", "m:x", "v:x", "n:x", "ev:x", "hab:x")) {
            val was = obj("title" to "One", "at" to 5); store.lifePut(key, was)
            drop(store, key, "Removed")
            assertNull(key, store.life(key)); assertNull(key, Store(rule.activity).life(key))
            Toasts.current!!.undo!!()
            assertEquals(key, was.toString(), Store(rule.activity).life(key).toString())
        }
        Toasts.clear(); drop(store, "g:none", "Removed"); assertNull(Toasts.current)      // nothing there: no message
    }
}
