package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Health
import io.github.idarkdeveloper.mizan.data.HealthKind
import io.github.idarkdeveloper.mizan.data.HealthReading
import io.github.idarkdeveloper.mizan.data.HealthSource
import io.github.idarkdeveloper.mizan.data.SleepSpan
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.WorkoutSpan
import io.github.idarkdeveloper.mizan.data.dailyTotals
import io.github.idarkdeveloper.mizan.data.healthDenied
import io.github.idarkdeveloper.mizan.data.todayKey
import io.github.idarkdeveloper.mizan.data.watchText
import io.github.idarkdeveloper.mizan.ui.HealthView
import io.github.idarkdeveloper.mizan.ui.RoutineScreen
import io.github.idarkdeveloper.mizan.ui.notificationLine
import io.github.idarkdeveloper.mizan.data.ReminderSettings
import io.github.idarkdeveloper.mizan.ui.PlanDayCard
import io.github.idarkdeveloper.mizan.ui.WeightChart
import io.github.idarkdeveloper.mizan.ui.chartDay
import io.github.idarkdeveloper.mizan.ui.chartReadout
import io.github.idarkdeveloper.mizan.data.obj
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import io.github.idarkdeveloper.mizan.ui.MealPage
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Health Connect through a stand-in for the phone: reading, the rules for what is replaced, errors and the screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HealthParityTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val today: LocalDate = LocalDate.parse(todayKey())
    private val now: LocalDateTime = today.atTime(9, 30)
    private fun day(ago: Long) = today.minusDays(ago).toString()

    private inner class Fake(
        var allowed: Set<HealthKind> = HealthKind.entries.toSet(),
        var broken: Set<HealthKind> = emptySet(),
        var todaySteps: Double = 6240.0,
        var noSleep: Boolean = false,
    ) : HealthSource {
        private fun check(kind: HealthKind) { if (kind in broken) throw IllegalStateException("$kind is broken") }
        override suspend fun granted() = allowed.map { it.permission }.toSet()
        override suspend fun steps(first: LocalDate, now: LocalDateTime): List<Pair<LocalDateTime, Double>> {
            check(HealthKind.STEPS)
            return listOf(today.minusDays(1).atStartOfDay() to 8000.0, today.atStartOfDay() to todaySteps)
        }
        override suspend fun sleep(first: LocalDate, now: LocalDateTime): List<SleepSpan> {
            check(HealthKind.SLEEP)
            return if (noSleep) emptyList() else listOf(SleepSpan(today.atTime(6, 40), 450, listOf(430L to true, 20L to false)))
        }
        override suspend fun weight(first: LocalDate, now: LocalDateTime): List<HealthReading> {
            check(HealthKind.WEIGHT)
            return listOf(HealthReading(today.atTime(6, 45), 92.44), HealthReading(today.atTime(6, 50), 92.36))
        }
        override suspend fun bodyFat(first: LocalDate, now: LocalDateTime): List<HealthReading> { check(HealthKind.BODY_FAT); return listOf(HealthReading(today.atTime(6, 50), 31.24)) }
        override suspend fun calories(first: LocalDate, now: LocalDateTime): List<Pair<LocalDateTime, Double>> { check(HealthKind.CALORIES); return listOf(today.atStartOfDay() to 309.6) }
        override suspend fun workouts(first: LocalDate, now: LocalDateTime): List<WorkoutSpan> { check(HealthKind.WORKOUTS); return listOf(WorkoutSpan(today.atTime(7, 0), 42)) }
    }

    private fun store() = Store(rule.activity).also { it.changeSyncOn(false) }
    private fun sync(store: Store, source: HealthSource, at: LocalDateTime = now) = runBlocking { Health.sync(source, store, at) }

    @Test fun todaysUnfinishedBucketCounts() {
        val totals = dailyTotals(listOf(
            today.minusDays(20).atStartOfDay() to 100.0,          // older than asked for
            today.minusDays(1).atStartOfDay() to 8000.0,
            today.atStartOfDay() to 10.0, today.atTime(8, 0) to 5.0,   // two pieces of today add up
            today.minusDays(2).atStartOfDay() to 0.0,             // an empty day is left out
        ), today.minusDays(13))
        assertEquals(mapOf(today.minusDays(1) to 8000L, today to 15L), totals)
    }

    @Test fun readsEveryKind() {
        val store = store()
        assertEquals("Updated 5 entries from Health Connect", sync(store, Fake()))
        assertEquals(6240f, store.get(day(0), "steps"))
        assertEquals(8000f, store.get(day(1), "steps"))
        assertEquals(430f, store.get(day(0), "sleep"))
        assertEquals(92.4f, store.get(day(0), "weight"))
        assertEquals(31.2f, store.get(day(0), "bodyfat"))
        assertEquals("1 workout, 42 min · 310 active kcal", store.watchText(day(0)))
        val state = store.healthState
        assertEquals(day(0), state.getString("fatLast"))
        assertEquals(430, state.getJSONObject("sleepLast").getInt("mins"))
        assertTrue(store.healthDenied().isEmpty())
        assertEquals("Up to date with Health Connect", sync(store, Fake()))
        // kept on this phone only, and it survives a restart
        assertEquals("1 workout, 42 min · 310 active kcal", Store(rule.activity).watchText(day(0)))
    }

    @Test fun moreStepsLaterTheSameDayArePickedUp() {
        val store = store()
        sync(store, Fake())
        sync(store, Fake(todaySteps = 9100.0), today.atTime(18, 0))
        assertEquals(9100f, store.get(day(0), "steps"))
    }

    @Test fun typedNumbersStayAndSavingUnchangedIsNotTyping() {
        val store = store()
        sync(store, Fake())
        // opening the editor and pressing Save without a change must not freeze the number
        store.setByHand(day(0), "steps", 6240f)
        sync(store, Fake(todaySteps = 7000.0))
        assertEquals(7000f, store.get(day(0), "steps"))
        // a number you really typed is never replaced, and the screen says so
        store.setByHand(day(0), "steps", 5000f)
        sync(store, Fake(todaySteps = 9000.0))
        assertEquals(5000f, store.get(day(0), "steps"))
        val steps = store.healthState.getJSONObject("kinds").getJSONObject("steps")
        assertEquals("9,000 steps", steps.getString("today"))
        assertEquals("5,000 steps", steps.getString("kept"))
        // removing it hands the day back to Health Connect
        store.setByHand(day(0), "steps", null)
        sync(store, Fake(todaySteps = 9000.0))
        assertEquals(9000f, store.get(day(0), "steps"))
    }

    @Test fun oneFailureOrMissingPermissionDoesNotBlockTheRest() {
        val store = store()
        val message = sync(store, Fake(allowed = HealthKind.entries.toSet() - HealthKind.BODY_FAT, broken = setOf(HealthKind.STEPS)))
        assertEquals("Updated 2 entries from Health Connect", message)
        assertNull(store.get(day(0), "steps"))
        assertNull(store.get(day(0), "bodyfat"))
        assertEquals(430f, store.get(day(0), "sleep"))
        val kinds = store.healthState.getJSONObject("kinds")
        assertEquals("error", kinds.getJSONObject("steps").getString("state"))
        assertEquals("STEPS is broken", kinds.getJSONObject("steps").getString("error"))
        assertEquals("denied", kinds.getJSONObject("bodyFat").getString("state"))
        assertEquals(setOf("bodyFat"), store.healthDenied())
        assertTrue("a failed read is tried again at once", Health.stale(store))
    }

    @Test fun nothingAllowedIsSaid() {
        val store = store()
        assertEquals("Could not read Health Connect. Check its permissions.", sync(store, Fake(allowed = emptySet())))
        assertEquals(HealthKind.entries.size, store.healthDenied().size)
        val broken = object : HealthSource by Fake() { override suspend fun granted(): Set<String> = throw SecurityException("not in the foreground") }
        assertEquals("Health Connect: not in the foreground", sync(store, broken))
        assertEquals("not in the foreground", store.healthState.getString("error"))
    }

    @Test fun readAgainAfterFiveMinutes() {
        val store = store()
        assertTrue(Health.stale(store))
        sync(store, Fake(), LocalDateTime.now())
        val read = LocalDateTime.now().atZone(ZoneId.systemDefault()).toInstant()
        assertFalse(Health.stale(store, read.plusSeconds(4 * 60)))
        assertTrue(Health.stale(store, read.plusSeconds(6 * 60)))
    }

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(1500); rule.onRoot().captureRoboImage("build/outputs/roborazzi/health-$name.png") }
    private fun view(store: Store, available: Boolean = true, note: String = "") = rule.setContent {
        MizanTheme { MealPage { HealthView(store, available, note, false, {}, {}, {}, {}, {}, {}) } }
    }

    @Test fun screenNotConnected() {
        view(store())
        rule.onNodeWithText("Connect Health Connect").assertExists()
        shot("off")
    }

    @Test fun screenUnavailable() {
        view(store(), available = false)
        rule.onNodeWithText("Health Connect is not available on this phone.", substring = true).assertExists()
        shot("unavailable")
    }

    @Test fun screenConnected() {
        val store = store(); store.changeHealth(true)
        sync(store, Fake(), LocalDateTime.now())
        view(store, note = "Updated 5 entries from Health Connect")
        rule.onNodeWithText("6,240 steps").assertExists()
        rule.onNodeWithText("Sync now").performScrollTo()
        shot("connected-bottom")
        rule.onNodeWithText("Galaxy Watch & Samsung Health").performScrollTo()
        shot("connected")
    }

    @Test fun screenWithProblems() {
        val store = store(); store.changeHealth(true)
        store.setByHand(day(0), "weight", 93f)
        sync(store, Fake(allowed = HealthKind.entries.toSet() - setOf(HealthKind.SLEEP, HealthKind.BODY_FAT), broken = setOf(HealthKind.STEPS)), LocalDateTime.now())
        view(store)
        rule.onNodeWithText("Allow missing data").assertExists()
        rule.onNodeWithText("Sleep: not allowed").assertExists()
        rule.onNodeWithText("Could not read: STEPS is broken", substring = true).assertExists()
        shot("problems")
        rule.onNodeWithText("Stop using Health Connect").performScrollTo()
        shot("problems-bottom")
    }

    @Test fun screenNothingFromSamsungHealth() {
        val store = store(); store.changeHealth(true)
        sync(store, Fake(noSleep = true), LocalDateTime.now())
        view(store)
        rule.onNodeWithText("Sleep: nothing in Health Connect").assertExists()
        rule.onNodeWithText("Sleep: nothing in Health Connect").performScrollTo()
        shot("no-sleep")
    }

    @Test fun todayUpdatesWithoutRestarting() {
        val store = store(); store.changeHealth(true)
        rule.setContent { MizanTheme { MizanApp(store, Content(rule.activity)) } }
        rule.mainClock.advanceTimeBy(3000)
        assertTrue(rule.onAllNodesWithText("6,240").fetchSemanticsNodes().isEmpty())
        rule.runOnUiThread { sync(store, Fake(), LocalDateTime.now()) }
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("6,240", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("Watch today: 1 workout, 42 min · 310 active kcal").performScrollTo()
        shot("today")
        rule.runOnUiThread { sync(store, Fake(todaySteps = 9100.0), LocalDateTime.now()) }
        rule.mainClock.advanceTimeBy(1500)
        rule.onNodeWithText("9,100", useUnmergedTree = true).assertExists()
    }

    @Test fun selfCareOpensFromTheCarePlant() {
        val store = store()
        val content = Content(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.mainClock.advanceTimeBy(3000)
        rule.onNode(SemanticsMatcher("opens Self-care") { it.config.getOrNull(SemanticsActions.OnClick)?.label == "Open Self-care & home" }).performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Self-care & home").assertExists()
        val routines = content.care(store).forDay(day(0))
        rule.onNodeWithText("0 of ${routines.size} done").assertExists()
        rule.onAllNodes(hasContentDescription("${routines.first().title}: mark done")).onFirst().performClick()
        rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("1 of ${routines.size} done").assertExists()
        shot("self-care")
    }

    @Test fun weightChartReadsOneDay() {
        val weights = mapOf(today.minusDays(2) to 92.4f, today to 92.0f)
        assertEquals(0, chartDay(0f, 300f, 40f, 6f)); assertEquals(29, chartDay(300f, 300f, 40f, 6f))
        assertTrue(chartReadout(weights, today.minusDays(2)).endsWith(" · 92.4 kg · avg 92.4"))
        assertTrue(chartReadout(weights, today.minusDays(1)).endsWith(" · no weigh-in · avg 92.4"))
        val store = store(); weights.forEach { (d, v) -> store.set(d.toString(), "weight", v) }
        rule.setContent { MizanTheme { MealPage { WeightChart(weights, today, null) } } }
        rule.onNodeWithContentDescription("30-day weight chart. Tap or drag to read one day.").performTouchInput { click(centerRight - Offset(2f, 0f)) }
        rule.mainClock.advanceTimeBy(500)
        rule.onNodeWithText(chartReadout(weights, today)).assertExists()
        shot("chart")
    }

    @Test fun dailyLogShowsThePlanCard() {
        val store = store()
        rule.setContent { MizanTheme { MealPage { PlanDayCard(store, Content(rule.activity), day(0)) {} } } }
        rule.onNodeWithText("Week & groceries").assertExists()
        rule.onNodeWithText("Plan: ", substring = true).assertExists()
        shot("plan-card")
    }

    @Test fun planAboveTargetSaysSo() {
        val store = store()
        store.lifePut("hp", obj("sex" to "female", "age" to 60, "height" to 150, "activity" to 1.2))
        store.set(day(0), "weight", 50f); store.changeGoalWeight(45f)
        rule.setContent { MizanTheme { MealPage { PlanDayCard(store, Content(rule.activity), day(0)) {} } } }
        rule.onNodeWithText("Your target is below this plan. Skip a roti at lunch or dinner.").assertExists()
    }

    @Test fun joiningAChallengePutsTheExerciseOnTheBoard() {
        val store = store()
        val training = Content(rule.activity).training(store)
        val challenge = training.challenges.first()
        val ladder = training.ladder(challenge.ladder)!!
        assertFalse(training.isStarted(ladder))
        training.join(challenge)
        assertTrue(training.isStarted(ladder)); assertEquals(0, training.current(ladder))
        // one already under way keeps its step
        training.setCurrent(ladder, 2); training.join(challenge)
        assertEquals(2, training.current(ladder))
    }

    @Test fun notificationStatusLine() {
        val off = ReminderSettings(plan = ReminderSettings.Plan(enabled = false))
        assertEquals("Turning a reminder on asks Android to allow notifications.", notificationLine(false, false, off))
        assertTrue(notificationLine(false, false, ReminderSettings()).startsWith("Notifications are turned off for Mizan."))
        assertTrue(notificationLine(true, true, off).endsWith("They arrive on time."))
    }

    @Test fun theWorkoutRowCannotBeTickedByHand() {
        val store = store()
        val content = Content(rule.activity)
        val training = content.training(store)
        (1..7).filter { it !in training.days }.forEach(training::toggleDay)
        var asked = 0
        rule.setContent { MizanTheme { RoutineScreen(store, content, onWorkout = { asked++ }) } }
        rule.onNodeWithContentDescription("Go to today's workout").performScrollTo().performClick()
        assertEquals(1, asked)
        assertNull(store.get(day(0), "rt:workout"))
        assertFalse(training.didWorkout(day(0)))
    }
}
