package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Draft
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.Workout
import io.github.idarkdeveloper.mizan.data.WorkoutEntry
import io.github.idarkdeveloper.mizan.data.addWorkout
import io.github.idarkdeveloper.mizan.data.deleteWorkout
import io.github.idarkdeveloper.mizan.data.evaluate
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
        rule.onNodeWithText("Time this hold").performScrollTo().performClick()
        shot("set-hold-running")
        // a finished workout shows its summary
        rule.onNodeWithText("Stop hold", substring = true).performScrollTo().performClick()
        rule.onNodeWithText("Save sets").performScrollTo().performClick()
        shot("summary")
        assertEquals(1, store.workouts().size)
        assertEquals("Quick log", store.workouts()[0].routineName)
    }
}
