package io.github.idarkdeveloper.mizan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.idarkdeveloper.mizan.data.Content
import io.github.idarkdeveloper.mizan.data.Store
import io.github.idarkdeveloper.mizan.ui.BootScreen
import io.github.idarkdeveloper.mizan.ui.Figure
import io.github.idarkdeveloper.mizan.ui.Garden
import io.github.idarkdeveloper.mizan.ui.MizanApp
import io.github.idarkdeveloper.mizan.ui.MizanTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The launch screen that draws the mark, and the exercises' artwork. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class BootTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private fun shot(name: String) = rule.onRoot().captureRoboImage("build/outputs/roborazzi/boot-$name.png")

    private fun boot(theme: String, done: () -> Unit) {
        Garden.use(theme); rule.mainClock.autoAdvance = false
        rule.setContent { MizanTheme { BootScreen(onDone = done) } }
        rule.mainClock.advanceTimeByFrame()
    }

    @Test fun drawsItselfThenLeaves() {
        var done = 0
        boot("garden") { done++ }
        rule.mainClock.advanceTimeBy(480); shot("garden-half")
        rule.mainClock.advanceTimeBy(600); shot("garden-full"); assertEquals(0, done)
        rule.mainClock.advanceTimeBy(500); assertEquals(1, done)
    }

    @Test fun waitsForTheFingerprint() {
        var done = 0; val play = androidx.compose.runtime.mutableStateOf(false)
        Garden.use("garden"); rule.mainClock.autoAdvance = false
        rule.setContent { MizanTheme { BootScreen(play.value) { done++ } } }
        rule.mainClock.advanceTimeBy(5000); assertEquals("nothing happens while locked", 0, done)
        play.value = true; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(700); shot("after-unlock"); assertEquals(0, done)
        rule.mainClock.advanceTimeBy(1000); assertEquals(1, done)
    }

    @Test fun aTapSkipsIt() {
        var done = 0
        boot("light") { done++ }
        rule.mainClock.advanceTimeBy(1000); shot("light")
        rule.onNodeWithContentDescription("Mizan is loading").performClick(); rule.mainClock.advanceTimeBy(100)
        assertTrue(done >= 1)
    }

    /** Android's outline, centred as Android does, for comparing with where the app draws. */
    @Test fun outlineSitsWhereTheMarkIsDrawn() {
        Garden.use("garden"); rule.mainClock.autoAdvance = false
        rule.setContent { MizanTheme { BootScreen { }; Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Image(painterResource(R.drawable.splash_mark_light), null) } } }
        rule.mainClock.advanceTimeBy(1100); shot("overlay")
    }

    @Test fun everyExerciseHasItsFigure() {
        val store = Store(rule.activity); val content = Content(rule.activity)
        val ladders = content.training(store).ladders
        ladders.forEach { assertNotNull(it.id, content.art(it.id)) }
        rule.setContent {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("garden", "midnight", "light", "dark").forEach { th ->
                    Garden.use(th)
                    MizanTheme { Column(Modifier.background(Garden.Bg), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("pushups", "dips", "bridges", "clutch-flag", "db-bench", "db-carry").chunked(3).forEach { r ->
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { r.forEach { id -> Figure(content.art(id), Modifier.width(128.dp).height(90.dp)) } }
                        }
                    } }
                }
            }
        }
        shot("figures"); Garden.use("garden")
    }

    @Test fun progressShowsEachExercisesColour() {
        Garden.use("garden")
        val store = Store(rule.activity); val content = Content(rule.activity)
        rule.setContent { MizanTheme { MizanApp(store, content) } }
        rule.mainClock.advanceTimeBy(2000)
        rule.onNodeWithText("Exercise").performClick(); rule.mainClock.advanceTimeBy(600)
        rule.onNodeWithText("Progress").performClick(); rule.mainClock.advanceTimeBy(900)
        shot("progress")
    }
}
