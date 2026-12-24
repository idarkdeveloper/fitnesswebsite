package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.github.takahirom.roborazzi.captureScreenRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.data.obj
import io.github.idarkdeveloper.mizan.data.readBackup
import io.github.idarkdeveloper.mizan.data.replaceWithBackup
import io.github.idarkdeveloper.mizan.data.webBackup
import io.github.idarkdeveloper.mizan.ui.Field
import io.github.idarkdeveloper.mizan.ui.FormSheet
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.Kind
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import io.github.idarkdeveloper.mizan.ui.NumberSheet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/** The bottom sheet editors, the pages a reminder opens, and the backup's care products. */
@OptIn(com.github.takahirom.roborazzi.ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class SheetTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun shot(name: String) { rule.mainClock.advanceTimeBy(900); captureScreenRoboImage("build/outputs/roborazzi/sheet-$name.png") }
    private fun settle(ms: Long = 900) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }

    @Test fun formSheetChecksSavesAndCloses() {
        Garden.use("garden")
        var open by mutableStateOf(true); var saved: Map<String, String>? = null
        val fields = listOf(Field("name", "Name", initial = "Read"), Field("day", "Day", Kind.DATE, "2026-12-24"), Field("k", "Kind", Kind.CHOICE, "a", listOf("a" to "Morning", "b" to "Evening")))
        rule.setContent { MizanTheme { Column { if (open) FormSheet("Edit habit", fields, "Save", { open = false }, { if (it["name"].isNullOrBlank()) "Give it a name" else null }, onDelete = {}) { saved = it; open = false } } } }
        settle(); shot("form")
        rule.onNodeWithText("Name").performTextReplacement(""); rule.onNodeWithText("Save").performClick(); settle()
        rule.onNodeWithText("Give it a name").assertExists(); assertEquals(null, saved)
        rule.onNodeWithText("Name").performTextReplacement("Walk"); rule.onNodeWithText("Evening").performClick(); rule.onNodeWithText("Save").performClick(); settle()
        assertEquals(mapOf("name" to "Walk", "day" to "2026-12-24", "k" to "b"), saved)
        open = true; settle()
        rule.onNodeWithContentDescription("Close").performClick(); settle(1500)
        assertTrue("the close button leaves the sheet", !open)
    }

    @Test fun numberSheetKeepsToItsLimits() {
        Garden.use("light")
        var saved: Float? = null
        rule.setContent { MizanTheme { NumberSheet("Weight", "kg today", 104.2f, 30f, 350f, true, {}) { saved = it } } }
        settle(); shot("number")
        rule.onNodeWithText("Kg today").performTextReplacement("900"); rule.onNodeWithText("Save").performClick(); settle()
        assertEquals(null, saved)
        rule.onNodeWithText("Kg today").performTextReplacement("103,5"); rule.onNodeWithText("Save").performClick(); settle()
        assertEquals(103.5f, saved)
    }

    @Test fun reminderOpensItsPage() {
        Garden.use("garden")
        val store = Store(rule.activity); val content = Content(rule.activity)
        var open by mutableStateOf<String?>("plan")
        rule.setContent { MizanTheme { MizanApp(store, content, open) { open = null } } }
        settle(2000)
        assertEquals(null, open)
        val friday = LocalDate.now().dayOfWeek.value >= 5
        rule.onNodeWithText(if (friday) "Next week · ready" else "This week").assertIsSelected()
        open = "account"; settle(2000)
        rule.onNodeWithContentDescription("Back").assertExists()
        assertTrue(rule.onAllNodesWithText("Account").fetchSemanticsNodes().isNotEmpty())
        open = "today"; settle(2000)
        assertTrue(rule.onAllNodesWithText("Next week").fetchSemanticsNodes().isEmpty())
    }

    @Test fun backupKeepsCareProducts() {
        val store = Store(rule.activity)
        store.stockPut("p1", obj("pid" to "p1", "name" to "Shampoo", "size" to 250, "unit" to "ml", "perUse" to 5, "kind" to "hair", "left" to 40)); store.careshopPut("p1", true)
        val file = store.webBackup().toString()
        store.stockPut("p1", null); store.careshopPut("p1", false)
        store.replaceWithBackup(readBackup(file)!!)
        val again = Store(rule.activity)
        assertEquals(40, again.stock.getJSONObject("p1").getInt("left")); assertEquals(1, again.careshop.getInt("p1"))
    }

    @Test fun eachPlanPhaseRaisesTheStepGoalOnce() {
        val store = Store(rule.activity)
        store.seedPlan(85f, 7000); assertEquals(7000f, store.stepGoal)
        store.changeGoals(steps = 7500f); store.seedPlan(85f, 7000); assertEquals("your own goal stays within a phase", 7500f, store.stepGoal)
        store.seedPlan(85f, 9000); assertEquals(9000f, store.stepGoal)
        store.seedPlan(85f, 9000); store.seedPlan(85f, 10000); assertEquals(10000f, store.stepGoal)
    }
}
