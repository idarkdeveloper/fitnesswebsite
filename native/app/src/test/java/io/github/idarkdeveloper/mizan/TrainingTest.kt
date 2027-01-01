package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Draft
import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.data.Reminders
import io.github.idarkdeveloper.mizan.data.nextPlan
import io.github.idarkdeveloper.mizan.data.nextWater
import io.github.idarkdeveloper.mizan.data.nextWorkout
import io.github.idarkdeveloper.mizan.data.planText
import io.github.idarkdeveloper.mizan.data.planTitle
import io.github.idarkdeveloper.mizan.data.trainText
import io.github.idarkdeveloper.mizan.data.waterTimes
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Workout
import io.github.idarkdeveloper.mizan.data.WorkoutEntry
import io.github.idarkdeveloper.mizan.data.addWorkout
import io.github.idarkdeveloper.mizan.data.average7
import io.github.idarkdeveloper.mizan.data.weeklyRate
import io.github.idarkdeveloper.mizan.data.deleteWorkout
import io.github.idarkdeveloper.mizan.data.evaluate
import io.github.idarkdeveloper.mizan.data.inWaterHours
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.streakOf
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.warmupIds
import io.github.idarkdeveloper.mizan.data.workouts
import io.github.idarkdeveloper.mizan.ui.MizanApp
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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.robolectric.Shadows.shadowOf

