package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.mergeBackup
import io.github.idarkdeveloper.mizan.data.readBackup
import io.github.idarkdeveloper.mizan.data.replaceWithBackup
import io.github.idarkdeveloper.mizan.data.webBackup
import io.github.idarkdeveloper.mizan.ui.syncLine
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.weightTrend
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.greeting
import io.github.idarkdeveloper.mizan.ui.planBanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime

/** Today, the Daily log, Profile and Account against the web app. Dialogs are never opened (see ScreenshotTest). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TodayParityTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(1500); rule.onRoot().captureRoboImage("build/outputs/roborazzi/parity-$name.png") }
    private fun day(ago: Long) = LocalDate.parse(todayKey()).minusDays(ago).toString()
    private fun tap(text: String) { rule.onNodeWithText(text).performScrollTo().performClick(); rule.mainClock.advanceTimeBy(300) }
    private fun tapLabel(text: String) { rule.onNodeWithContentDescription(text).performScrollTo().performClick(); rule.mainClock.advanceTimeBy(300) }
    private fun back() { rule.onNodeWithContentDescription("Back").performScrollTo().performClick(); rule.mainClock.advanceTimeBy(300) }
    private fun type(label: String, value: String) = rule.onNodeWithText(label).performScrollTo().performTextReplacement(value)
    private fun toastGone() = rule.mainClock.advanceTimeBy(5200)

    private fun seeded(): Store {
        val store = Store(rule.activity)
        store.asSample().withPlan()
        store.rename("sam rivers"); store.changeGoalWeight(80f)
        for (i in 2L..24L step 2) store.set(day(i), "weight", 110f + i * 0.12f)
        for (i in 1L..20L) { store.set(day(i), "steps", 6000f + i * 300); store.set(day(i), "sleep", 400f + i * 4); store.set(day(i), "water", 1500f + i * 60) }
        store.set(day(20), "bodyfat", 36f); store.set(day(2), "bodyfat", 34.2f); store.set(day(20), "muscle", 62f); store.set(day(2), "muscle", 62.6f); store.set(day(2), "visceral", 14f)
        store.set(day(20), "waist", 118f); store.set(day(2), "waist", 114f); store.set(day(2), "hips", 118f); store.set(day(2), "neck", 43f)
        store.lifePut("hab:h1", obj("name" to "Read 20 pages"))
        store.changeSyncOn(false)
        return store
    }

    private fun start(store: Store): Content {
        val content = Content(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.mainClock.advanceTimeBy(3000)
        return content
    }

    @Test fun todayAndDailyLog() {
        val store = seeded()
        val content = start(store)
        val today = todayKey()
        shot("today")
        rule.onNodeWithContentDescription("0 day streak").performClick()
        rule.onNodeWithText("Current: 0 · Best: 0").assertExists()
        rule.onNodeWithContentDescription("0 day streak").performClick()
        rule.onNodeWithText("Daily log").performScrollTo(); shot("today-glance")

        // the Daily log: Food, Body, Steps & sleep
        tap("Daily log")
        shot("track-food")
        tap("Body")
        shot("track-body")
        rule.onNodeWithText("Measurements").performScrollTo(); shot("track-measurements")
        rule.onNodeWithText("Waist–hip ratio").performScrollTo(); shot("track-board")
        rule.onNodeWithText("Body fat & muscle").performScrollTo(); shot("track-comp")

        // weight for today, then removed and put back
        tap("Log weight")
        type("Weight (kg) today", "109.44")
        shot("track-edit-weight")
        tap("Save")
        assertEquals(109.4f, store.get(today, "weight"))
        toastGone()

        // body composition: only what you typed is written, under the web's field names
        tapLabel("Log body fat and muscle")
        type("Body fat (%) · last 34.2", "33.5"); type("Visceral fat · last 14", "13")
        tap("More from the scale"); type("BMR (kcal)", "2101"); shot("track-comp-log")
        tap("Save")
        assertEquals(33.5f, store.get(today, "bodyfat")); assertEquals(13f, store.get(today, "visceral")); assertEquals(2101f, store.get(today, "bmr"))
        assertNull(store.get(today, "muscle"))
        assertEquals(109.4f, store.get(today, "weight"))
        toastGone()
        tapLabel("Body fat trends"); shot("track-comp-history"); back()

        // one measurement from its tile, and all of them on one date
        rule.onNodeWithContentDescription("Waist: 114.0 centimetres. Edit").performScrollTo().performClick()
        type("Exact (cm)", "112.6"); shot("track-one-measure")
        tap("Confirm")
        assertEquals(112.6f, store.get(today, "waist"))
        toastGone()
        tapLabel("Log measurements")
        type("Chest", "120"); type("Upper arm · left", "38.5"); shot("track-measure-log")
        tap("Save")
        assertEquals(120f, store.get(today, "chest")); assertEquals(38.5f, store.get(today, "armL")); assertEquals(112.6f, store.get(today, "waist"))
        toastGone()
        tapLabel("Measurement trends"); shot("track-measure-history"); back()
        tapLabel("Weight trends"); shot("track-trends-weight")

        // trends tabs, and editing an older day from the list: hours and minutes
        tap("Sleep"); shot("track-trends-sleep")
        rule.onNodeWithText(io.github.idarkdeveloper.mizan.ui.shortDate(day(3))).performScrollTo().performClick()
        type("Hours", "7"); type("Minutes", "40")
        tap("Save")
        assertEquals(460f, store.get(day(3), "sleep"))
        toastGone()
        back()
        tap("Steps & sleep"); shot("track-habits")
        tap("+ Glass of water")
        assertEquals(250f, store.get(today, "water"))
        toastGone()

        // another day is edited on its own date, and a removed entry can be undone
        rule.onNodeWithContentDescription("Previous day").performScrollTo().performClick()
        rule.onNodeWithText("Back to today").assertExists()
        rule.onNodeWithContentDescription("Steps: 6,300 of ${"%,d".format(store.stepGoal.toInt())}. Edit").performScrollTo().performClick()
        tap("Remove this entry")
        assertNull(store.get(day(1), "steps"))
        rule.onNodeWithText("Undo").performClick()
        assertEquals(6300f, store.get(day(1), "steps"))
        toastGone()

        // targets now include the daily goals
        rule.onNodeWithText("Targets & body profile").performScrollTo().performClick()
        tap("Male"); type("Age", "34"); type("Height (cm)", "180"); type("Steps", "9500"); type("Sleep (h)", "8"); type("Water (L)", "2.75")
        tap("Save")
        assertEquals(9500f, store.stepGoal); assertEquals(480f, store.sleepGoal); assertEquals(2750f, store.waterGoal)
        toastGone()
        back()

        // the plan card opens the plan, the week strip picks a day, the intro tip explains levels and stays closed
        rule.onNodeWithContentDescription("14-week plan", substring = true).performScrollTo().performClick()
        shot("plan")
        back()
        val tomorrow = LocalDate.parse(today).plusDays(1)
        content.training(store).let { t -> rule.runOnUiThread { (1..7).filter { it !in t.days }.forEach { t.toggleDay(it) } } }
        rule.onNodeWithContentDescription("${tomorrow.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)} ${tomorrow.dayOfMonth}: training day").performScrollTo().performClick()
        rule.onNodeWithText("Upcoming").performScrollTo().assertIsNotEnabled()
        rule.onNodeWithText("See all", substring = true).performScrollTo().performClick()
        shot("today-upcoming")
        tap("New here? How levels work"); shot("intro")
        tap("Got it")
        assertEquals(0, rule.onAllNodesWithText("New here? How levels work").fetchSemanticsNodes().size)
        assertEquals(true, Store(rule.activity).seenIntro)

        // a past day is logged under its own date
        val yesterday = LocalDate.parse(today).minusDays(1)
        rule.onNodeWithContentDescription("${yesterday.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)} ${yesterday.dayOfMonth}: training day").performScrollTo().performClick()
        tap("Start workout")
        assertNotNull(store.draft)
        assertEquals(true, store.draft!!.contains(yesterday.toString()))
    }

    @Test fun wordsAndRules() {
        assertEquals("Morning, Sam", greeting("sam rivers", 9)); assertEquals("Good evening", greeting("", 3)); assertEquals("Good afternoon", greeting(" ", 13))
        val d = LocalDate.parse("2026-12-18")               // a Friday
        assertEquals("Weigh in on 3 or more days across a week to see your trend.", weightTrend(null, 5f, d))
        assertEquals("Holding steady this month.", weightTrend(0.01f, 5f, d))
        assertEquals("Losing about 0.50 kg a week (last 4 weeks). At this rate you reach your goal around February 2027.", weightTrend(-0.5f, 5f, d))
        val store = Store(rule.activity)
        assertNull(planBanner(store, "2026-12-18", LocalTime.of(17, 0)))
        assertEquals("Next week's meal plan is ready. Shop tomorrow: shops are closed on Sunday." to 1, planBanner(store, "2026-12-18", LocalTime.of(18, 0)))
        assertEquals("Next week's meal plan is ready. Shops are closed tomorrow, so shop today." to 1, planBanner(store, "2026-12-19", LocalTime.of(9, 0)))
        assertNull(planBanner(store, "2026-12-20", LocalTime.of(19, 0)))
        // Christmas: shops are closed Friday to Sunday, so it comes earlier and stays until they open again
        assertNull(planBanner(store, "2026-12-23", LocalTime.of(17, 0)))
        assertEquals("Next week's meal plan is ready. Shops are closed until Monday, so shop then." to 1, planBanner(store, "2026-12-25", LocalTime.of(9, 0)))
        assertEquals("This week's meal plan is ready. Shops are open again today." to 0, planBanner(store, "2026-12-28", LocalTime.of(9, 0)))
        assertNull(planBanner(store, "2026-12-29", LocalTime.of(9, 0)))
        store.groceryPut("2026-12-21|onion", 1)
        assertNull(planBanner(store, "2026-12-19", LocalTime.of(9, 0)))

        // each new phase sets the step goal once; your own goal stays until the next one
        store.planPhase(7000); assertEquals(7000f, store.stepGoal)
        store.changeGoals(steps = 8000f); store.planPhase(7000); assertEquals(8000f, store.stepGoal)
        store.planPhase(9000); assertEquals(9000f, store.stepGoal)
    }

    @Test fun profileAndHelp() {
        val store = seeded()
        val content = start(store)
        rule.onNodeWithText("More").performClick()
        tap("Profile & settings")
        shot("profile-top")
        rule.onNodeWithText("Reset all progress").performScrollTo(); shot("profile-data")

        tap("sam rivers"); shot("profile-you")
        type("Name", "Sam"); type("Email", "me@example.com")
        assertEquals("Sam", Store(rule.activity).name); assertEquals("me@example.com", Store(rule.activity).profileEmail)
        back()

        // training days: the last one stays
        val training = content.training(store)
        rule.runOnUiThread { training.days.drop(1).forEach { training.toggleDay(it) } }
        tap("Training days"); shot("profile-days")
        val only = java.time.DayOfWeek.of(training.days.single()).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.UK)
        tap(only)
        assertEquals(1, training.days.size)
        rule.onNodeWithText("Keep at least one training day").assertExists()
        toastGone(); back()
        rule.onAllNodesWithText("Routine")[0].performScrollTo().performClick(); shot("profile-routine"); back()
        tap("Home screen widget"); shot("profile-widget"); back()
        tap("Export or import data"); shot("profile-export"); back()

        tap("Help & privacy"); tap("Help & FAQ")
        tap(content.faq.first().first); shot("faq")
        rule.onNodeWithText(content.faq.first().second).assertExists()
        back(); tap("Privacy & terms"); shot("privacy"); back(); back()

        tap("Reset all progress"); shot("reset")
        tap("Reset everything")
        assertEquals("", store.name); assertEquals("garden", store.theme)
        assertEquals(true, store.savedFoods.isNotEmpty())           // the starter foods are back, as after a first run
        assertEquals(null, store.goalWeight); assertEquals(false, store.setupDone)      // and the setup asks again
    }

    @Test fun backupGoesBothWays() {
        val store = seeded()
        val today = todayKey()
        store.lifePut("j:$today", obj("mood" to 3, "text" to "Fine"))
        store.lifePut("wo:w1", obj("id" to "w1", "at" to "2026-12-01T10:00:00.000Z", "routineName" to "Full body", "entries" to org.json.JSONArray()))
        store.lifePut("lv", obj("wall-pushups" to 2)); store.lifePut("cur", obj("pushups" to 1))
        store.groceryPut("2026-12-21|onion", 1)
        store.lifePut("tr", obj("routineId" to "full-body", "trainingDays" to org.json.JSONArray(listOf(2, 7))))
        store.changeProfileEmail("me@example.com")
        val file = store.webBackup()
        java.io.File("build/outputs/parity-backup.json").writeText(file.toString())
        assertEquals("[0,2]", file.getJSONArray("trainingDays").toString())       // the web counts Sunday as 0
        assertEquals(1, file.getJSONObject("grocery").getInt("2026-12-21|onion"))
        assertNull(readBackup("{\"hello\":1}")); assertNull(readBackup("not json"))

        // signed out: the file replaces what is on the phone
        val read = readBackup(file.toString())!!
        store.set(day(0), "neck", 99f); store.set("2020-01-01", "steps", 5f)
        store.replaceWithBackup(read)
        val again = Store(rule.activity)
        assertNull(again.get("2020-01-01", "steps")); assertEquals(43f, again.get(day(2), "neck")); assertEquals(36f, again.get(day(20), "bodyfat"))
        assertEquals("sam rivers", again.name); assertEquals("me@example.com", again.profileEmail); assertEquals(80f, again.goalWeight)
        assertEquals("Fine", again.life("j:$today")!!.getString("text")); assertNotNull(again.life("wo:w1")); assertEquals(1, again.grocery.getInt("2026-12-21|onion"))
        assertEquals(0L, again.lastImport); assertEquals(emptySet<String>(), again.removedPaths)
        assertEquals("[2,7]", again.life("tr")!!.getJSONArray("trainingDays").toString())

        // signed in: merged, and what is on the phone wins
        store.set(day(2), "neck", 41f); store.set(day(2), "hips", null); store.lifePut("wo:w1", null); store.lifePut("lv", obj("wall-pushups" to 3))
        store.mergeBackup(read)
        assertEquals(41f, store.get(day(2), "neck")); assertEquals(118f, store.get(day(2), "hips")); assertNotNull(store.life("wo:w1")); assertEquals(3, store.life("lv")!!.getInt("wall-pushups"))
        // so are the planner, groceries, care products and your own videos
        store.lifePut("j:$today", obj("text" to "Mine")); store.stockPut("s1", obj("name" to "Soap", "left" to 5))
        store.mergeBackup(org.json.JSONObject(read.toString()).put("life", obj("j:$today" to obj("text" to "File"), "j:2026-01-02" to obj("text" to "Old day")))
            .put("stock", obj("s1" to obj("name" to "Soap", "left" to 9), "s2" to obj("name" to "Cream", "left" to 1))).put("grocery", obj("2026-01-05|dal" to 1))
            .put("careshop", obj("p1" to 1)).put("videos", obj("squats" to "abcdefghijk")))
        assertEquals("Mine", store.life("j:$today")!!.getString("text")); assertEquals("Old day", store.life("j:2026-01-02")!!.getString("text"))
        assertEquals(5, store.stock.getJSONObject("s1").getInt("left")); assertEquals(1, store.stock.getJSONObject("s2").getInt("left"))
        assertEquals(1, store.grocery.getInt("2026-01-05|dal")); assertEquals(true, store.careshop.has("p1")); assertEquals("abcdefghijk", store.life("videos")!!.getString("squats"))

        // a backup of this app's earlier shape still loads
        val old = readBackup(org.json.JSONObject().put("app", "mizan-native").put("name", "Old").put("log", obj("2026-12-01|weight" to 101.5))
            .put("life", obj("n:a" to obj("title" to "Note"), "lv" to obj("squats" to 1))).toString())!!
        store.replaceWithBackup(old)
        assertEquals("Old", store.name); assertEquals(101.5f, store.get("2026-12-01", "weight")); assertEquals(1, store.life("lv")!!.getInt("squats"))
    }

    @Test fun accountStatusAndBackups() {
        assertEquals("Syncing…", syncLine("", 0, true)); assertEquals("Not synced yet", syncLine("", 0, false))
        assertEquals("Synced 2 min ago", syncLine("Up to date", 1_000_000, false, 1_120_000))
        assertEquals("Offline: changes are saved on this device", syncLine("No connection. Check the internet and try again.", 0, false))
        assertEquals("Sign in again to sync", syncLine("Invalid Refresh Token: Already Used", 0, false))
        val store = Store(rule.activity)
        store.signedIn("me@example.com", "r"); store.changeSyncOn(true); store.noteSync("Uploaded 2 changes", System.currentTimeMillis())
        io.github.idarkdeveloper.mizan.data.SyncState(store.syncDir).backup("backup", "{\"a\":1}", "2026-12-20T10:00:00.000Z")
        io.github.idarkdeveloper.mizan.data.SyncState(store.syncDir).backup("phone", "x".repeat(4096), "2026-12-21T10:00:00.000Z")
        rule.setContent { MizanTheme { io.github.idarkdeveloper.mizan.ui.AccountScreen(store, io.github.idarkdeveloper.mizan.data.Cloud("https://example.invalid", "anon", { io.github.idarkdeveloper.mizan.data.HttpReply(500, "") })) {} } }
        rule.onNodeWithText("Synced just now").assertExists()
        tap("Sign out"); shot("account-signout")
        tap("Stay signed in")
        assertEquals("me@example.com", store.email)
        tap("Sync backups"); shot("sync-backups")
        rule.onNodeWithText("This phone").assertExists(); rule.onNodeWithText("Your account").assertExists()
        rule.onNodeWithText("· 4 KB", substring = true).assertExists()
        tap("This phone"); shot("sync-backup-open")
        tap("Bring back"); rule.onNodeWithText("This copy can't be read.").assertExists()     // this one is not a backup at all
        tap("This phone"); tap("Save or share this copy")                                              // the share sheet, through the FileProvider
        val chooser = org.robolectric.Shadows.shadowOf(rule.activity).nextStartedActivity
        assertEquals(android.content.Intent.ACTION_CHOOSER, chooser.action)
    }
}