/** The web app's training rules, and pictures of the workout screens. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class TrainingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(600); Thread.sleep(600); rule.mainClock.advanceTimeBy(600); rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png") }

    private val levels = listOf(1 to 10, 2 to 15, 3 to 25)

    @Test fun levelRule() {
        // all sets reach the target
        evaluate(levels, 1, 0, 0, 10, listOf(15, 16)).let { assertTrue(it.passed && it.leveledUp); assertEquals(2, it.level) }
        // one set short
        evaluate(levels, 1, 0, 0, 10, listOf(15, 14)).let { assertTrue(!it.passed && !it.leveledUp) }
        // enough good sets is enough, even with an extra short one (the web counts sets at the target)
        assertTrue(evaluate(levels, 1, 0, 0, 10, listOf(15, 15, 3)).passed)
        // fewer sets than the level asks for
        assertTrue(!evaluate(levels, 1, 0, 0, 10, listOf(30)).passed)
        // the third level of the current step moves on
        assertTrue(evaluate(levels, 2, 3, 3, 10, listOf(25, 25, 25)).unlocksNext)
        // not the current step: no move
        assertTrue(!evaluate(levels, 2, 3, 5, 10, listOf(25, 25, 25)).unlocksNext)
        // the last step stays
        evaluate(levels, 2, 9, 9, 10, listOf(25, 25, 25)).let { assertTrue(it.leveledUp); assertTrue(!it.unlocksNext) }
        // already mastered: passing again changes nothing
        assertTrue(!evaluate(levels, 3, 0, 0, 10, listOf(25, 25, 25)).leveledUp)
    }

    @Test fun savingAWorkout() {
        val store = Store(rule.activity); val t = Content(rule.activity).training(store)
        val day = "2026-12-22"
        val l = t.ladder("pushups")!!
        assertNull(t.commit(day, listOf(l.steps[0].id to emptyList()), "Foundation Routine"))
        store.lifePut("lv", obj(l.steps[0].id to 2))
        val (sets, target) = t.target(l.steps[0])
        val s = t.commit(day, listOf(l.steps[0].id to List(sets) { target }), "Foundation Routine")!!
        assertEquals(l.steps[1].id, s.results[0].unlocked)
        assertEquals(1, t.current(l))
        assertTrue(s.newBadges.any { it.id == "w1" } && s.newBadges.any { it.id == "m1" })
        val w = store.workouts().single()
        assertEquals("Foundation Routine", w.routineName); assertEquals(day, w.day.toString())
        val saved = store.life("wo:${w.id}")!!                                       // the web app's shape
        assertEquals(setOf("id", "at", "routineName", "entries"), saved.keys().asSequence().toSet())
        assertTrue(saved.getString("at").matches(Regex("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d\\.\\d{3}Z")))
        assertEquals(1f, store.get(day, "rt:workout"))
        store.deleteWorkout(w.id)
        assertTrue(store.workouts().isEmpty()); assertNull(store.get(day, "rt:workout"))
        // the account's history comes in, but a workout deleted here does not come back
        store.importCloud(JSONObject().put("restSeconds", 120).put("warmup", false).put("workouts", JSONArray()
            .put(saved).put(JSONObject("""{"id":"abc","at":"2026-12-15T17:00:00.000Z","routineName":"Dumbbell Full Body","entries":[{"progId":"wall-pushups","level":1,"values":[10],"passed":true}]}"""))))
        assertEquals(listOf("abc"), store.workouts().map { it.id })
        assertEquals(120, store.restSeconds); assertEquals(false, store.warmup)
    }

    @Test fun olderNativeWorkoutsBecomeHistory() {
        val store = Store(rule.activity)
        store.lifePut("w:2026-12-15", obj("at" to Instant.parse("2026-12-15T12:00:00Z").toEpochMilli(), "sets" to JSONArray().put(obj("ladder" to "pushups", "step" to "wall-pushups", "sets" to JSONArray(listOf(10))))))
        Content(rule.activity).training(store)
        assertNull(store.life("w:2026-12-15"))
        assertEquals(listOf(10), store.workouts().single().entries.single().values)
    }

    @Test fun streakRule() {
        val tts = listOf(2, 4, 6)                                                    // Tue, Thu, Sat
        fun d(n: Int) = LocalDate.of(2026, 12, n)                                    // 22 December is a Tuesday
        assertEquals(0 to 0, streakOf(emptySet(), tts, d(22)).let { it.current to it.best })
        // Thu 17, Sat 19: rest days do not break it, and today (Tue 22) not done yet does not either
        assertEquals(2, streakOf(setOf(d(17), d(19)), tts, d(22)).current)
        // missing Sat 19 breaks it
        assertEquals(1 to 2, streakOf(setOf(d(15), d(17), d(22)), tts, d(22)).let { it.current to it.best })
        // yesterday's missed training day counts as missed; a workout on a rest day counts
        assertEquals(0, streakOf(setOf(d(17), d(19)), tts, d(23)).current)
        assertEquals(3, streakOf(setOf(d(17), d(18), d(19)), tts, d(21)).current)
    }

    @Test fun warmupChoice() {
        val moves = mapOf("pushups" to listOf("wrists", "scappush"), "squats" to listOf("legswings", "bwsquat"), "bridges" to listOf("glutebridge", "catcow"))
        assertEquals(listOf("march", "armcircles", "hipcircles", "wrists", "legswings", "glutebridge", "scappush"), warmupIds(listOf("pushups", "squats", "bridges"), moves))
    }

    @Test fun workoutScreens() {
        val store = Store(rule.activity); val content = Content(rule.activity); val t = content.training(store)
        (1..7).filter { it !in t.days }.forEach { t.toggleDay(it) }
        store.changeVoice(false)
        t.start(todayKey())
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.onNodeWithText("Exercise").performClick()                               // a workout in progress is picked up again
        shot("warmup")
        rule.onNodeWithText("Skip").performClick()
        shot("set-reps")
        rule.onNodeWithText("Set done").performScrollTo().performClick()
        shot("rest")
        assertNotNull(Draft.parse(store.draft)!!.takeIf { it.restEnd > 0 && it.doneCount == 1 })
        rule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        assertEquals(1, Draft.parse(Store(rule.activity).draft)!!.doneCount)          // kept even if the app is closed
        rule.runOnUiThread { store.changeDraft(null); t.startQuick(todayKey(), t.ladder("planks")!!.steps[0].id) }
        shot("set-hold")
        rule.onNodeWithText("Time this hold", substring = true).performScrollTo().performClick()
        shot("set-hold-running")
        // a finished workout shows its summary
        rule.onNodeWithText("Stop hold", substring = true).performScrollTo().performClick()
        rule.onNodeWithText("Save sets").performScrollTo().performClick()
        shot("summary")
        assertEquals(1, store.workouts().size)
        assertEquals("Quick log", store.workouts()[0].routineName)
    }

    @Test fun weightTrend() {
        val d = LocalDate.of(2026, 12, 22)
        val w = (0L..14L step 2).associate { d.minusDays(it) to 100f + it / 7f }        // losing exactly 1 kg a week
        assertEquals(-1f, weeklyRate(w, d)!!, 0.01f)
        assertNull(weeklyRate(mapOf(d to 100f, d.minusDays(1) to 101f, d.minusDays(2) to 101f), d))   // under 7 days
        assertEquals((100f + 100f + 2 / 7f + 100f + 4 / 7f + 100f + 6 / 7f) / 4, average7(w, d)!!, 0.01f)
    }

    @Test fun progressTab() {
        val store = Store(rule.activity); val content = Content(rule.activity); val t = content.training(store)
        val today = LocalDate.parse(todayKey())
        for (i in 0..29) {
            val day = today.minusDays(i.toLong()).toString()
            if (i % 3 != 1) store.set(day, "weight", 110f + i * 0.13f)
            if (i % 4 != 2) store.set(day, "steps", 6000f + (i * 731) % 5000)
            store.set(day, "sleep", 390f + (i * 17) % 90)
        }
        store.set(todayKey(), "waist", 101f); store.set(today.minusDays(20).toString(), "waist", 104f)
        store.changeGoalWeight(108f)
        store.lifePut("lv", obj("wall-pushups" to 3, "incline-pushups" to 1)); store.lifePut("cur", obj("pushups" to 1))
        for (i in listOf(2L, 4L, 6L, 40L)) store.addWorkout(Workout("h$i", Instant.now().minusSeconds(i * 86400), "Dumbbell Full Body", listOf(WorkoutEntry("incline-pushups", 2, listOf(15, 12), false))))
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.onNodeWithText("Exercise").performClick()
        shot("exercise-tab")
        rule.onNodeWithText("Progress").performClick()
        shot("progress-strength")
        // started first; the rest unfolds
        rule.onNodeWithContentDescription("Squats:", substring = true).assertDoesNotExist()
        rule.onNodeWithText("Show 33 exercises not started").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Squats:", substring = true).assertExists()
        rule.onNodeWithText("Show fewer").performScrollTo().performClick()
        rule.onNodeWithText("Badges").performScrollTo(); shot("progress-badges")
        rule.onNodeWithText("Body").performScrollTo().performClick()
        shot("progress-body")
        rule.onNodeWithText("Last 7 days").performScrollTo(); shot("progress-body-more")
        rule.onNodeWithText("Steps").performScrollTo().performClick()
        shot("progress-steps")
        rule.onAllNodesWithText("Workouts").onLast().performScrollTo().performClick()
        shot("progress-workouts")
    }

    @Test fun progressionScreen() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        store.lifePut("cur", obj("pushups" to 2)); store.lifePut("lv", obj("knee-pushups" to 1))
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.onNodeWithText("Exercise").performClick()
        rule.onNodeWithTag("ladder-pushups").performScrollTo().performClick()
        shot("ladder-stages")
        rule.onNodeWithContentDescription("Stage 4 of", substring = true).performScrollTo().performClick()
        shot("progression")
        rule.onNodeWithText("Make this my current stage").performScrollTo().performClick()
        assertEquals(3, store.life("cur")!!.optInt("pushups"))
        rule.onNodeWithText("Form cues").performScrollTo().performClick()
        shot("progression-cues")
    }

    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 12, day, hour, minute)      // 22 December is a Tuesday

    @Test fun reminderTimes() {
        val daily = ReminderSettings.Daily(true, "18:00"); val tts = listOf(2, 4, 6)
        assertNull(nextWorkout(at(22, 9), daily.copy(enabled = false), tts) { false })
        assertEquals(at(22, 18), nextWorkout(at(22, 9), daily, tts) { false })
        assertEquals(at(24, 18), nextWorkout(at(22, 18), daily, tts) { false })                  // the time has passed
        assertEquals(at(24, 18), nextWorkout(at(22, 9), daily, tts) { it.dayOfMonth == 22 })     // already trained
        assertNull(nextWorkout(at(22, 9), daily, emptyList()) { false })
        val plan = ReminderSettings.Plan()                                                       // default: on, Friday 18:00
        assertEquals("before the Christmas closure", at(23, 18), nextPlan(at(22, 9), plan))
        assertEquals(LocalDateTime.of(2027, 1, 1, 18, 0), nextPlan(at(25, 18), plan))
        assertEquals(at(27, 10, 30), nextPlan(at(22, 9), ReminderSettings.Plan(true, 0, "10:30")))   // 0 is Sunday
        val water = ReminderSettings.Water(true, 1.5, "09:00", "13:00")
        assertEquals(listOf("09:00", "10:30", "12:00"), waterTimes(water).map { it.toString() })
        assertEquals(at(22, 10, 30), nextWater(at(22, 9), water, false))
        assertEquals(at(23, 9), nextWater(at(22, 12), water, false))
        assertEquals(at(23, 9), nextWater(at(22, 9), water, true))                               // goal reached: nothing more today
        assertTrue(inWaterHours(water, LocalTime.of(12, 30)))
        assertTrue(!inWaterHours(water, LocalTime.of(3, 0)) && !inWaterHours(water, LocalTime.of(14, 0)))
        assertEquals(24, waterTimes(ReminderSettings.Water(true, 0.5, "00:00", "23:59")).size)
    }

    @Test fun reminderWordingAndSettings() {
        assertEquals("Pushups and Leg Raises today. A few sets is all it takes!", trainText(listOf("Pushups", "Leg Raises")))
        assertEquals("Groceries for next week", planTitle(LocalDate.parse("2026-12-18")))
        assertEquals("Next week's meal plan is ready. Shop tomorrow: shops are closed on Sunday.", planText(LocalDate.parse("2026-12-18")))
        assertEquals("This week's groceries", planTitle(LocalDate.parse("2026-12-14")))
        val store = Store(rule.activity)
        assertEquals(ReminderSettings(), store.reminders)
        store.importCloud(JSONObject("""{"reminders":{"daily":{"enabled":true,"time":"07:30"},"plan":{"enabled":false,"day":6,"time":"09:00"},"water":{"enabled":true,"every":3,"from":"08:00","to":"20:00"}}}"""))
        val saved = Store(rule.activity).reminders
        assertEquals("07:30", saved.daily.time); assertEquals(false, saved.plan.enabled); assertEquals(3.0, saved.water.every, 0.0); assertTrue(store.waterReminder)
        Reminders.schedule(rule.activity, store, Content(rule.activity))
        val alarms = shadowOf(rule.activity.getSystemService(android.app.AlarmManager::class.java))
        assertEquals(2, alarms.scheduledAlarms.size)                                             // workout and water; the plan is off
        Reminders.test(rule.activity)
        assertEquals(1, shadowOf(rule.activity.getSystemService(android.app.NotificationManager::class.java)).size())
    }

    @Test fun reminderSettingsInProfile() {
        val store = Store(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, Content(rule.activity)) } }
        rule.onNodeWithText("More").performClick()
        rule.onNodeWithText("Profile & settings").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Daily reminder").performScrollTo().performClick()
        assertEquals(true, store.reminders.daily.enabled)
        shot("profile-reminders")
    }
}
